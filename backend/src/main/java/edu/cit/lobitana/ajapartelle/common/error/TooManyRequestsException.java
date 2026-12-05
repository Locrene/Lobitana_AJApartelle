package edu.cit.lobitana.ajapartelle.common.error;

import org.springframework.http.HttpStatus;

import java.time.Duration;

/**
 * HTTP 429 TOO_MANY_REQUESTS (hardening, ISS-01). Answered in the usual {code, message, fieldErrors} format with a
 * Retry-After header holding the seconds to wait.
 */
public class TooManyRequestsException extends ApiException {
    private final Duration retryAfter;

    public TooManyRequestsException(String message, Duration retryAfter) {
        super(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", message);
        this.retryAfter = retryAfter;
    }

    /** Whole seconds to wait, rounded up, at least 1. */
    public long getRetryAfterSeconds() {
        long seconds = (retryAfter.toMillis() + 999) / 1000;
        return Math.max(1, seconds);
    }
}
