package org.example.bugtracker.service;

import org.example.bugtracker.DTOs.BugData;
import org.example.bugtracker.DTOs.ReleaseData;
import org.example.bugtracker.DTOs.ValidationResult;
import org.springframework.stereotype.Service;

@Service
public class ValidationService {

    public ValidationResult validateLogin(
            String email,
            String password
    ) {
        if (email == null || email.isBlank()) {
            return ValidationResult.failure(
                    "Email is required"
            );
        }

        if (password == null || password.isBlank()) {
            return ValidationResult.failure(
                    "Password is required"
            );
        }

        return ValidationResult.success();
    }

    public ValidationResult validateBugData(BugData data) {

        if (data == null) {
            return ValidationResult.failure(
                    "Bug data is required"
            );
        }

        if (data.title() == null || data.title().isBlank()) {
            return ValidationResult.failure(
                    "Bug title is required"
            );
        }

        if (data.title().length() > 255) {
            return ValidationResult.failure(
                    "Bug title is too long"
            );
        }

        if (data.description() == null
                || data.description().isBlank()) {
            return ValidationResult.failure(
                    "Bug description is required"
            );
        }

        if (data.priority() == null) {
            return ValidationResult.failure(
                    "Bug priority is required"
            );
        }

        return ValidationResult.success();
    }

    public ValidationResult validateReleaseData(
            ReleaseData data
    ) {
        if (data == null) {
            return ValidationResult.failure(
                    "Release data is required"
            );
        }

        if (data.name() == null || data.name().isBlank()) {
            return ValidationResult.failure(
                    "Release name is required"
            );
        }

        if (data.name().length() > 255) {
            return ValidationResult.failure(
                    "Release name is too long"
            );
        }

        if (data.version() == null
                || data.version().isBlank()) {
            return ValidationResult.failure(
                    "Release version is required"
            );
        }

        if (data.version().length() > 255) {
            return ValidationResult.failure(
                    "Release version is too long"
            );
        }

        if (data.description() == null
                || data.description().isBlank()) {
            return ValidationResult.failure(
                    "Release description is required"
            );
        }

        return ValidationResult.success();
    }
}