package com.parcelx.util;

import com.parcelx.exception.InvalidInputException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reusable validation and input normalization helper for parcel operations.
 */
public final class ValidationUtil {

    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_DEPARTMENT_LENGTH = 80;
    public static final int MAX_DESCRIPTION_LENGTH = 300;
    public static final int MAX_REMARKS_LENGTH = 200;
    public static final int MAX_TRACKING_ID_LENGTH = 32;

    private static final Pattern TRACKING_ID_PATTERN = Pattern.compile("^[A-Z0-9-]{4,32}$");
    private static final Pattern CONTROL_CHARS_PATTERN = Pattern.compile("[\\p{Cntrl}&&[^\r\n\t]]");

    private ValidationUtil() {
        // Utility class; prevent instantiation.
    }

    /**
     * Validates a required text field (such as sender or recipient name).
     */
    public static String requireValidName(String rawValue, String fieldName) {
        if (rawValue == null) {
            throw new InvalidInputException(fieldName + " is required.");
        }
        String sanitized = stripControlChars(rawValue).trim();
        if (sanitized.isEmpty()) {
            throw new InvalidInputException(fieldName + " cannot be empty.");
        }
        if (sanitized.length() < 2) {
            throw new InvalidInputException(fieldName + " must be at least 2 characters long.");
        }
        if (sanitized.length() > MAX_NAME_LENGTH) {
            throw new InvalidInputException(
                    fieldName + " cannot exceed " + MAX_NAME_LENGTH + " characters."
            );
        }
        return sanitized;
    }

    /**
     * Validates an optional text field with a maximum length constraint.
     */
    public static String validateOptionalText(String rawValue, String fieldName, int maxLength) {
        if (rawValue == null) {
            return "";
        }
        String sanitized = stripControlChars(rawValue).trim();
        if (sanitized.length() > maxLength) {
            throw new InvalidInputException(
                    fieldName + " cannot exceed " + maxLength + " characters."
            );
        }
        return sanitized;
    }

    /**
     * Validates and normalizes a tracking ID to uppercase.
     */
    public static String requireValidTrackingId(String rawTrackingId) {
        if (rawTrackingId == null) {
            throw new InvalidInputException("Tracking ID is required.");
        }
        String normalized = rawTrackingId.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new InvalidInputException("Tracking ID cannot be empty.");
        }
        if (normalized.length() > MAX_TRACKING_ID_LENGTH || !TRACKING_ID_PATTERN.matcher(normalized).matches()) {
            throw new InvalidInputException(
                    "Invalid tracking ID format. Expected alphanumeric code such as 26951A0001."
            );
        }
        return normalized;
    }

    /**
     * Sanitizes optional search filter query parameters.
     */
    public static String normalizeSearchQuery(String rawQuery) {
        if (rawQuery == null) {
            return "";
        }
        return stripControlChars(rawQuery).trim();
    }

    private static String stripControlChars(String value) {
        return CONTROL_CHARS_PATTERN.matcher(value).replaceAll("");
    }
}
