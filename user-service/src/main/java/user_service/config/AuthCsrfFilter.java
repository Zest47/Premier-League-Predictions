package user_service.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

@Component
public class AuthCsrfFilter extends OncePerRequestFilter {

    private static final Set<String> PROTECTED_PATHS = Set.of(
        "/api/auth/login",
        "/api/auth/refresh",
        "/api/auth/logout",
        "/api/users/change-password",
        "/api/auth/forgot-password",
        "/api/auth/reset-password",
        "/api/auth/verify-email",
        "/api/users/request-email-verification",
        "/api/users/change-username"
    );

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        if (!"POST".equalsIgnoreCase(request.getMethod())
                || !PROTECTED_PATHS.contains(
                        request.getServletPath()
                )) {

            filterChain.doFilter(request, response);
            return;
        }

        String csrfHeader =
                request.getHeader("X-PLP-CSRF");

        if (!"1".equals(csrfHeader)) {

            response.setStatus(
                    HttpServletResponse.SC_FORBIDDEN
            );

            response.setHeader(
                    "Cache-Control",
                    "no-store"
            );

            response.setContentType(
                    "application/json;charset=UTF-8"
            );

            response.getWriter().write(
                    "{\"error\":\"CSRF validation failed\"}"
            );

            return;
        }

        filterChain.doFilter(request, response);
    }
}