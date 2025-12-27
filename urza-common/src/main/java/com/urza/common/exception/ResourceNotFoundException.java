package com.urza.common.exception;

/**
 * Exception thrown when a requested resource is not found.
 * Typically maps to HTTP 404 Not Found responses.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public ResourceNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
