package com.studymate.exception;

import org.springframework.http.HttpStatus;

public class AiGenerationException extends RuntimeException {

    private final HttpStatus httpStatus;

    public AiGenerationException(String message) {
        this(HttpStatus.BAD_GATEWAY, message, null);
    }

    public AiGenerationException(String message, Throwable cause) {
        this(HttpStatus.BAD_GATEWAY, message, cause);
    }

    public AiGenerationException(HttpStatus httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus == null ? HttpStatus.BAD_GATEWAY : httpStatus;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
