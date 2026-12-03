package com.parcelx.exception;

/**
 * Thrown when a requested parcel status update violates the allowed lifecycle transitions.
 */
public class InvalidStatusTransitionException extends RuntimeException {

    public InvalidStatusTransitionException(String message) {
        super(message);
    }
}
