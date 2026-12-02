package edu.cit.lobitana.ajapartelle.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * SRS Appendix E error format: {"code", "message"} (+ optional field errors). Some errors also carry
 * machine-readable details, e.g. the unpaid balance of UNPAID_BALANCE (FR-024); omitted when absent.
 */
public record ApiError(String code, String message, Map<String, String> fieldErrors,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, Object> details) {
    public ApiError(String code, String message) { this(code, message, null, null); }
    public ApiError(String code, String message, Map<String, String> fieldErrors) { this(code, message, fieldErrors, null); }
}
