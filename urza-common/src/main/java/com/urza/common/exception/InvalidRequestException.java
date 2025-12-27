package com.urza.common.exception;

/**
 * Exception thrown when a request contains invalid data.
 * Typically maps to HTTP 400 Bad Request responses.
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }

    public InvalidRequestException(String message, Throwable cause) {
        super(message, cause);
    }
}
