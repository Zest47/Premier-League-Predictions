package user_service.service;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SecureTokenServiceTest {

    private final SecureTokenService service =
            new SecureTokenService();

    @Test
    void generatedTokenHasCorrectLength() {
        assertEquals(43, service.generate().length());
    }

    @Test
    void generatedTokenHasValidFormat() {
        assertTrue(service.isValid(service.generate()));
    }

    @Test
    void generatedTokensAreUniqueInSample() {
        Set<String> tokens = new HashSet<>();

        for (int i = 0; i < 1000; i++) {
            assertTrue(tokens.add(service.generate()));
        }
    }

    @Test
    void hashHasCorrectLengthAndFormat() {
        String hash = service.hash(service.generate());

        assertEquals(64, hash.length());
        assertTrue(hash.matches("[a-f0-9]{64}"));
    }

    @Test
    void sameTokenProducesSameHash() {
        String token = service.generate();

        assertEquals(
                service.hash(token),
                service.hash(token)
        );
    }

    @Test
    void differentTokensProduceDifferentHashes() {
        assertNotEquals(
                service.hash(service.generate()),
                service.hash(service.generate())
        );
    }

    @Test
    void nullTokenIsRejected() {
        assertFalse(service.isValid(null));
    }

    @Test
    void emptyTokenIsRejected() {
        assertFalse(service.isValid(""));
    }

    @Test
    void shortTokenIsRejected() {
        assertFalse(service.isValid("A".repeat(42)));
    }

    @Test
    void longTokenIsRejected() {
        assertFalse(service.isValid("A".repeat(44)));
    }

    @Test
    void forbiddenCharactersAreRejected() {
        assertFalse(
                service.isValid("A".repeat(42) + "+")
        );
    }

    @Test
    void invalidTokenCannotBeHashed() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.hash("invalid")
        );
    }
}