
package user_service.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import user_service.entity.User;
import user_service.entity.PasswordResetToken;
import user_service.entity.EmailVerificationToken;
import user_service.repository.UserRepository;
import user_service.repository.PasswordResetTokenRepository;
import user_service.repository.EmailVerificationTokenRepository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Locale;

@Service
public class AccountTokenService {

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository resetRepository;
    private final EmailVerificationTokenRepository verificationRepository;
    private final SecureTokenService secureTokenService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    public AccountTokenService(
            UserRepository userRepository,
            PasswordResetTokenRepository resetRepository,
            EmailVerificationTokenRepository verificationRepository,
            SecureTokenService secureTokenService,
            PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokenService
    ) {
        this.userRepository = userRepository;
        this.resetRepository = resetRepository;
        this.verificationRepository = verificationRepository;
        this.secureTokenService = secureTokenService;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
    }

    public record EmailToken(
            String email,
            String token
    ) {
        @Override
        public String toString() {
            return "EmailToken[REDACTED]";
        }
    }

    @Transactional
    public Optional<EmailToken> createPasswordReset(
            String email
    ) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }

        String normalizedEmail =
                email.trim().toLowerCase(Locale.ROOT);

        Optional<Long> candidateId =
        userRepository.findIdByEmailIgnoreCase(
                normalizedEmail
        );

        if (candidateId.isEmpty()) {
        return Optional.empty();
        }

        User user = userRepository
                .findByIdForUpdate(candidateId.get())
                .orElse(null);

        if (user == null
                || !user.isEmailVerified()
                || !user.getEmail().trim().equalsIgnoreCase(
                        normalizedEmail
                )) {
            return Optional.empty();
        }

        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        long recentRequests =
                resetRepository.countByUserIdAndCreatedAtAfter(
                        user.getId(),
                        now.minusHours(1)
                );

        if (recentRequests >= 3) {
            return Optional.empty();
        }

        String token = secureTokenService.generate();

        PasswordResetToken resetToken =
                new PasswordResetToken(
                        user.getId(),
                        secureTokenService.hash(token),
                        now,
                        now.plusMinutes(15)
                );

        resetRepository.save(resetToken);

        return Optional.of(
                new EmailToken(user.getEmail(), token)
        );
    }

    @Transactional
    public Optional<EmailToken> createEmailVerification(
            String username,
            String currentPassword
    ) {
        User user = userRepository
                .findByUsernameIgnoreCaseForUpdate(username)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Invalid credentials"
                        )
                );

        if (currentPassword == null
                || currentPassword.getBytes(
                        java.nio.charset.StandardCharsets.UTF_8
                ).length > 72
                || !passwordEncoder.matches(
                        currentPassword,
                        user.getPasswordHash()
                )) {
            throw new IllegalArgumentException(
                    "Invalid credentials"
            );
        }

        if (user.isEmailVerified()) {
            return Optional.empty();
        }

        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        long recentRequests =
                verificationRepository
                        .countByUserIdAndCreatedAtAfter(
                                user.getId(),
                                now.minusHours(1)
                        );

        if (recentRequests >= 3) {
            return Optional.empty();
        }

        String token = secureTokenService.generate();

        EmailVerificationToken verificationToken =
                new EmailVerificationToken(
                        user.getId(),
                        user.getEmail(),
                        secureTokenService.hash(token),
                        now,
                        now.plusHours(24)
                );

        verificationRepository.save(verificationToken);

        return Optional.of(
                new EmailToken(user.getEmail(), token)
        );
    }

    @Transactional
    public boolean verifyEmail(String token) {

        if (!secureTokenService.isValid(token)) {
            return false;
        }

        String hash = secureTokenService.hash(token);

        Optional<Long> userId =
                verificationRepository.findUserIdByTokenHash(
                        hash
                );

        if (userId.isEmpty()) {
            return false;
        }

        User user = userRepository
                .findByIdForUpdate(userId.get())
                .orElse(null);

        if (user == null) {
            return false;
        }

        EmailVerificationToken verificationToken =
                verificationRepository
                        .findByTokenHashForUpdate(hash)
                        .orElse(null);

        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        if (verificationToken == null
                || !verificationToken.isUsable(now)
                || user.isEmailVerified()
                || !user.getEmail().equals(
                        verificationToken.getEmail()
                )) {
            return false;
        }

        user.setEmailVerifiedAt(now);
        verificationToken.markUsed(now);

        userRepository.saveAndFlush(user);
        verificationRepository.saveAndFlush(
                verificationToken
        );

        verificationRepository.revokeAllForUser(
                user.getId(),
                now
        );

        return true;
    }

    @Transactional
    public boolean resetPassword(
            String token,
            String newPassword
    ) {
        if (!secureTokenService.isValid(token)
                || newPassword == null
                || newPassword.isBlank()
                || newPassword.length() < 8
                || newPassword.getBytes(
                        java.nio.charset.StandardCharsets.UTF_8
                ).length > 72) {
            return false;
        }

        String hash = secureTokenService.hash(token);

        Optional<Long> userId =
                resetRepository.findUserIdByTokenHash(hash);

        if (userId.isEmpty()) {
            return false;
        }

        User user = userRepository
                .findByIdForUpdate(userId.get())
                .orElse(null);

        if (user == null || !user.isEmailVerified()) {
            return false;
        }

        PasswordResetToken resetToken =
                resetRepository
                        .findByTokenHashForUpdate(hash)
                        .orElse(null);

        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        if (resetToken == null
                || !resetToken.isUsable(now)) {
            return false;
        }

        if (passwordEncoder.matches(
                newPassword,
                user.getPasswordHash()
        )) {
            return false;
        }

        user.setPasswordHash(
                passwordEncoder.encode(newPassword)
        );

        resetToken.markUsed(now);

        userRepository.saveAndFlush(user);
        resetRepository.saveAndFlush(resetToken);

        resetRepository.revokeAllForUser(
                user.getId(),
                now
        );

        refreshTokenService.revokeAllSessions(
                user.getId()
        );

        return true;
    }
}
