package user_service.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.google.common.net.InetAddresses;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final Cache<String, Bucket> buckets =
            Caffeine.newBuilder()
                    .expireAfterAccess(Duration.ofHours(2))
                    .maximumSize(100_000)
                    .build();

    @Value("${plp.rate-limit.enabled:false}")
    private boolean enabled;

    @Value("${plp.proxy.secret:}")
    private String proxySecret;

    @Value("${plp.proxy.required:false}")
    private boolean proxyRequired;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getServletPath();

        boolean login = "/api/auth/login".equals(path);
        boolean register = "/api/users".equals(path);
        boolean refresh = "/api/auth/refresh".equals(path);
        boolean logout = "/api/auth/logout".equals(path);

        boolean changePassword =
                "/api/users/change-password".equals(path);

        boolean changeUsername =
                "/api/users/change-username".equals(path);

        boolean forgotPassword =
                "/api/auth/forgot-password".equals(path);

        boolean resetPassword =
                "/api/auth/reset-password".equals(path);

        boolean verifyEmail =
                "/api/auth/verify-email".equals(path);

        boolean requestEmailVerification =
                "/api/users/request-email-verification".equals(path);

        boolean joinGroup = "/api/groups/join".equals(path);
        if (!joinGroup && !login
                && !register
                && !refresh
                && !logout
                && !changePassword
                && !forgotPassword
                && !resetPassword
                && !verifyEmail
                && !requestEmailVerification
                && !changeUsername) {

        filterChain.doFilter(request, response);
        return;
        }

        response.setHeader("Cache-Control", "no-store");

        String providedSecret =
                request.getHeader("X-PLP-Proxy-Secret");

        String forwardedIp =
                request.getHeader("X-PLP-Client-IP");

        boolean authenticatedProxy =
                proxySecret != null
                && !proxySecret.isBlank()
                && providedSecret != null
                && MessageDigest.isEqual(
                        proxySecret.getBytes(StandardCharsets.UTF_8),
                        providedSecret.getBytes(StandardCharsets.UTF_8)
                );

        if (proxyRequired && !authenticatedProxy) {
            response.sendError(
                    HttpServletResponse.SC_FORBIDDEN,
                    "Proxy authentication required"
            );
            return;
        }

        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = request.getRemoteAddr();

        if (authenticatedProxy) {

            if (forwardedIp == null
                    || !InetAddresses.isInetAddress(forwardedIp)) {

                response.setStatus(
                        HttpServletResponse.SC_BAD_REQUEST
                );

                response.setContentType(
                        "application/json;charset=UTF-8"
                );

                response.getWriter().write(
                        "{\"error\":\"Invalid client IP\"}"
                );

                return;
            }

            clientIp = InetAddresses.toAddrString(
                    InetAddresses.forString(forwardedIp)
            );
        }

        String action;
        int capacity;
        Duration refillPeriod;

        if (joinGroup) {
            action = "group-join"; capacity = 10; refillPeriod = Duration.ofMinutes(10);
        } else if (login) {
        action = "login";
        capacity = 10;
        refillPeriod = Duration.ofMinutes(1);

        } else if (register) {
        action = "register";
        capacity = 5;
        refillPeriod = Duration.ofHours(1);

        } else if (refresh) {
        action = "refresh";
        capacity = 30;
        refillPeriod = Duration.ofMinutes(1);

        } else if (changePassword) {
        action = "change-password";
        capacity = 5;
        refillPeriod = Duration.ofHours(1);

        } else if (changeUsername) {
        action = "change-username";
        capacity = 5;
        refillPeriod = Duration.ofHours(1); 
        } else if (forgotPassword) {
        action = "forgot-password";
        capacity = 5;
        refillPeriod = Duration.ofHours(1);

        } else if (resetPassword) {
        action = "reset-password";
        capacity = 10;
        refillPeriod = Duration.ofMinutes(1);

        } else if (verifyEmail) {
        action = "verify-email";
        capacity = 10;
        refillPeriod = Duration.ofMinutes(1);

        } else if (requestEmailVerification) {
        action = "request-email-verification";
        capacity = 5;
        refillPeriod = Duration.ofHours(1);

        } else {
        action = "logout";
        capacity = 30;
        refillPeriod = Duration.ofMinutes(1);
        }

        String key = action + ":" + clientIp;

        Bucket bucket = buckets.get(key, ignored -> {

            Bandwidth limit = Bandwidth.builder()
                    .capacity(capacity)
                    .refillGreedy(capacity, refillPeriod)
                    .build();

            return Bucket.builder()
                    .addLimit(limit)
                    .build();
        });

        ConsumptionProbe probe =
                bucket.tryConsumeAndReturnRemaining(1);

        if (!probe.isConsumed()) {

            long retryAfter = Math.max(
                    1,
                    TimeUnit.NANOSECONDS.toSeconds(
                            probe.getNanosToWaitForRefill()
                    ) + 1
            );

            response.setStatus(429);

            response.setHeader(
                    "Retry-After",
                    String.valueOf(retryAfter)
            );

            response.setContentType(
                    "application/json;charset=UTF-8"
            );

            response.getWriter().write(
                    "{\"error\":\"Trop de tentatives. Veuillez réessayer plus tard.\"}"
            );

            return;
        }

        filterChain.doFilter(request, response);
    }
}
