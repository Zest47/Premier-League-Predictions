
package user_service.config;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import org.springframework.test.util.ReflectionTestUtils;

import user_service.entity.User;
import user_service.repository.UserRepository;
import user_service.service.JwtService;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {

    private static final String TEST_SECRET =
            "plp-test-signing-key-not-for-production-2026";

    private static final String OTHER_SECRET =
            "different-test-signing-key-not-for-production";

    private static final Long USER_ID = 10L;

    private JwtService jwtService;
    private UserRepository users;
    private JwtAuthenticationFilter filter;
    private User user;

    @BeforeEach
    void setUp() {

        SecurityContextHolder.clearContext();

        jwtService = new JwtService();

        ReflectionTestUtils.setField(
                jwtService,
                "secret",
                TEST_SECRET
        );

        users = mock(UserRepository.class);

        filter = new JwtAuthenticationFilter(
                jwtService,
                users
        );

        user = new User();

        ReflectionTestUtils.setField(
                user,
                "id",
                USER_ID
        );

        user.setUsername("OriginalUsername");
        user.setRole(User.Role.USER);

        when(users.findById(USER_ID))
                .thenReturn(Optional.of(user));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Authentication authenticate(
            String authorization
    ) throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest();

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        MockFilterChain chain =
                new MockFilterChain();

        request.setMethod("GET");
        request.setRequestURI(
                "/api/users/me/username-status"
        );

        if (authorization != null) {
            request.addHeader(
                    "Authorization",
                    authorization
            );
        }

        filter.doFilter(
                request,
                response,
                chain
        );

        assertNotNull(chain.getRequest());

        return SecurityContextHolder
                .getContext()
                .getAuthentication();
    }

    private String validToken() {
        return jwtService.generateToken(
                USER_ID,
                "OriginalUsername",
                "USER"
        );
    }

    private String customToken(
            Long userId,
            Date expiration,
            String signingSecret
    ) {
        var builder = Jwts.builder()
                .subject("OriginalUsername")
                .claim("role", "USER")
                .issuedAt(
                        new Date(
                                System.currentTimeMillis()
                                        - 120_000
                        )
                );

        if (userId != null) {
            builder.claim("userId", userId);
        }

        if (expiration != null) {
            builder.expiration(expiration);
        }

        return builder
                .signWith(
                        Keys.hmacShaKeyFor(
                                signingSecret.getBytes(
                                        StandardCharsets.UTF_8
                                )
                        )
                )
                .compact();
    }

    // TEST 01
    @Test
    void validJwtAuthenticatesPermanentUserId()
            throws Exception {

        Authentication authentication =
                authenticate(
                        "Bearer " + validToken()
                );

        assertNotNull(authentication);
        assertTrue(authentication.isAuthenticated());

        assertEquals(
                USER_ID,
                authentication.getPrincipal()
        );

        assertEquals(
                "10",
                authentication.getName()
        );

        verify(users).findById(USER_ID);
    }

    // TEST 02
    @Test
    void tokenRemainsAssociatedWithRenamedUser()
            throws Exception {

        String oldToken = validToken();

        user.setUsername("RenamedUsername");

        Authentication authentication =
                authenticate("Bearer " + oldToken);

        assertNotNull(authentication);

        assertEquals(
                USER_ID,
                authentication.getPrincipal()
        );

        verify(users).findById(USER_ID);

        verify(users, never())
                .findByUsernameIgnoreCase(anyString());
    }

    // TEST 03
    @Test
    void reassignedUsernameCannotChangeTokenIdentity()
            throws Exception {

        String oldToken = validToken();

        user.setUsername("RenamedUsername");

        User otherUser = new User();

        ReflectionTestUtils.setField(
                otherUser,
                "id",
                20L
        );

        otherUser.setUsername("OriginalUsername");
        otherUser.setRole(User.Role.USER);

        when(users.findByUsernameIgnoreCase(
                "OriginalUsername"
        )).thenReturn(Optional.of(otherUser));

        Authentication authentication =
                authenticate("Bearer " + oldToken);

        assertNotNull(authentication);

        assertEquals(
                USER_ID,
                authentication.getPrincipal()
        );

        assertNotEquals(
                20L,
                authentication.getPrincipal()
        );

        verify(users, never())
                .findByUsernameIgnoreCase(anyString());
    }

    // TEST 04
    @Test
    void currentDatabaseRoleOverridesOldJwtRole()
            throws Exception {

        String token = jwtService.generateToken(
                USER_ID,
                "OriginalUsername",
                "ADMIN"
        );

        user.setRole(User.Role.USER);

        Authentication authentication =
                authenticate("Bearer " + token);

        assertNotNull(authentication);

        assertTrue(
                authentication.getAuthorities()
                        .stream()
                        .anyMatch(authority ->
                                authority.getAuthority()
                                        .equals("ROLE_USER")
                        )
        );

        assertFalse(
                authentication.getAuthorities()
                        .stream()
                        .anyMatch(authority ->
                                authority.getAuthority()
                                        .equals("ROLE_ADMIN")
                        )
        );
    }

    // TEST 05
    @Test
    void missingAuthorizationDoesNotAuthenticate()
            throws Exception {

        assertNull(authenticate(null));

        verifyNoInteractions(users);
    }

    // TEST 06
    @Test
    void malformedJwtIsRejected()
            throws Exception {

        assertNull(
                authenticate("Bearer invalid.jwt.token")
        );

        verifyNoInteractions(users);
    }

    // TEST 07
    @Test
    void invalidSignatureIsRejected()
            throws Exception {

        String token = customToken(
                USER_ID,
                new Date(
                        System.currentTimeMillis()
                                + 60_000
                ),
                OTHER_SECRET
        );

        assertNull(authenticate("Bearer " + token));

        verifyNoInteractions(users);
    }

    // TEST 08
    @Test
    void expiredJwtIsRejected()
            throws Exception {

        String token = customToken(
                USER_ID,
                new Date(
                        System.currentTimeMillis()
                                - 60_000
                ),
                TEST_SECRET
        );

        assertNull(authenticate("Bearer " + token));

        verifyNoInteractions(users);
    }

    // TEST 09
    @Test
    void missingUserIdIsRejected()
            throws Exception {

        String token = customToken(
                null,
                new Date(
                        System.currentTimeMillis()
                                + 60_000
                ),
                TEST_SECRET
        );

        assertNull(authenticate("Bearer " + token));

        verifyNoInteractions(users);
    }

    // TEST 10
    @Test
    void nonPositiveUserIdsAreRejected()
            throws Exception {

        for (Long invalidId : List.of(0L, -1L)) {

            String token = customToken(
                    invalidId,
                    new Date(
                            System.currentTimeMillis()
                                    + 60_000
                    ),
                    TEST_SECRET
            );

            assertNull(
                    authenticate("Bearer " + token)
            );
        }

        verifyNoInteractions(users);
    }

    // TEST 11
    @Test
    void missingExpirationIsRejected()
            throws Exception {

        String token = customToken(
                USER_ID,
                null,
                TEST_SECRET
        );

        assertNull(authenticate("Bearer " + token));

        verifyNoInteractions(users);
    }

    // TEST 12
    @Test
    void deletedUserCannotAuthenticate()
            throws Exception {

        when(users.findById(USER_ID))
                .thenReturn(Optional.empty());

        assertNull(
                authenticate("Bearer " + validToken())
        );

        verify(users).findById(USER_ID);
    }

    // TEST 13
    @Test
    void existingAuthenticationIsNotOverwritten()
            throws Exception {

        Authentication existing =
                new UsernamePasswordAuthenticationToken(
                        99L,
                        null,
                        List.of()
                );

        SecurityContextHolder
                .getContext()
                .setAuthentication(existing);

        Authentication result =
                authenticate("Bearer " + validToken());

        assertSame(existing, result);

        verifyNoInteractions(users);
    }
}
