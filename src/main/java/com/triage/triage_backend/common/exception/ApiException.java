package com.triage.triage_backend.common.exception;

import org.springframework.http.HttpStatus;

/** Lỗi nghiệp vụ kèm mã HTTP. GlobalExceptionHandler sẽ biến nó thành JSON lỗi. */

public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
