package edu.cit.lobitana.ajapartelle.calendar.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * One Google Calendar update waiting to be sent (FR-047 to FR-051, NFR-12; table OUTBOX_MESSAGES, migration V6).
 * Written in the booking's own transaction; the worker sends it after commit.
 */
@Entity
@Table(name = "outbox_messages")
public class OutboxMessage {

    public enum Type { CALENDAR_CREATE, CALENDAR_UPDATE, CALENDAR_DELETE }

    public enum Status { PENDING, SENT, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false, updatable = false)
    private Long bookingId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Type type;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false, updatable = false)
    private Map<String, Object> payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private OffsetDateTime nextAttemptAt;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "first_attempted_at")
    private OffsetDateTime firstAttemptedAt;

    @Column(name = "sent_at")
    private OffsetDateTime sentAt;

    protected OutboxMessage() {}

    public OutboxMessage(Long bookingId, Type type, Map<String, Object> payload, OffsetDateTime now) {
        this.bookingId = bookingId;
        this.type = type;
        this.payload = payload;
        this.status = Status.PENDING;
        this.attempts = 0;
        this.nextAttemptAt = now;
        this.createdAt = now;
    }

    /** The update reached Google. */
    public void markSent(OffsetDateTime now) {
        attempts++;
        if (firstAttemptedAt == null) firstAttemptedAt = now;
        status = Status.SENT;
        sentAt = now;
        lastError = null;
    }

    /**
     * The update did not reach Google: try again after {@code retryInterval}, or give up (FAILED) once
     * {@code giveUpAfter} has passed since the first attempt (FR-051: every 5 minutes for up to 24 hours).
     *
     * @return true when the message is now FAILED
     */
    public boolean markAttemptFailed(String error, OffsetDateTime now, Duration retryInterval, Duration giveUpAfter) {
        attempts++;
        if (firstAttemptedAt == null) firstAttemptedAt = now;
        lastError = error;
        if (!now.isBefore(firstAttemptedAt.plus(giveUpAfter))) {
            status = Status.FAILED;
            return true;
        }
        nextAttemptAt = now.plus(retryInterval);
        return false;
    }

    public Long getId() { return id; }
    public Long getBookingId() { return bookingId; }
    public Type getType() { return type; }
    public Map<String, Object> getPayload() { return payload; }
    public Status getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public OffsetDateTime getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getFirstAttemptedAt() { return firstAttemptedAt; }
    public OffsetDateTime getSentAt() { return sentAt; }
}
