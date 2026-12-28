package com.triage.triage_backend.common.exception;

import java.util.Map;

/** Mọi lỗi của API đều trả về cùng một dạng: {"error": {"status":..., "message":..., "fields":...}} */
public record ErrorResponse(Error error) {

    public record Error(int status, String message, Map<String, String> fields) { }

    public static ErrorResponse of(int status, String message) {
        return new ErrorResponse(new Error(status, message, null));
    }

    public static ErrorResponse of(int status, String message, Map<String, String> fields) {
        return new ErrorResponse(new Error(status, message, fields));
    }
}
