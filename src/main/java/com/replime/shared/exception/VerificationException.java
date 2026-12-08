package com.replime.shared.exception;

import org.springframework.http.HttpStatus;

public class VerificationException extends RuntimeException {

    private final HttpStatus status;

    public VerificationException(String message) {
        super(message);
        this.status = HttpStatus.BAD_REQUEST;
    }

    public VerificationException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}