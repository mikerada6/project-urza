package com.urza.common.exception;

/**
 * Exception thrown when Scryfall rate limits are exceeded (429 response).
 * This indicates the current operation should be aborted to prevent further violations.
 *
 * Can be thrown by any service that communicates with Scryfall.
 */
public class RateLimitException extends RuntimeException {

    public RateLimitException(String message) {
        super(message);
    }

    public RateLimitException(String message, Throwable cause) {
        super(message, cause);
    }
}
