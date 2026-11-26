package user_service.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

import user_service.entity.RefreshToken;
import user_service.entity.User;
import user_service.repository.RefreshTokenRepository;
import user_service.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.time.Clock;

@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final int EXPIRATION_DAYS = 30;
    private static final int MIN_REMAINING_SECONDS = 1;

    private final SecureRandom secureRandom = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final Clock clock;

    @Autowired
    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            UserRepository userRepository,
            JwtService jwtService
    ) {
        this(
                refreshTokenRepository,
                userRepository,
                jwtService,
                Clock.systemUTC()
        );
    }

    RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            UserRepository userRepository,
            JwtService jwtService,
            Clock clock
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    public record IssuedToken(
            String refreshToken,
            OffsetDateTime expiresAt
    ) {}

    public record RefreshResult(
            String accessToken,
            String refreshToken,
            OffsetDateTime expiresAt,
            Long userId,
            String username,
            String role
    ) {}

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];

        secureRandom.nextBytes(bytes);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    rawToken.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "SHA-256 unavailable", e
            );
        }
    }

    private boolean isValidFormat(String rawToken) {
        return rawToken != null
                && rawToken.matches("[A-Za-z0-9_-]{43}");
    }

    private OffsetDateTime nowUtc() {
        return OffsetDateTime.now(clock)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MICROS);
    }

    private IssuedToken issueToken(
            User user,
            UUID familyId,
            OffsetDateTime createdAt,
            OffsetDateTime expiresAt
    ) {
        String rawToken = generateRawToken();

        RefreshToken refreshToken = new RefreshToken(
                user,
                hashToken(rawToken),
                familyId,
                createdAt,
                expiresAt
        );

        refreshTokenRepository.save(refreshToken);

        return new IssuedToken(rawToken, expiresAt);
    }

    @Transactional
    public IssuedToken createSession(User user) {

        User lockedUser = userRepository
                .findByIdForUpdate(user.getId())
                .orElseThrow();

        OffsetDateTime now = nowUtc();

        return issueToken(
                lockedUser,
                UUID.randomUUID(),
                now,
                now.plusDays(EXPIRATION_DAYS)
        );
    }

    @Transactional
    public Optional<RefreshResult> rotate(String rawToken) {

        if (!isValidFormat(rawToken)) {
            return Optional.empty();
        }

        String tokenHash = hashToken(rawToken);

        Optional<Long> userId =
                refreshTokenRepository.findUserIdByTokenHash(
                        tokenHash
                );

        if (userId.isEmpty()) {
            return Optional.empty();
        }

        Optional<User> lockedUser =
                userRepository.findByIdForUpdate(userId.get());

        if (lockedUser.isEmpty()) {
            return Optional.empty();
        }

        Optional<RefreshToken> existing =
                refreshTokenRepository.findByTokenHashForUpdate(
                        tokenHash
                );

        if (existing.isEmpty()) {
            return Optional.empty();
        }

        RefreshToken current = existing.get();

        OffsetDateTime now = nowUtc();

        if (current.isRevoked()) {
            refreshTokenRepository.revokeFamily(
                    current.getFamilyId(),
                    now
            );

            return Optional.empty();
        }

        if (!current.getExpiresAt().isAfter(
                now.plusSeconds(MIN_REMAINING_SECONDS)
        )) {
            return Optional.empty();
        }

        User user = lockedUser.get();

        current.revoke();

        IssuedToken replacement = issueToken(
                user,
                current.getFamilyId(),
                now,
                current.getExpiresAt()
        );

        String accessToken = jwtService.generateToken(
                user.getId(),
                user.getUsername(),
                user.getRole().name()
        );

        return Optional.of(new RefreshResult(
                accessToken,
                replacement.refreshToken(),
                replacement.expiresAt(),
                user.getId(),
                user.getUsername(),
                user.getRole().name()
        ));
    }

    @Transactional
    public void revokeSession(String rawToken) {

        if (!isValidFormat(rawToken)) {
            return;
        }

        String tokenHash = hashToken(rawToken);

        Optional<Long> userId =
                refreshTokenRepository.findUserIdByTokenHash(
                        tokenHash
                );

        if (userId.isEmpty()) {
            return;
        }

        if (userRepository.findByIdForUpdate(
                userId.get()
        ).isEmpty()) {
            return;
        }

        refreshTokenRepository.findByTokenHashForUpdate(
                tokenHash
        ).ifPresent(token ->
                refreshTokenRepository.revokeFamily(
                        token.getFamilyId(),
                        OffsetDateTime.now(ZoneOffset.UTC)
                )
        );
    }

    @Transactional
    public void revokeAllSessions(Long userId) {

        if (userRepository.findByIdForUpdate(
                userId
        ).isEmpty()) {
            return;
        }

        refreshTokenRepository.revokeAllByUserId(
                userId,
                OffsetDateTime.now(ZoneOffset.UTC)
        );
    }
}