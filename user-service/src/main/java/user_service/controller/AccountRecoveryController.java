
package user_service.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import user_service.service.AccountEmailService;
import user_service.service.AccountTokenService;
import user_service.service.TurnstileService;
import user_service.repository.UserRepository;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AccountRecoveryController {

    private final AccountEmailService accountEmailService;
    private final AccountTokenService accountTokenService;
    private final TurnstileService turnstileService;
    private final UserRepository userRepository;

    public AccountRecoveryController(
            AccountEmailService accountEmailService,
            AccountTokenService accountTokenService,
            TurnstileService turnstileService,
            UserRepository userRepository
    ) {
        this.accountEmailService = accountEmailService;
        this.accountTokenService = accountTokenService;
        this.turnstileService = turnstileService;
        this.userRepository = userRepository;
    }

    public record ForgotPasswordRequest(
            @NotBlank
            @Email
            @Size(max = 255)
            String email,

            @Size(max = 2048)
            String turnstileToken
    ) {}

    public record ResetPasswordRequest(
            @NotBlank
            @Size(min = 43, max = 43)
            String token,

            @NotBlank
            @Size(min = 8, max = 72)
            String newPassword
    ) {}

    public record VerifyEmailRequest(
            @NotBlank
            @Size(min = 43, max = 43)
            String token
    ) {}

    public record RequestEmailVerification(
            @NotBlank
            @Size(max = 72)
            String currentPassword,

            @Size(max = 2048)
            String turnstileToken
    ) {}

    @PostMapping("/auth/forgot-password")
    public ResponseEntity<?> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request
    ) {
        if (!accountEmailService.isPasswordResetEnabled()) {
            return unavailable();
        }

        turnstileService.verify(
                request.turnstileToken(),
                "forgot-password"
        );

        accountEmailService.requestPasswordReset(
                request.email()
        );

        return ResponseEntity.accepted()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                    "message",
                    "Si votre compte est éligible, "
                    + "un email vous sera envoyé."
                ));
    }

    @PostMapping("/auth/reset-password")
    public ResponseEntity<?> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request
    ) {
        if (!accountEmailService.isPasswordResetEnabled()) {
            return unavailable();
        }

        boolean success = accountTokenService.resetPassword(
                request.token(),
                request.newPassword()
        );

        if (!success) {
            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                        "error",
                        "Lien invalide ou expiré, "
                        + "ou nouveau mot de passe non valide."
                    ));
        }

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                    "message",
                    "Votre mot de passe a été réinitialisé."
                ));
    }

    @PostMapping("/auth/verify-email")
    public ResponseEntity<?> verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request
    ) {
        if (!accountEmailService.isEmailVerificationEnabled()) {
            return unavailable();
        }

        boolean success = accountTokenService.verifyEmail(
                request.token()
        );

        if (!success) {
            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                        "error",
                        "Ce lien est invalide, expiré "
                        + "ou a déjà été utilisé."
                    ));
        }

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                    "message",
                    "Votre adresse email est vérifiée."
                ));
    }

    @PostMapping("/users/request-email-verification")
    public ResponseEntity<?> requestEmailVerification(
            @Valid @RequestBody RequestEmailVerification request,
            Authentication authentication
    ) {
        if (!accountEmailService.isEmailVerificationEnabled()) {
            return unavailable();
        }

        turnstileService.verify(
                request.turnstileToken(),
                "verify-email"
        );

        try {
            accountEmailService.requestEmailVerification(
                    (Long) authentication.getPrincipal(),
                    request.currentPassword()
            );
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest()
                    .cacheControl(CacheControl.noStore())
                    .body(Map.of(
                        "error",
                        "Mot de passe actuel incorrect."
                    ));
        }

        return ResponseEntity.accepted()
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                    "message",
                    "Si une vérification est nécessaire "
                    + "et autorisée, un email vous sera envoyé."
                ));
    }

    @GetMapping("/users/me/email-status")
    public ResponseEntity<?> getEmailStatus(
            Authentication authentication
    ) {
        return userRepository
                .findById((Long) authentication.getPrincipal())
                .<ResponseEntity<?>>map(user ->
                    ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .body(Map.of(
                            "email", user.getEmail(),
                            "emailVerified", user.isEmailVerified(),
                            "verificationEnabled",
                            accountEmailService
                                .isEmailVerificationEnabled()
                        ))
                )
                .orElseGet(() ->
                    ResponseEntity.status(401)
                        .cacheControl(CacheControl.noStore())
                        .body(Map.of(
                            "error", "Session invalide."
                        ))
                );
    }

    private ResponseEntity<?> unavailable() {
        return ResponseEntity.status(503)
                .cacheControl(CacheControl.noStore())
                .body(Map.of(
                    "error",
                    "Cette fonctionnalité est temporairement "
                    + "indisponible."
                ));
    }
}
