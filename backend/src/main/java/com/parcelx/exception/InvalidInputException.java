package com.parcelx.exception;

/**
 * Thrown when client or caller supplies missing, blank, or malformed parcel input.
 */
public class InvalidInputException extends RuntimeException {

    public InvalidInputException(String message) {
        super(message);
    }

    public InvalidInputException(String message, Throwable cause) {
        super(message, cause);
    }
}
