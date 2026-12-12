package com.minecraft.backend.support;

import org.springframework.http.HttpStatus;

/** A failure with the HTTP status the API answers it with. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, message);
    }

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }

    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, message);
    }

    /** Something outside the backend (docker, the file system) failed. */
    public static ApiException failed(String message) {
        return new ApiException(HttpStatus.BAD_GATEWAY, message);
    }
}
