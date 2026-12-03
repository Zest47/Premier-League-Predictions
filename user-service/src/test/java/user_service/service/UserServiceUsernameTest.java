package user_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import user_service.entity.User;
import user_service.exception.InvalidCredentialsException;
import user_service.repository.UserRepository;
import user_service.repository.PasswordResetTokenRepository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserServiceUsernameTest {

    private UserRepository users;
    private PasswordEncoder encoder;
    private RefreshTokenService refreshTokens;
    private PasswordResetTokenRepository resetTokens;

    private UserService service;
    private User user;

    private static final Long USER_ID = 10L;
    private static final String PASSWORD = "correct-password";
    private static final String HASH = "password-hash";

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        refreshTokens = mock(RefreshTokenService.class);
        resetTokens = mock(PasswordResetTokenRepository.class);

        service = new UserService(
                users,
                encoder,
                refreshTokens,
                resetTokens
        );

        user = new User();

        ReflectionTestUtils.setField(user, "id", USER_ID);

        user.setUsername("VerificationTest");
        user.setEmail("test@example.com");
        user.setPasswordHash(HASH);
        user.setRole(User.Role.USER);
        user.setCreatedAt(
                OffsetDateTime.now(ZoneOffset.UTC)
        );

        when(users.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(encoder.matches(PASSWORD, HASH))
                .thenReturn(true);

        when(users.saveAndFlush(user))
                .thenReturn(user);
    }

    private void assertError(
            HttpStatus status,
            String code,
            Runnable operation
    ) {
        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        operation::run
                );

        assertEquals(status, exception.getStatusCode());
        assertEquals(code, exception.getReason());
    }

    private void assertNoModification() {
        verify(users, never()).saveAndFlush(any(User.class));
        verifyNoInteractions(refreshTokens);
    }

    // TEST 01
    @Test
    void firstUsernameChangeSucceeds() {

        assertNull(user.getUsernameChangedAt());

        service.changeUsername(
                USER_ID,
                "NewUsername",
                PASSWORD
        );

        assertEquals("NewUsername", user.getUsername());
        assertNotNull(user.getUsernameChangedAt());

        verify(users).saveAndFlush(user);
        verify(refreshTokens).revokeAllSessions(USER_ID);
    }

    // TEST 02
    @Test
    void usernameChangePreservesAccountIdentity() {

        OffsetDateTime createdAt = user.getCreatedAt();

        service.changeUsername(
                USER_ID,
                "NewUsername",
                PASSWORD
        );

        assertEquals(USER_ID, user.getId());
        assertEquals("test@example.com", user.getEmail());
        assertEquals(HASH, user.getPasswordHash());
        assertEquals(User.Role.USER, user.getRole());
        assertEquals(createdAt, user.getCreatedAt());

        verifyNoInteractions(resetTokens);
    }

    // TEST 03
    @Test
    void nullUsernameIsRejected() {

        assertError(
                HttpStatus.BAD_REQUEST,
                "USERNAME_INVALID",
                () -> service.changeUsername(
                        USER_ID,
                        null,
                        PASSWORD
                )
        );

        assertNoModification();
    }

    // TEST 04
    @Test
    void shortUsernameIsRejected() {

        assertError(
                HttpStatus.BAD_REQUEST,
                "USERNAME_INVALID",
                () -> service.changeUsername(
                        USER_ID,
                        "ab",
                        PASSWORD
                )
        );

        assertNoModification();
    }

    // TEST 05
    @Test
    void longUsernameIsRejected() {

        assertError(
                HttpStatus.BAD_REQUEST,
                "USERNAME_INVALID",
                () -> service.changeUsername(
                        USER_ID,
                        "a".repeat(31),
                        PASSWORD
                )
        );

        assertNoModification();
    }

    // TEST 06
    @Test
    void invalidCharactersAreRejected() {

        String[] invalidUsernames = {
                "User Name",
                "User@Name",
                "User.Name",
                "User/Name",
                "User<script>",
                "Utilisateuré"
        };

        for (String username : invalidUsernames) {
            assertError(
                    HttpStatus.BAD_REQUEST,
                    "USERNAME_INVALID",
                    () -> service.changeUsername(
                            USER_ID,
                            username,
                            PASSWORD
                    )
            );
        }

        assertNoModification();
    }

    // TEST 07
    @Test
    void validSpecialCharactersAreAccepted() {

        service.changeUsername(
                USER_ID,
                "Player_2026-Test",
                PASSWORD
        );

        assertEquals(
                "Player_2026-Test",
                user.getUsername()
        );

        verify(refreshTokens).revokeAllSessions(USER_ID);
    }

    // TEST 08
    @Test
    void wrongPasswordIsRejected() {

        assertError(
                HttpStatus.BAD_REQUEST,
                "CURRENT_PASSWORD_INVALID",
                () -> service.changeUsername(
                        USER_ID,
                        "NewUsername",
                        "wrong-password"
                )
        );

        assertNoModification();
    }

    // TEST 09
    @Test
    void oversizedPasswordIsRejected() {

        assertError(
                HttpStatus.BAD_REQUEST,
                "CURRENT_PASSWORD_INVALID",
                () -> service.changeUsername(
                        USER_ID,
                        "NewUsername",
                        "a".repeat(73)
                )
        );

        assertNoModification();
    }

    // TEST 10
    @Test
    void unchangedUsernameIsRejected() {

        assertError(
                HttpStatus.BAD_REQUEST,
                "USERNAME_UNCHANGED",
                () -> service.changeUsername(
                        USER_ID,
                        "VerificationTest",
                        PASSWORD
                )
        );

        assertNoModification();
    }

    // TEST 11
    @Test
    void existingUsernameIsRejectedIgnoringCase() {

        when(users.existsByUsernameIgnoreCase(
                "existingplayer"
        )).thenReturn(true);

        assertError(
                HttpStatus.CONFLICT,
                "USERNAME_TAKEN",
                () -> service.changeUsername(
                        USER_ID,
                        "existingplayer",
                        PASSWORD
                )
        );

        assertNoModification();
    }

    // TEST 12
    @Test
    void usernameChangeBeforeThirtyDaysIsRejected() {

        OffsetDateTime previousChange =
                OffsetDateTime.now(ZoneOffset.UTC)
                        .minusDays(29);

        user.setUsernameChangedAt(previousChange);

        assertError(
                HttpStatus.CONFLICT,
                "USERNAME_COOLDOWN",
                () -> service.changeUsername(
                        USER_ID,
                        "NewUsername",
                        PASSWORD
                )
        );

        assertEquals(
                previousChange,
                user.getUsernameChangedAt()
        );

        assertNoModification();
    }

    // TEST 13
    @Test
    void usernameChangeAfterThirtyDaysSucceeds() {

        OffsetDateTime previousChange =
                OffsetDateTime.now(ZoneOffset.UTC)
                        .minusDays(31);

        user.setUsernameChangedAt(previousChange);

        service.changeUsername(
                USER_ID,
                "NewUsername",
                PASSWORD
        );

        assertEquals("NewUsername", user.getUsername());

        assertTrue(
                user.getUsernameChangedAt()
                        .isAfter(previousChange)
        );

        verify(refreshTokens).revokeAllSessions(USER_ID);
    }

    // TEST 14
    @Test
    void secondImmediateChangeIsRejected() {

        service.changeUsername(
                USER_ID,
                "FirstUsername",
                PASSWORD
        );

        assertError(
                HttpStatus.CONFLICT,
                "USERNAME_COOLDOWN",
                () -> service.changeUsername(
                        USER_ID,
                        "SecondUsername",
                        PASSWORD
                )
        );

        assertEquals("FirstUsername", user.getUsername());

        verify(users, times(1)).saveAndFlush(user);
        verify(refreshTokens, times(1))
                .revokeAllSessions(USER_ID);
    }

    // TEST 15
    @Test
    void missingUserIsRejected() {

        when(users.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                InvalidCredentialsException.class,
                () -> service.changeUsername(
                        USER_ID,
                        "NewUsername",
                        PASSWORD
                )
        );

        assertNoModification();
    }

    // TEST 16
    @Test
    void databaseUniqueConstraintViolationIsHandled() {

        when(users.saveAndFlush(user))
                .thenThrow(
                        new DataIntegrityViolationException(
                                "Duplicate username"
                        )
                );

        assertError(
                HttpStatus.CONFLICT,
                "USERNAME_TAKEN",
                () -> service.changeUsername(
                        USER_ID,
                        "NewUsername",
                        PASSWORD
                )
        );

        verifyNoInteractions(refreshTokens);
    }

    // TEST 17
    @Test
    void caseOnlyUsernameChangeIsAccepted() {

        service.changeUsername(
                USER_ID,
                "verificationtest",
                PASSWORD
        );

        assertEquals(
                "verificationtest",
                user.getUsername()
        );

        assertNotNull(user.getUsernameChangedAt());

        verify(refreshTokens).revokeAllSessions(USER_ID);
    }
}
