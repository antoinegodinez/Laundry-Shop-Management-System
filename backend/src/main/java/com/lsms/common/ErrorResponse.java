package com.lsms.common;

import java.util.Map;

/** The JSON body of every error response: { "error": "...", "fields": { "field": "message" } }. */
public record ErrorResponse(String error, Map<String, String> fields) {
    public static ErrorResponse of(String error) {
        return new ErrorResponse(error, Map.of());
    }
}
