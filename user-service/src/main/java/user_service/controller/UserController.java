package user_service.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import user_service.dto.ChangePasswordRequest;
import user_service.dto.CreateUserRequest;
import user_service.dto.UserResponse;
import user_service.entity.User;
import user_service.service.UserService;
import user_service.service.TurnstileService;
import user_service.dto.ChangeUsernameRequest;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.HashMap;
import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private static final String REFRESH_COOKIE_NAME =
        "plp_refresh_token";

    @Value("${plp.auth.cookie.secure:true}")
    private boolean secureCookie;

    private final UserService userService;
    private final TurnstileService turnstileService;

    public UserController(
        UserService userService,
        TurnstileService turnstileService
        ) {
        this.userService = userService;
        this.turnstileService = turnstileService;
        }

    @PostMapping
        public ResponseEntity<UserResponse> register(
                @Valid @RequestBody CreateUserRequest request
        ) {
        turnstileService.verify(
                request.getTurnstileToken(),
                "register"
        );

        User user = userService.registerUser(
                request.getUsername(),
                request.getEmail(),
                request.getPassword()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(new UserResponse(user));
        }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication
    ) {

        userService.changePassword(
                (Long) authentication.getPrincipal(),
                request.getCurrentPassword(),
                request.getNewPassword()
        );

        ResponseCookie clearCookie = ResponseCookie
                .from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(0)
                .build();

        return ResponseEntity.noContent()
                .header(
                        HttpHeaders.SET_COOKIE,
                        clearCookie.toString()
                )
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .build();
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> findById(
            @PathVariable Long id
    ) {

        return userService.findById(id)
                .map(user ->
                        ResponseEntity.ok(new UserResponse(user))
                )
                .orElseGet(() ->
                        ResponseEntity.notFound().build()
                );
    }

    @GetMapping("/username/{username}")
    public ResponseEntity<UserResponse> findByUsername(
            @PathVariable String username
    ) {

        return userService.findByUsername(username)
                .map(user ->
                        ResponseEntity.ok(new UserResponse(user))
                )
                .orElseGet(() ->
                        ResponseEntity.notFound().build()
                );
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> findAll() {

        List<UserResponse> users = userService.findAllUsers()
                .stream()
                .map(UserResponse::new)
                .toList();

        return ResponseEntity.ok(users);
    }


        @GetMapping("/me/username-status")
        public ResponseEntity<?> getUsernameStatus(
                Authentication authentication
        ) {

        Long userId =
                (Long) authentication.getPrincipal();

        return userService.findById(userId)
                .<ResponseEntity<?>>map(user -> {

                        OffsetDateTime lastChange =
                                user.getUsernameChangedAt();

                        OffsetDateTime nextChange =
                                lastChange == null
                                        ? null
                                        : lastChange.plusDays(30);

                        boolean canChange =
                                nextChange == null
                                || !OffsetDateTime.now(ZoneOffset.UTC)
                                        .isBefore(nextChange);

                        Map<String, Object> response =
                                new HashMap<>();

                        response.put(
                                "username",
                                user.getUsername()
                        );

                        response.put(
                                "canChange",
                                canChange
                        );

                        response.put(
                                "lastChangedAt",
                                lastChange
                        );

                        response.put(
                                "nextChangeAt",
                                nextChange
                        );

                        return ResponseEntity.ok()
                                .header(
                                HttpHeaders.CACHE_CONTROL,
                                "no-store"
                                )
                                .body(response);

                })
                .orElseGet(() ->
                        ResponseEntity.status(401).build()
                );
        }

        @PostMapping("/change-username")
        public ResponseEntity<Void> changeUsername(
                @Valid @RequestBody ChangeUsernameRequest request,
                Authentication authentication
        ) {

        userService.changeUsername(
                (Long) authentication.getPrincipal(),
                request.newUsername(),
                request.currentPassword()
        );

        ResponseCookie clearCookie = ResponseCookie
                .from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(0)
                .build();

        return ResponseEntity.noContent()
                .header(
                        HttpHeaders.SET_COOKIE,
                        clearCookie.toString()
                )
                .header(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                )
                .build();
        }
}