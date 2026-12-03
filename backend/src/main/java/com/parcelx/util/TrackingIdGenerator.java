package com.parcelx.util;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Predicate;

/**
 * Generates unique, human-readable campus tracking IDs in the format PX-YYYYMMDD-XXXX.
 */
public class TrackingIdGenerator {

    private static final String PREFIX = "PX";
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final int CODE_LENGTH = 4;
    private static final int MAX_ATTEMPTS = 25;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;

    private final SecureRandom random;

    public TrackingIdGenerator() {
        this.random = new SecureRandom();
    }

    /**
     * Generates a tracking ID guaranteed not to collide with existing IDs checked via {@code existsChecker}.
     */
    public String generateUniqueId(Predicate<String> existsChecker) {
        String datePart = LocalDate.now().format(DATE_FORMAT);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String candidate = PREFIX + "-" + datePart + "-" + randomSuffix();
            if (existsChecker == null || !existsChecker.test(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique tracking ID after " + MAX_ATTEMPTS + " attempts.");
    }

    private String randomSuffix() {
        StringBuilder builder = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            int index = random.nextInt(ALPHABET.length());
            builder.append(ALPHABET.charAt(index));
        }
        return builder.toString();
    }
}
