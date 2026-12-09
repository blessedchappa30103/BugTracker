package org.example.bugtracker.security;

import java.nio.charset.StandardCharsets;

public final class PasswordValidator {

    private PasswordValidator() {
    }

    public static void validate(String password) {

        if (password == null
                || password.isBlank()
                || password.length() < 8) {
            throw new IllegalArgumentException(
                    "Password must contain at least 8 characters"
            );
        }

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "Password must not exceed 72 bytes"
            );
        }
    }
}