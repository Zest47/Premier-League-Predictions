package user_service.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import user_service.entity.User;
import user_service.exception.InvalidCredentialsException;
import user_service.repository.UserRepository;
import user_service.validation.PasswordValidator;
import user_service.repository.PasswordResetTokenRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.time.ZoneOffset;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final PasswordResetTokenRepository passwordResetTokenRepository;

    public UserService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        RefreshTokenService refreshTokenService,
        PasswordResetTokenRepository passwordResetTokenRepository
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
    }

    /**
     * Inscrit un nouvel utilisateur.
     */
    public User registerUser(
            String username,
            String email,
            String password
    ) {

        String normalizedEmail = email.trim()
        .toLowerCase(java.util.Locale.ROOT);

        PasswordValidator.validate(password);

        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new IllegalArgumentException("Username already exists");
        }

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalArgumentException("Email already exists");
        }

        User user = new User();

        user.setUsername(username);
        user.setEmail(normalizedEmail);

        String passwordHash = passwordEncoder.encode(password);
        user.setPasswordHash(passwordHash);

        user.setRole(User.Role.USER);
        user.setCreatedAt(OffsetDateTime.now());

        return userRepository.save(user);
    }

    /**
     * Modifie le mot de passe et révoque toutes les sessions.
     */
    @Transactional
    public void changePassword(
        Long userId,
        String currentPassword,
        String newPassword
    ) {

        PasswordValidator.validate(newPassword);

        User user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new InvalidCredentialsException(
                                "Invalid credentials"
                        )
                );

        if (currentPassword == null
                || PasswordValidator.exceedsMaximumLength(currentPassword)
                || !passwordEncoder.matches(
                        currentPassword,
                        user.getPasswordHash()
                )) {

            throw new InvalidCredentialsException(
                    "Current password is incorrect"
            );
        }

        if (passwordEncoder.matches(
                newPassword,
                user.getPasswordHash()
        )) {

            throw new IllegalArgumentException(
                    "New password must be different from current password"
            );
        }

        user.setPasswordHash(
                passwordEncoder.encode(newPassword)
        );

        userRepository.saveAndFlush(user);

        passwordResetTokenRepository.revokeAllForUser(
            user.getId(),
            OffsetDateTime.now(java.time.ZoneOffset.UTC)
    );

        refreshTokenService.revokeAllSessions(user.getId());
    }


    @Transactional
    public void changeUsername(
            Long userId,
            String newUsername,
            String currentPassword
    ) {

        if (newUsername == null
                || !newUsername.matches("[A-Za-z0-9_-]{3,30}")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "USERNAME_INVALID"
            );
        }

        User user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new InvalidCredentialsException(
                                "Invalid credentials"
                        )
                );

        if (currentPassword == null
                || PasswordValidator.exceedsMaximumLength(
                        currentPassword
                )
                || !passwordEncoder.matches(
                        currentPassword,
                        user.getPasswordHash()
                )) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "CURRENT_PASSWORD_INVALID"
            );
        }

        if (user.getUsername().equals(newUsername)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "USERNAME_UNCHANGED"
            );
        }

        OffsetDateTime now =
                OffsetDateTime.now(ZoneOffset.UTC);

        OffsetDateTime lastChange =
                user.getUsernameChangedAt();

        if (lastChange != null
                && now.isBefore(lastChange.plusDays(30))) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "USERNAME_COOLDOWN"
            );
        }

        if (!user.getUsername().equalsIgnoreCase(newUsername)
                && userRepository.existsByUsernameIgnoreCase(
                        newUsername
                )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "USERNAME_TAKEN"
            );
        }

        user.setUsername(newUsername);
        user.setUsernameChangedAt(now);

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "USERNAME_TAKEN"
            );
        }

        refreshTokenService.revokeAllSessions(userId);
    }


    /**
     * Recherche un utilisateur par son identifiant.
     */
    public Optional<User> findById(Long id) {
        return userRepository.findById(id);
    }

    /**
     * Recherche un utilisateur par son username.
     */
    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsernameIgnoreCase(username);
    }

    /**
     * Recherche un utilisateur par son email.
     */
    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email.trim());
    }

    /**
     * Récupère tous les utilisateurs.
     */
    public List<User> findAllUsers() {
        return userRepository.findAll();
    }
}