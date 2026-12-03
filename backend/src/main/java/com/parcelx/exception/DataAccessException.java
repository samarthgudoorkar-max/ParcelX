package com.parcelx.exception;

/**
 * Wraps lower-level SQLite / JDBC persistence errors without leaking SQL internals.
 */
public class DataAccessException extends RuntimeException {

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }

    public DataAccessException(String message) {
        super(message);
    }
}
