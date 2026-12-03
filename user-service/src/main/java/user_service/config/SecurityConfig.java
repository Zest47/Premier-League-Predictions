package user_service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.http.HttpMethod;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http
    ) throws Exception {

        http
            .csrf(csrf -> csrf.disable())

            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .exceptionHandling(exceptions -> exceptions

                .authenticationEntryPoint(
                    (request, response, exception) -> {

                        response.setStatus(401);
                        response.setHeader(
                            "Cache-Control", "no-store"
                        );
                        response.setContentType(
                            "application/json;charset=UTF-8"
                        );
                        response.getWriter().write(
                            "{\"error\":\"Unauthorized\"}"
                        );
                    }
                )

                .accessDeniedHandler(
                    (request, response, exception) -> {

                        response.setStatus(403);
                        response.setHeader(
                            "Cache-Control", "no-store"
                        );
                        response.setContentType(
                            "application/json;charset=UTF-8"
                        );
                        response.getWriter().write(
                            "{\"error\":\"Forbidden\"}"
                        );
                    }
                )
            )

            .authorizeHttpRequests(auth -> auth

                // Inscription publique
                .requestMatchers(
                    HttpMethod.POST, "/api/users"
                ).permitAll()

                // Connexion publique
                .requestMatchers(
                    HttpMethod.POST, "/api/auth/login"
                ).permitAll()

                // Renouvellement de session
                .requestMatchers(
                    HttpMethod.POST, "/api/auth/refresh"
                ).permitAll()

                // Déconnexion
                .requestMatchers(
                    HttpMethod.POST, "/api/auth/logout"
                ).permitAll()

                // Changement de mot de passe
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/users/change-password"
                ).authenticated()

                // Recuperation du mot de passe et verification publique
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/auth/forgot-password",
                    "/api/auth/reset-password",
                    "/api/auth/verify-email"
                ).permitAll()

                // Demande de verification authentifiee
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/users/request-email-verification"
                ).authenticated()

                // Consultation de son propre statut email
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/users/me/email-status"
                ).authenticated()

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/users/me/username-status"
                ).authenticated()

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/users/change-username"
                ).authenticated()

                // Consultation réservée aux administrateurs
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/users",
                    "/api/users/**"
                ).hasRole("ADMIN")

                // Toutes les autres requêtes
                .anyRequest().authenticated()
            )

            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }
}