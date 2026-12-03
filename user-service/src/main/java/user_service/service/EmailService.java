
package user_service.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class EmailService {

    private static final String BREVO_URL =
            "https://api.brevo.com/v3/smtp/email";

    private final boolean enabled;
    private final String apiKey;
    private final String fromAddress;
    private final String fromName;
    private final RestClient restClient;

    public EmailService(
            @Value("${plp.email.enabled:false}")
            boolean enabled,

            @Value("${plp.email.brevo.api-key:}")
            String apiKey,

            @Value("${plp.email.from-address:}")
            String fromAddress,

            @Value("${plp.email.from-name:Premier League Predictions}")
            String fromName
    ) {
        this.enabled = enabled;
        this.apiKey = apiKey;
        this.fromAddress = fromAddress;
        this.fromName = fromName;

        if (enabled && (
                apiKey.isBlank()
                || fromAddress.isBlank()
                || fromName.isBlank()
        )) {
            throw new IllegalStateException(
                    "Email configuration is incomplete"
            );
        }

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory factory =
                new JdkClientHttpRequestFactory(httpClient);

        factory.setReadTimeout(Duration.ofSeconds(10));

        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void sendEmail(
            String recipient,
            String subject,
            String textContent
    ) {
        if (!enabled) {
            throw new IllegalStateException(
                    "Email service is disabled"
            );
        }

        Map<String, Object> body = Map.of(
                "sender", Map.of(
                        "name", fromName,
                        "email", fromAddress
                ),
                "to", List.of(
                        Map.of("email", recipient)
                ),
                "subject", subject,
                "textContent", textContent
        );

        try {
            restClient.post()
                    .uri(BREVO_URL)
                    .header("api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Email delivery request failed"
            );
        }
    }
}
