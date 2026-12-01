package user_service.controller;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import user_service.dto.LoginRequest;
import user_service.dto.LoginResponse;
import user_service.service.AuthService;
import user_service.service.RefreshTokenService;
import user_service.service.TurnstileService;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String REFRESH_COOKIE_NAME =
            "plp_refresh_token";

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final TurnstileService turnstileService;

    @Value("${plp.auth.cookie.secure:true}")
    private boolean secureCookie;

    public AuthController(
                AuthService authService,
                RefreshTokenService refreshTokenService,
                TurnstileService turnstileService
        ) {
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
        this.turnstileService = turnstileService;
        }

    @PostMapping("/login")
        public ResponseEntity<LoginResponse> login(
                @Valid @RequestBody LoginRequest request
        ) {
        turnstileService.verify(
                request.getTurnstileToken(),
                "login"
        );

        RefreshTokenService.RefreshResult session =
                authService.login(
                        request.getUsername(),
                        request.getPassword()
                );

        return createSessionResponse(session);
        }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(
            @CookieValue(
                    name = REFRESH_COOKIE_NAME,
                    required = false
            ) String refreshToken
    ) {

        Optional<RefreshTokenService.RefreshResult> result =
                refreshTokenService.rotate(refreshToken);

        if (result.isEmpty()) {
            return ResponseEntity.status(401)
                    .header(
                            HttpHeaders.SET_COOKIE,
                            clearRefreshCookie().toString()
                    )
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .build();
        }

        return createSessionResponse(result.get());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(
                    name = REFRESH_COOKIE_NAME,
                    required = false
            ) String refreshToken
    ) {

        refreshTokenService.revokeSession(refreshToken);

        return ResponseEntity.noContent()
                .header(
                        HttpHeaders.SET_COOKIE,
                        clearRefreshCookie().toString()
                )
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .build();
    }

    private ResponseEntity<LoginResponse> createSessionResponse(
            RefreshTokenService.RefreshResult session
    ) {

        ResponseCookie cookie = createRefreshCookie(
                session.refreshToken(),
                session.expiresAt()
        );

        LoginResponse response = new LoginResponse(
                session.accessToken(),
                session.userId(),
                session.username(),
                session.role()
        );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(response);
    }

    private ResponseCookie clearRefreshCookie() {

        return ResponseCookie
                .from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(0)
                .build();
    }

    private ResponseCookie createRefreshCookie(
            String refreshToken,
            OffsetDateTime expiresAt
    ) {

        long maxAge = Math.max(
                0,
                Duration.between(
                        OffsetDateTime.now(ZoneOffset.UTC),
                        expiresAt
                ).getSeconds()
        );

        return ResponseCookie
                .from(REFRESH_COOKIE_NAME, refreshToken)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(maxAge)
                .build();
    }
}