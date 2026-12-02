package edu.cit.lobitana.ajapartelle.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The owner's reason for voiding a payment (FR-029); required (parked question 7: blank → 400). */
public record VoidPaymentRequest(
        @NotBlank(message = "Give a reason for voiding this payment")
        @Size(max = 250, message = "Reason must be at most 250 characters")
        String reason
) {
    public VoidPaymentRequest {
        if (reason != null) reason = reason.trim();
    }
}
