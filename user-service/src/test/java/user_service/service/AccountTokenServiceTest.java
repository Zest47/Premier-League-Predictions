package user_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.security.crypto.password.PasswordEncoder;

import user_service.entity.User;
import user_service.entity.PasswordResetToken;
import user_service.entity.EmailVerificationToken;

import user_service.repository.UserRepository;
import user_service.repository.PasswordResetTokenRepository;
import user_service.repository.EmailVerificationTokenRepository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AccountTokenServiceTest {

    private UserRepository users;
    private PasswordResetTokenRepository resets;
    private EmailVerificationTokenRepository verifications;
    private PasswordEncoder encoder;
    private RefreshTokenService refresh;
    private SecureTokenService tokens;
    private AccountTokenService service;

    private User user;
    private String rawToken;
    private String hash;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        resets = mock(PasswordResetTokenRepository.class);
        verifications =
                mock(EmailVerificationTokenRepository.class);

        encoder = mock(PasswordEncoder.class);
        refresh = mock(RefreshTokenService.class);
        tokens = new SecureTokenService();

        service = new AccountTokenService(
                users,
                resets,
                verifications,
                tokens,
                encoder,
                refresh
        );

        user = mock(User.class);

        when(user.getId()).thenReturn(1L);
        when(user.getEmail())
                .thenReturn("test@example.invalid");

        when(user.getPasswordHash())
                .thenReturn("old-hash");

        when(user.isEmailVerified()).thenReturn(true);

        when(users.findByIdForUpdate(1L))
                .thenReturn(Optional.of(user));

        when(users.findIdByEmailIgnoreCase(
                "test@example.invalid"
        )).thenReturn(Optional.of(1L));

        when(users.findByUsernameIgnoreCaseForUpdate(
                "RecoveryTest"
        )).thenReturn(Optional.of(user));

        rawToken = tokens.generate();
        hash = tokens.hash(rawToken);
    }

    @Test
    void unknownEmailCannotRequestReset() {
        assertTrue(
                service.createPasswordReset(
                        "unknown@example.invalid"
                ).isEmpty()
        );

        verify(resets, never()).save(any());
    }

    @Test
    void unverifiedEmailCannotRequestReset() {
        when(user.isEmailVerified()).thenReturn(false);

        assertTrue(
                service.createPasswordReset(
                        "test@example.invalid"
                ).isEmpty()
        );

        verify(resets, never()).save(any());
    }

    @Test
    void verifiedEmailCanRequestReset() {
        assertTrue(
                service.createPasswordReset(
                        "test@example.invalid"
                ).isPresent()
        );

        verify(resets).save(any(PasswordResetToken.class));
    }

    @Test
    void emailIsNormalizedBeforeLookup() {
        assertTrue(
                service.createPasswordReset(
                        " TEST@EXAMPLE.INVALID "
                ).isPresent()
        );

        verify(users).findIdByEmailIgnoreCase(
                "test@example.invalid"
        );
    }

    @Test
    void fourthResetRequestIsRejected() {
        when(resets.countByUserIdAndCreatedAtAfter(
                eq(1L), any()
        )).thenReturn(3L);

        assertTrue(
                service.createPasswordReset(
                        "test@example.invalid"
                ).isEmpty()
        );

        verify(resets, never()).save(any());
    }

    @Test
    void wrongPasswordCannotRequestVerification() {
        when(user.isEmailVerified()).thenReturn(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.createEmailVerification(
                        "RecoveryTest",
                        "wrong-password"
                )
        );

        verify(verifications, never()).save(any());
    }

    @Test
    void correctPasswordCanRequestVerification() {
        when(user.isEmailVerified()).thenReturn(false);

        when(encoder.matches(
                "correct-password", "old-hash"
        )).thenReturn(true);

        assertTrue(
                service.createEmailVerification(
                        "RecoveryTest",
                        "correct-password"
                ).isPresent()
        );

        verify(verifications).save(
                any(EmailVerificationToken.class)
        );
    }

    @Test
    void verifiedAccountDoesNotRequestVerification() {
        when(encoder.matches(
                "correct-password", "old-hash"
        )).thenReturn(true);

        assertTrue(
                service.createEmailVerification(
                        "RecoveryTest",
                        "correct-password"
                ).isEmpty()
        );

        verify(verifications, never()).save(any());
    }

    @Test
    void fourthVerificationRequestIsRejected() {
        when(user.isEmailVerified()).thenReturn(false);

        when(encoder.matches(
                "correct-password", "old-hash"
        )).thenReturn(true);

        when(verifications.countByUserIdAndCreatedAtAfter(
                eq(1L), any()
        )).thenReturn(3L);

        assertTrue(
                service.createEmailVerification(
                        "RecoveryTest",
                        "correct-password"
                ).isEmpty()
        );

        verify(verifications, never()).save(any());
    }

    @Test
    void expiredResetTokenCannotChangePassword() {
        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        PasswordResetToken token =
                new PasswordResetToken(
                        1L,
                        hash,
                        now.minusMinutes(16),
                        now.minusMinutes(1)
                );

        when(resets.findUserIdByTokenHash(hash))
                .thenReturn(Optional.of(1L));

        when(resets.findByTokenHashForUpdate(hash))
                .thenReturn(Optional.of(token));

        assertFalse(
                service.resetPassword(
                        rawToken,
                        "NewPassword123!"
                )
        );

        verify(user, never()).setPasswordHash(anyString());
        verifyNoInteractions(refresh);
    }

    @Test
    void successfulResetRevokesTokensAndSessions() {
        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        PasswordResetToken token =
                new PasswordResetToken(
                        1L,
                        hash,
                        now,
                        now.plusMinutes(15)
                );

        when(resets.findUserIdByTokenHash(hash))
                .thenReturn(Optional.of(1L));

        when(resets.findByTokenHashForUpdate(hash))
                .thenReturn(Optional.of(token));

        when(encoder.encode("NewPassword123!"))
                .thenReturn("new-hash");

        assertTrue(
                service.resetPassword(
                        rawToken,
                        "NewPassword123!"
                )
        );

        assertNotNull(token.getUsedAt());

        verify(user).setPasswordHash("new-hash");
        verify(resets).revokeAllForUser(eq(1L), any());
        verify(refresh).revokeAllSessions(1L);

        assertFalse(
                service.resetPassword(
                        rawToken,
                        "AnotherPassword123!"
                )
        );
    }

    @Test
    void expiredVerificationTokenIsRejected() {
        when(user.isEmailVerified()).thenReturn(false);

        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        EmailVerificationToken token =
                new EmailVerificationToken(
                        1L,
                        "test@example.invalid",
                        hash,
                        now.minusHours(25),
                        now.minusHours(1)
                );

        when(verifications.findUserIdByTokenHash(hash))
                .thenReturn(Optional.of(1L));

        when(verifications.findByTokenHashForUpdate(hash))
                .thenReturn(Optional.of(token));

        assertFalse(service.verifyEmail(rawToken));

        verify(user, never()).setEmailVerifiedAt(any());
    }

    @Test
    void verificationTokenCannotVerifyDifferentEmail() {
        when(user.isEmailVerified()).thenReturn(false);

        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        EmailVerificationToken token =
                new EmailVerificationToken(
                        1L,
                        "different@example.invalid",
                        hash,
                        now,
                        now.plusHours(24)
                );

        when(verifications.findUserIdByTokenHash(hash))
                .thenReturn(Optional.of(1L));

        when(verifications.findByTokenHashForUpdate(hash))
                .thenReturn(Optional.of(token));

        assertFalse(service.verifyEmail(rawToken));

        verify(user, never()).setEmailVerifiedAt(any());
    }

    @Test
    void successfulVerificationRevokesOtherTokens() {
        when(user.isEmailVerified()).thenReturn(false);

        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        EmailVerificationToken token =
                new EmailVerificationToken(
                        1L,
                        "test@example.invalid",
                        hash,
                        now,
                        now.plusHours(24)
                );

        when(verifications.findUserIdByTokenHash(hash))
                .thenReturn(Optional.of(1L));

        when(verifications.findByTokenHashForUpdate(hash))
                .thenReturn(Optional.of(token));

        assertTrue(service.verifyEmail(rawToken));
        assertNotNull(token.getUsedAt());

        verify(user).setEmailVerifiedAt(any());

        verify(verifications)
                .revokeAllForUser(eq(1L), any());

        assertFalse(service.verifyEmail(rawToken));
    }
}