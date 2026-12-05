package edu.cit.lobitana.ajapartelle.common.error;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final Map<String, String> fieldErrors;
    private final Map<String, Object> details;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, null, null);
    }

    private ApiException(HttpStatus status, String code, String message, Map<String, String> fieldErrors,
                         Map<String, Object> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.fieldErrors = fieldErrors;
        this.details = details;
    }

    /** A 400 in the same shape as a bean validation failure. */
    public static ApiException invalidField(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "Please correct the highlighted fields.", Map.of(field, message), null);
    }

    /** A 400 VALIDATION_ERROR with several field errors at once, e.g. page and size of a paged list. */
    public static ApiException invalidFields(Map<String, String> fieldErrors) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "Please correct the highlighted fields.", Map.copyOf(fieldErrors), null);
    }

    /** A 400 with its own code and one field error, e.g. INVALID_DATES on checkOut (FR-003). */
    public static ApiException invalidField(String code, String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message, Map.of(field, message), null);
    }

    /** An error with machine-readable details, e.g. 409 UNPAID_BALANCE with {"balance": ...} (FR-024). */
    public static ApiException withDetails(HttpStatus status, String code, String message, Map<String, Object> details) {
        return new ApiException(status, code, message, null, details);
    }

    public Map<String, String> getFieldErrors() { return fieldErrors; }
    public Map<String, Object> getDetails() { return details; }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
}
