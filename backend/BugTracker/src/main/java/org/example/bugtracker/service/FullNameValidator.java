package org.example.bugtracker.service;

import java.util.regex.Pattern;

public final class FullNameValidator {
    private static final Pattern EDGE_SPACES = Pattern.compile("\\A +| +\\z");
    private static final Pattern NAME = Pattern.compile(
            "\\p{L}[\\p{L}\\p{Mn}\\p{Mc}]*(?:(?: +|[-'’])\\p{L}[\\p{L}\\p{Mn}\\p{Mc}]*)*"
    );
    // Exclude the information emoji and non-diacritic formatting marks from the letter and mark categories.
    private static final Pattern EXCLUDED_CHARACTERS = Pattern.compile(
            "[\\x{034F}\\x{180B}-\\x{180D}\\x{180F}\\x{2139}\\x{FE00}-\\x{FE0F}\\x{E0100}-\\x{E01EF}]"
    );

    private FullNameValidator() {
    }

    public static String normalizeAndValidate(String fullName) {
        if (fullName == null) {
            throw new IllegalArgumentException("Full name is required");
        }

        String name = EDGE_SPACES.matcher(fullName).replaceAll("");
        int length = name.codePointCount(0, name.length());
        if (length < 2 || length > 150) {
            throw new IllegalArgumentException("Full name must contain 2 to 150 Unicode characters");
        }
        if (!NAME.matcher(name).matches() || EXCLUDED_CHARACTERS.matcher(name).find()) {
            throw new IllegalArgumentException("Full name must contain letters separated by spaces, hyphens or apostrophes");
        }
        return name;
    }
}
