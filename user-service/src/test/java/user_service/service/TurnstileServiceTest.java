package user_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class TurnstileServiceTest {

    private static final String HOSTNAME =
            "premier-league-predictions-4rh.pages.dev";

    private RestClient client;
    private RestClient.ResponseSpec response;
    private TurnstileService service;

    @BeforeEach
    void setUp() {
        client = mock(
                RestClient.class,
                RETURNS_DEEP_STUBS
        );

        response = client.post()
                .uri(anyString())
                .contentType(any())
                .body(any(Object.class))
                .retrieve();

        service = new TurnstileService(
                true,
                "test-secret",
                Set.of(HOSTNAME),
                client
        );
    }

    private void mockResponse(Map<String, Object> body) {
        when(response.body(Map.class))
                .thenReturn(body);
    }

    private Map<String, Object> success(String action) {
        return Map.of(
                "success", true,
                "hostname", HOSTNAME,
                "action", action
        );
    }

    private void assertInvalid(
            String token,
            String action
    ) {
        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.verify(token, action)
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        assertEquals(
                "TURNSTILE_INVALID",
                exception.getReason()
        );
    }

    private void assertUnavailable() {
        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.verify(
                                "test-token", "login"
                        )
                );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getStatusCode()
        );

        assertEquals(
                "TURNSTILE_UNAVAILABLE",
                exception.getReason()
        );
    }

    @Test
    void acceptsValidLoginToken() {
        mockResponse(success("login"));

        assertDoesNotThrow(
                () -> service.verify("token-1", "login")
        );
    }

    @Test
    void acceptsValidRegistrationToken() {
        mockResponse(success("register"));

        assertDoesNotThrow(
                () -> service.verify("token-2", "register")
        );
    }

    @Test
    void rejectsMissingToken() {
        assertInvalid(null, "login");
    }

    @Test
    void rejectsEmptyToken() {
        assertInvalid("", "login");
    }

    @Test
    void rejectsBlankToken() {
        assertInvalid("   ", "login");
    }

    @Test
    void rejectsOversizedToken() {
        assertInvalid("a".repeat(2049), "login");
    }

    @Test
    void rejectsInvalidToken() {
        mockResponse(Map.of(
                "success", false,
                "error-codes",
                List.of("invalid-input-response")
        ));

        assertInvalid("invalid-token", "login");
    }

    @Test
    void rejectsExpiredToken() {
        mockResponse(Map.of(
                "success", false,
                "error-codes",
                List.of("timeout-or-duplicate")
        ));

        assertInvalid("expired-token", "login");
    }

    @Test
    void rejectsWrongHostname() {
        mockResponse(Map.of(
                "success", true,
                "hostname", "example.com",
                "action", "login"
        ));

        assertInvalid("wrong-host", "login");
    }

    @Test
    void rejectsMissingHostname() {
        mockResponse(Map.of(
                "success", true,
                "action", "login"
        ));

        assertInvalid("missing-host", "login");
    }

    @Test
    void rejectsWrongAction() {
        mockResponse(success("register"));

        assertInvalid("wrong-action", "login");
    }

    @Test
    void rejectsMissingAction() {
        mockResponse(Map.of(
                "success", true,
                "hostname", HOSTNAME
        ));

        assertInvalid("missing-action", "login");
    }

    @Test
    void rejectsTokenReuse() {
        mockResponse(success("login"));

        service.verify("reused-token", "login");

        assertInvalid("reused-token", "login");

        verify(response, times(1)).body(Map.class);
    }

    @Test
    void handlesCloudflareInternalError() {
        mockResponse(Map.of(
                "success", false,
                "error-codes",
                List.of("internal-error")
        ));

        assertUnavailable();
    }

    @Test
    void handlesInvalidSecret() {
        mockResponse(Map.of(
                "success", false,
                "error-codes",
                List.of("invalid-input-secret")
        ));

        assertUnavailable();
    }

    @Test
    void handlesNetworkFailure() {
        when(response.body(Map.class))
                .thenThrow(
                        new RuntimeException("Network failure")
                );

        assertUnavailable();
    }

    @Test
    void handlesEmptyResponse() {
        when(response.body(Map.class))
                .thenReturn(null);

        assertUnavailable();
    }

    @Test
    void handlesMalformedResponse() {
        mockResponse(Map.of(
                "success", "invalid"
        ));

        assertUnavailable();
    }

    @Test
    void allowsRequestsWhenDisabled() {
        RestClient unusedClient =
                mock(RestClient.class);

        TurnstileService disabledService =
                new TurnstileService(
                        false,
                        "",
                        Set.of(),
                        unusedClient
                );

        assertDoesNotThrow(
                () -> disabledService.verify(null, "login")
        );

        verifyNoInteractions(unusedClient);
    }

    @Test
    void rejectsIncompleteProductionConfiguration() {
        assertThrows(
                IllegalStateException.class,
                () -> new TurnstileService(
                        true,
                        "",
                        HOSTNAME
                )
        );
    }
}