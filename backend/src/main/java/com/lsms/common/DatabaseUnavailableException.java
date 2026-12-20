package com.lsms.common;

/** Thrown when Firestore cannot be reached in time (network down, bad credentials, timeout). */
public class DatabaseUnavailableException extends RuntimeException {
    public DatabaseUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
