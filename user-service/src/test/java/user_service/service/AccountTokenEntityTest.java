package user_service.service;

import org.junit.jupiter.api.Test;

import user_service.entity.PasswordResetToken;
import user_service.entity.EmailVerificationToken;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

class AccountTokenEntityTest {

    private static final OffsetDateTime NOW =
            OffsetDateTime.parse("2026-01-01T12:00:00Z");

    private static final String HASH = "a".repeat(64);

    private PasswordResetToken resetToken() {
        return new PasswordResetToken(
                1L,
                HASH,
                NOW,
                NOW.plusMinutes(15)
        );
    }

    private EmailVerificationToken verificationToken() {
        return new EmailVerificationToken(
                1L,
                "test@example.invalid",
                HASH,
                NOW,
                NOW.plusHours(24)
        );
    }

    @Test
    void resetTokenInitiallyUsable() {
        assertTrue(resetToken().isUsable(NOW));
    }

    @Test
    void resetTokenUsableBeforeExpiration() {
        assertTrue(
                resetToken().isUsable(
                        NOW.plusMinutes(15).minusSeconds(1)
                )
        );
    }

    @Test
    void resetTokenExpiresAtExactDeadline() {
        assertFalse(
                resetToken().isUsable(
                        NOW.plusMinutes(15)
                )
        );
    }

    @Test
    void expiredResetTokenIsRejected() {
        assertFalse(
                resetToken().isUsable(
                        NOW.plusMinutes(16)
                )
        );
    }

    @Test
    void usedResetTokenIsRejected() {
        PasswordResetToken token = resetToken();

        token.markUsed(NOW);

        assertFalse(token.isUsable(NOW));
        assertEquals(NOW, token.getUsedAt());
    }

    @Test
    void revokedResetTokenIsRejected() {
        PasswordResetToken token = resetToken();

        token.revoke(NOW);

        assertFalse(token.isUsable(NOW));
        assertEquals(NOW, token.getRevokedAt());
    }

    @Test
    void verificationTokenInitiallyUsable() {
        assertTrue(
                verificationToken().isUsable(NOW)
        );
    }

    @Test
    void verificationTokenUsableBeforeExpiration() {
        assertTrue(
                verificationToken().isUsable(
                        NOW.plusHours(24).minusSeconds(1)
                )
        );
    }

    @Test
    void verificationTokenExpiresAtExactDeadline() {
        assertFalse(
                verificationToken().isUsable(
                        NOW.plusHours(24)
                )
        );
    }

    @Test
    void expiredVerificationTokenIsRejected() {
        assertFalse(
                verificationToken().isUsable(
                        NOW.plusHours(25)
                )
        );
    }

    @Test
    void usedVerificationTokenIsRejected() {
        EmailVerificationToken token =
                verificationToken();

        token.markUsed(NOW);

        assertFalse(token.isUsable(NOW));
        assertEquals(NOW, token.getUsedAt());
    }

    @Test
    void revokedVerificationTokenIsRejected() {
        EmailVerificationToken token =
                verificationToken();

        token.revoke(NOW);

        assertFalse(token.isUsable(NOW));
        assertEquals(NOW, token.getRevokedAt());
    }
}