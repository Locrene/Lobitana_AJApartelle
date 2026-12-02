package edu.cit.lobitana.ajapartelle.payment.dto;

import edu.cit.lobitana.ajapartelle.payment.entity.Payment;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** A payment as staff and the owner see it (FR-027); voided ones stay listed (FR-029). */
public record PaymentResponse(Long id, Long bookingId, BigDecimal amount, String method, String gcashReference,
                              Long receivedBy, String receivedByName, OffsetDateTime receivedAt,
                              boolean voided, OffsetDateTime voidedAt, Long voidedBy, String voidReason) {
    public static PaymentResponse from(Payment p, String receivedByName) {
        return new PaymentResponse(p.getId(), p.getBookingId(), p.getAmount(), p.getMethod().name(),
                p.getGcashReference(), p.getReceivedBy(), receivedByName, p.getReceivedAt(), p.isVoided(),
                p.getVoidedAt(), p.getVoidedBy(), p.getVoidReason());
    }
}
