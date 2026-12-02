package edu.cit.lobitana.ajapartelle.booking.dto;

import jakarta.validation.constraints.Size;

/**
 * A reason for a decline or cancellation: optional for a guest cancelling (FR-012) and for a decline (FR-016),
 * required when staff cancel (FR-019; checked in the service).
 */
public record ReasonRequest(
        @Size(max = 250, message = "Reason must be at most 250 characters")
        String reason
) {
    public ReasonRequest {
        if (reason != null) {
            reason = reason.trim();
            if (reason.isEmpty()) reason = null;
        }
    }
}
