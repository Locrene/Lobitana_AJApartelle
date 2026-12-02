package edu.cit.lobitana.ajapartelle.payment.dto;

import edu.cit.lobitana.ajapartelle.payment.entity.PaymentMethod;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/**
 * A payment for a booking (FR-027): amount above zero and at most PHP 100,000 per payment (business cap, to be
 * added to SRS v1.4), CASH or GCASH, and the GCash reference number when the method is GCASH (Q8).
 * clientRequestId lets a form that is sent twice be saved only once.
 */
public record RecordPaymentRequest(
        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be more than zero")
        @DecimalMax(value = "100000.00", message = "A single payment can be at most PHP 100,000.00. Record larger amounts as separate payments.")
        @Digits(integer = 8, fraction = 2, message = "Amount can have at most 2 decimal places")
        BigDecimal amount,

        @NotNull(message = "Choose cash or GCash")
        PaymentMethod method,

        String gcashReference,

        @Size(max = 36, message = "Request id is too long")
        String clientRequestId
) {
    public RecordPaymentRequest {
        // Spaces are often typed inside a GCash reference number; they are not part of it.
        if (gcashReference != null) {
            gcashReference = gcashReference.replaceAll("\\s+", "");
            if (gcashReference.isEmpty()) gcashReference = null;
        }
        if (clientRequestId != null && clientRequestId.isBlank()) clientRequestId = null;
    }
}
