package user_service.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TurnstileService {

    private static final String VERIFY_URL =
            "https://challenges.cloudflare.com/turnstile/v0/siteverify";

    private final boolean enabled;
    private final String secretKey;
    private final Set<String> allowedHostnames;
    private final RestClient restClient;

    private final Cache<String, Boolean> usedTokens =
            Caffeine.newBuilder()
                    .expireAfterWrite(Duration.ofMinutes(5))
                    .maximumSize(100_000)
                    .build();
                    
    @Autowired
    public TurnstileService(
            @Value("${plp.turnstile.enabled:false}")
            boolean enabled,

            @Value("${plp.turnstile.secret-key:}")
            String secretKey,

            @Value("${plp.turnstile.allowed-hostnames:}")
            String hostnames
    ) {
        this.enabled = enabled;
        this.secretKey = secretKey;

        this.allowedHostnames = Arrays.stream(
                        hostnames.split(",")
                )
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());

        if (enabled && (
                secretKey.isBlank()
                || allowedHostnames.isEmpty()
        )) {
            throw new IllegalStateException(
                    "Turnstile configuration is incomplete"
            );
        }

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory factory =
                new JdkClientHttpRequestFactory(httpClient);

        factory.setReadTimeout(Duration.ofSeconds(8));

        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    TurnstileService(
            boolean enabled,
            String secretKey,
            Set<String> allowedHostnames,
            RestClient restClient
    ) {
        this.enabled = enabled;
        this.secretKey = secretKey;
        this.allowedHostnames = Set.copyOf(allowedHostnames);
        this.restClient = restClient;
    }

    public void verify(String token, String expectedAction) {

        if (!enabled) {
            return;
        }

        if (token == null
                || token.isBlank()
                || token.length() > 2048) {

            throw invalidToken();
        }

        if (usedTokens.asMap().putIfAbsent(
                token, Boolean.TRUE
        ) != null) {
            throw invalidToken();
        }

        MultiValueMap<String, String> form =
                new LinkedMultiValueMap<>();

        form.add("secret", secretKey);
        form.add("response", token);

        Map<?, ?> result;

        try {
            result = restClient.post()
                    .uri(VERIFY_URL)
                    .contentType(
                            MediaType.APPLICATION_FORM_URLENCODED
                    )
                    .body(form)
                    .retrieve()
                    .body(Map.class);

        } catch (Exception exception) {
            throw unavailable();
        }

        if (result == null
                || !(result.get("success") instanceof Boolean)) {
            throw unavailable();
        }

        if (!Boolean.TRUE.equals(result.get("success"))) {

            Object errors = result.get("error-codes");

            if (errors instanceof java.util.Collection<?> codes
                    && (
                        codes.contains("internal-error")
                        || codes.contains("invalid-input-secret")
                        || codes.contains("missing-input-secret")
                    )) {
                throw unavailable();
            }

            throw invalidToken();
        }

        Object hostname = result.get("hostname");

        if (!(hostname instanceof String host)
                || !allowedHostnames.contains(
                        host.toLowerCase(Locale.ROOT)
                )) {
            throw invalidToken();
        }

        if (!expectedAction.equals(result.get("action"))) {
            throw invalidToken();
        }
    }

    private ResponseStatusException invalidToken() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "TURNSTILE_INVALID"
        );
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "TURNSTILE_UNAVAILABLE"
        );
    }
}