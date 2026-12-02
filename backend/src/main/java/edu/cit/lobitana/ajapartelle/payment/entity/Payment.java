package edu.cit.lobitana.ajapartelle.payment.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A payment received at the front desk (FR-027). Never deleted (NFR-08, database trigger); a voided payment
 * (voidedAt set, FR-029) stays visible but is left out of totals (FR-028).
 */
@Entity
@Table(name = "payments")
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private Long bookingId;

    @Column(name = "client_request_id", length = 36, updatable = false)
    private String clientRequestId;

    @Column(nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 5, updatable = false)
    private PaymentMethod method;

    @Column(name = "gcash_reference", length = 30, updatable = false)
    private String gcashReference;

    @Column(name = "received_by", nullable = false, updatable = false)
    private Long receivedBy;

    @Column(name = "received_at", nullable = false, updatable = false)
    private OffsetDateTime receivedAt;

    @Column(name = "voided_at")
    private OffsetDateTime voidedAt;

    @Column(name = "voided_by")
    private Long voidedBy;

    @Column(name = "void_reason", columnDefinition = "text")
    private String voidReason;

    protected Payment() {}

    public Payment(Long bookingId, String clientRequestId, BigDecimal amount, PaymentMethod method,
                   String gcashReference, Long receivedBy, OffsetDateTime receivedAt) {
        this.bookingId = bookingId;
        this.clientRequestId = clientRequestId;
        this.amount = amount.setScale(2, RoundingMode.UNNECESSARY); // validated: at most 2 decimals
        this.method = method;
        this.gcashReference = gcashReference;
        this.receivedBy = receivedBy;
        this.receivedAt = receivedAt;
    }

    /** FR-029: the owner voids the payment with a reason; it stays stored and visible but leaves every total. */
    public void markVoided(Long ownerId, String reason, OffsetDateTime at) {
        voidedAt = at;
        voidedBy = ownerId;
        voidReason = reason;
    }

    public Long getVoidedBy() { return voidedBy; }

    /** The values written to the audit log (NFR-08). */
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("bookingId", bookingId);
        m.put("amount", amount.toPlainString());
        m.put("method", method.name());
        m.put("gcashReference", gcashReference);
        m.put("receivedBy", receivedBy);
        m.put("receivedAt", receivedAt.toString());
        m.put("voidedAt", voidedAt == null ? null : voidedAt.toString());
        m.put("voidedBy", voidedBy);
        m.put("voidReason", voidReason);
        return m;
    }

    public Long getId() { return id; }
    public Long getBookingId() { return bookingId; }
    public String getClientRequestId() { return clientRequestId; }
    public BigDecimal getAmount() { return amount; }
    public PaymentMethod getMethod() { return method; }
    public String getGcashReference() { return gcashReference; }
    public Long getReceivedBy() { return receivedBy; }
    public OffsetDateTime getReceivedAt() { return receivedAt; }
    public OffsetDateTime getVoidedAt() { return voidedAt; }
    public String getVoidReason() { return voidReason; }
    public boolean isVoided() { return voidedAt != null; }
}
