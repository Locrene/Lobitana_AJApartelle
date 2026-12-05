package edu.cit.lobitana.ajapartelle.common.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApi(ApiException ex) {
        return ResponseEntity.status(ex.getStatus())
                .body(new ApiError(ex.getCode(), ex.getMessage(), ex.getFieldErrors(), ex.getDetails()));
    }

    /** 429 with Retry-After in seconds (hardening, ISS-01). */
    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ApiError> handleTooManyRequests(TooManyRequestsException ex) {
        return ResponseEntity.status(ex.getStatus())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(new ApiError(ex.getCode(), ex.getMessage(), ex.getFieldErrors(), ex.getDetails()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(e -> fields.putIfAbsent(e.getField(), e.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION_ERROR", "Please correct the highlighted fields.", fields));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(new ApiError("BAD_REQUEST", "Request body is missing or malformed."));
    }

    /**
     * Safety net for races the services cannot see: a database constraint refused the change.
     * Mapped by constraint name, e.g. the email index → EMAIL_TAKEN, the booking overlap rule →
     * ROOM_NOT_AVAILABLE (FR-009); unknown constraints get a generic 409 (or 400 for CHECK/NOT NULL).
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleIntegrity(DataIntegrityViolationException ex) {
        ConstraintErrors.Mapped mapped = ConstraintErrors.map(ex);
        if (!"ROOM_NOT_AVAILABLE".equals(mapped.error().code()) && !"EMAIL_TAKEN".equals(mapped.error().code())) {
            log.warn("Constraint violation: {}", ex.getMostSpecificCause().getMessage());
        }
        return ResponseEntity.status(mapped.status()).body(mapped.error());
    }

    /**
     * Two changes collided in the database (deadlock or lock failure, e.g. PostgreSQL 40P01). Nothing was saved
     * by the losing request; asking the user to try again is safe and gives the right answer on the retry.
     */
    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<ApiError> handleConcurrency(ConcurrencyFailureException ex) {
        log.warn("Concurrent change refused: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("CONCURRENT_CHANGE", "Someone else changed this at the same moment. Please try again."));
    }

    /** A required query parameter, such as the check-in date of an availability search, is missing. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParam(MissingServletRequestParameterException ex) {
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION_ERROR", "Please correct the highlighted fields.",
                Map.of(ex.getParameterName(), "This value is required.")));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiError("FORBIDDEN", "You do not have permission to perform this action."));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        // The field error names the parameter, e.g. page=abc or size=x on a paged list (hardening, audit 2.3).
        return ResponseEntity.badRequest().body(new ApiError("BAD_REQUEST", "The request contains an invalid value.",
                Map.of(ex.getName(), "This value is not valid.")));
    }

    /**
     * Everything else (Appendix E). Without this, the error is forwarded to /error, which the stateless
     * security chain answers with 401, so a signed-in user would look signed out.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleOther(Exception ex) {
        if (ex instanceof ErrorResponse known) {
            HttpStatus status = HttpStatus.valueOf(known.getStatusCode().value());
            String message = status == HttpStatus.NOT_FOUND ? "Not found." : "This request is not supported.";
            return ResponseEntity.status(status).headers(known.getHeaders()).body(new ApiError(status.name(), message));
        }
        log.error("Unexpected error", ex);
        return ResponseEntity.internalServerError()
                .body(new ApiError("INTERNAL_ERROR", "Something went wrong. Please try again."));
    }
}
