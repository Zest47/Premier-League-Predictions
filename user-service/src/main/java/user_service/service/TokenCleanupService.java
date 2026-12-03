package user_service.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import user_service.repository.PasswordResetTokenRepository;
import user_service.repository.EmailVerificationTokenRepository;
import user_service.repository.RefreshTokenRepository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Service
public class TokenCleanupService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    TokenCleanupService.class
            );

    private final PasswordResetTokenRepository resetRepository;

    private final EmailVerificationTokenRepository verificationRepository;

    private final RefreshTokenRepository refreshRepository;

    public TokenCleanupService(
            PasswordResetTokenRepository resetRepository,
            EmailVerificationTokenRepository verificationRepository,
            RefreshTokenRepository refreshRepository
    ) {
        this.resetRepository = resetRepository;
        this.verificationRepository = verificationRepository;
        this.refreshRepository = refreshRepository;
    }

    @Scheduled(
        fixedDelay = 86400000,
        initialDelay = 60000
    )
    @Transactional
    public void cleanupExpiredTokens() {

        OffsetDateTime cutoff =
                OffsetDateTime.now(ZoneOffset.UTC)
                        .minusDays(7);

        int resetDeleted =
                resetRepository.deleteExpiredBefore(cutoff);

        int verificationDeleted =
                verificationRepository.deleteExpiredBefore(cutoff);

        int refreshDeleted =
                refreshRepository.deleteExpiredBefore(cutoff);

        LOGGER.info(
                "Token cleanup: reset={}, verification={}, refresh={}",
                resetDeleted,
                verificationDeleted,
                refreshDeleted
        );
    }
}