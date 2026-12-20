package com.lsms.common;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** A business error with an HTTP status and a message that is safe to show to the user. */
public class AppException extends RuntimeException {
    private final HttpStatus status;
    private final Map<String, String> fields;

    public AppException(HttpStatus status, String message) {
        this(status, message, Map.of());
    }

    public AppException(HttpStatus status, String message, Map<String, String> fields) {
        super(message);
        this.status = status;
        this.fields = fields;
    }

    public HttpStatus getStatus() { return status; }
    public Map<String, String> getFields() { return fields; }

    public static AppException notFound(String what) {
        return new AppException(HttpStatus.NOT_FOUND, what + " was not found.");
    }
    public static AppException badRequest(String message) {
        return new AppException(HttpStatus.BAD_REQUEST, message);
    }
    public static AppException field(String field, String message) {
        return new AppException(HttpStatus.BAD_REQUEST, message, Map.of(field, message));
    }
    public static AppException conflict(String message) {
        return new AppException(HttpStatus.CONFLICT, message);
    }
    public static AppException forbidden(String message) {
        return new AppException(HttpStatus.FORBIDDEN, message);
    }
}
