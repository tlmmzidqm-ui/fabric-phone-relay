package com.example.phone.storage;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

public final class PhoneNumberPolicy {
    public static final Pattern TEN_DIGIT = Pattern.compile("^[0-9]{10}$");

    private PhoneNumberPolicy() {}

    public static boolean isValid(String value) {
        return value != null && TEN_DIGIT.matcher(value).matches();
    }

    public static String normalizeOrNull(String value) {
        if (value == null) {
            return null;
        }
        String digits = value.replaceAll("[^0-9]", "");
        return isValid(digits) ? digits : null;
    }

    public static String generateImmutableTenDigit() {
        long n = ThreadLocalRandom.current().nextLong(1_000_000_000L, 10_000_000_000L);
        return Long.toString(n);
    }
}
