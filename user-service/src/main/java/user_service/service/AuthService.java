package user_service.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import user_service.entity.User;
import user_service.exception.InvalidCredentialsException;
import user_service.repository.UserRepository;
import user_service.validation.PasswordValidator;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional
    public RefreshTokenService.RefreshResult login(
            String username,
            String password
    ) {

        User user = userRepository
                .findByUsernameIgnoreCaseForUpdate(username)
                .orElseThrow(() ->
                        new InvalidCredentialsException(
                                "Invalid username or password"
                        )
                );

        if (password == null
                || PasswordValidator.exceedsMaximumLength(password)
                || !passwordEncoder.matches(
                        password,
                        user.getPasswordHash()
                )) {

        throw new InvalidCredentialsException(
                "Invalid username or password"
        );
        }

        String accessToken = jwtService.generateToken(
                user.getId(),
                user.getUsername(),
                user.getRole().name()
        );

        RefreshTokenService.IssuedToken session =
                refreshTokenService.createSession(user);

        return new RefreshTokenService.RefreshResult(
                accessToken,
                session.refreshToken(),
                session.expiresAt(),
                user.getId(),
                user.getUsername(),
                user.getRole().name()
        );
    }
}