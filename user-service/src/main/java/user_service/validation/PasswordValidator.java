package user_service.validation;

import java.nio.charset.StandardCharsets;

public final class PasswordValidator {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72;

    private PasswordValidator() {
    }

    public static void validate(String password) {

        if (password == null
                || password.isBlank()
                || password.length() < MIN_LENGTH) {

            throw new IllegalArgumentException(
                    "Password must contain at least 8 characters"
            );
        }

        if (exceedsMaximumLength(password)) {

            throw new IllegalArgumentException(
                    "Password must not exceed 72 bytes"
            );
        }
    }

    public static boolean exceedsMaximumLength(String password) {

        return password != null
                && password.getBytes(StandardCharsets.UTF_8).length
                        > MAX_BYTES;
    }
}