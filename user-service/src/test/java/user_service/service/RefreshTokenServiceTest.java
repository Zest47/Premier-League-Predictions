package user_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import user_service.entity.RefreshToken;
import user_service.entity.User;
import user_service.repository.RefreshTokenRepository;
import user_service.repository.UserRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class RefreshTokenServiceTest {

    private static final String RAW_TOKEN = "A".repeat(43);

    private static final OffsetDateTime NOW =
            OffsetDateTime.parse("2026-11-26T20:00:00Z");

    private RefreshTokenRepository refreshTokenRepository;
    private UserRepository userRepository;
    private JwtService jwtService;

    private RefreshTokenService refreshTokenService;

    private User user;
    private RefreshToken currentToken;

    private UUID familyId;

    @BeforeEach
    void setUp() {

        refreshTokenRepository =
                mock(RefreshTokenRepository.class);

        userRepository =
                mock(UserRepository.class);

        jwtService =
                mock(JwtService.class);

        Clock fixedClock = Clock.fixed(
                Instant.parse("2026-11-26T20:00:00Z"),
                ZoneOffset.UTC
        );

        refreshTokenService = new RefreshTokenService(
                refreshTokenRepository,
                userRepository,
                jwtService,
                fixedClock
        );

        user = mock(User.class);

        when(user.getId()).thenReturn(7L);
        when(user.getUsername()).thenReturn("PasswordTest");
        when(user.getRole()).thenReturn(User.Role.USER);

        familyId = UUID.randomUUID();

        currentToken = mock(RefreshToken.class);

        when(currentToken.getFamilyId())
                .thenReturn(familyId);

        when(currentToken.isRevoked())
                .thenReturn(false);

        when(refreshTokenRepository.findUserIdByTokenHash(
                anyString()
        )).thenReturn(Optional.of(7L));

        when(userRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(user));

        when(refreshTokenRepository.findByTokenHashForUpdate(
                anyString()
        )).thenReturn(Optional.of(currentToken));
    }

    @Test
    void shouldRotateTokenWithThirtySecondsRemaining() {

        OffsetDateTime expiration = NOW.plusSeconds(30);

        when(currentToken.getExpiresAt())
                .thenReturn(expiration);

        when(jwtService.generateToken(
                7L,
                "PasswordTest",
                "USER"
        )).thenReturn("test-access-token");

        Optional<RefreshTokenService.RefreshResult> result =
                refreshTokenService.rotate(RAW_TOKEN);

        assertTrue(result.isPresent());

        assertEquals(
                expiration,
                result.get().expiresAt()
        );

        assertEquals(
                "test-access-token",
                result.get().accessToken()
        );

        assertNotEquals(
                RAW_TOKEN,
                result.get().refreshToken()
        );

        verify(currentToken).revoke();

        verify(refreshTokenRepository)
                .save(any(RefreshToken.class));
    }

    @Test
    void shouldRejectTokenWithFiveHundredMillisecondsRemaining() {

        when(currentToken.getExpiresAt())
                .thenReturn(NOW.plusNanos(500_000_000));

        assertRotationRejected();
    }

    @Test
    void shouldRejectTokenWithExactlyOneSecondRemaining() {

        when(currentToken.getExpiresAt())
                .thenReturn(NOW.plusSeconds(1));

        assertRotationRejected();
    }

    @Test
    void shouldRejectTokenAtExactExpiration() {

        when(currentToken.getExpiresAt())
                .thenReturn(NOW);

        assertRotationRejected();
    }

    @Test
    void shouldRejectExpiredToken() {

        when(currentToken.getExpiresAt())
                .thenReturn(NOW.minusSeconds(1));

        assertRotationRejected();
    }

    private void assertRotationRejected() {

        Optional<RefreshTokenService.RefreshResult> result =
                refreshTokenService.rotate(RAW_TOKEN);

        assertTrue(result.isEmpty());

        verify(currentToken, never()).revoke();

        verify(refreshTokenRepository, never())
                .save(any(RefreshToken.class));

        verifyNoInteractions(jwtService);
    }
}