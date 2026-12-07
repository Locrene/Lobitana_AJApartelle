package edu.cit.lobitana.ajapartelle.booking.entity;

import edu.cit.lobitana.ajapartelle.room.entity.Room;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A booking of one room for a date range (FR-006 to FR-019). Overlaps are refused by the database
 * exclusion constraint ex_bookings_room_dates (FR-009). Users are referenced by id only.
 */
@Entity
@Table(name = "bookings")
public class Booking {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 12, updatable = false)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @Column(name = "guest_user_id", updatable = false)
    private Long guestUserId;

    @Column(name = "guest_name", nullable = false, length = 100)
    private String guestName;

    @Column(name = "guest_mobile", nullable = false, length = 11)
    private String guestMobile;

    @Column(name = "check_in_date", nullable = false)
    private LocalDate checkInDate;

    @Column(name = "check_out_date", nullable = false)
    private LocalDate checkOutDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private BookingSource source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private BookingStatus status;

    @Column(name = "nightly_rate", nullable = false, precision = 10, scale = 2)
    private BigDecimal nightlyRate;

    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false)
    private boolean paid;

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "calendar_event_id")
    private String calendarEventId;

    @Column(name = "created_by", nullable = false, updatable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "confirmed_by")
    private Long confirmedBy;

    @Column(name = "confirmed_at")
    private OffsetDateTime confirmedAt;

    @Column(name = "status_reason", length = 250)
    private String statusReason;

    @Column(name = "cancelled_by")
    private Long cancelledBy;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "checked_in_at")
    private OffsetDateTime checkedInAt;

    @Column(name = "checked_out_at")
    private OffsetDateTime checkedOutAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected Booking() {}

    /** A new online request (FR-008); the service supplies the reference, rate, total and expiry. */
    public static Booking pendingRequest(String reference, Room room, Long guestUserId, String guestName,
                                         String guestMobile, LocalDate checkIn, LocalDate checkOut,
                                         BigDecimal nightlyRate, BigDecimal totalAmount,
                                         OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        Booking b = new Booking();
        b.reference = reference;
        b.room = room;
        b.guestUserId = guestUserId;
        b.guestName = guestName;
        b.guestMobile = guestMobile;
        b.checkInDate = checkIn;
        b.checkOutDate = checkOut;
        b.source = BookingSource.ONLINE;
        b.status = BookingStatus.PENDING;
        b.nightlyRate = nightlyRate;
        b.totalAmount = totalAmount;
        b.createdBy = guestUserId;
        b.createdAt = createdAt;
        b.updatedAt = createdAt;
        b.expiresAt = expiresAt;
        return b;
    }

    /** A walk-in or phone booking recorded by staff, saved directly as CONFIRMED (FR-017). */
    public static Booking staffEntry(String reference, Room room, BookingSource source, String guestName,
                                     String guestMobile, LocalDate checkIn, LocalDate checkOut,
                                     BigDecimal nightlyRate, BigDecimal totalAmount, Long staffUserId,
                                     OffsetDateTime createdAt) {
        Booking b = new Booking();
        b.reference = reference;
        b.room = room;
        b.guestName = guestName;
        b.guestMobile = guestMobile;
        b.checkInDate = checkIn;
        b.checkOutDate = checkOut;
        b.source = source;
        b.status = BookingStatus.CONFIRMED;
        b.nightlyRate = nightlyRate;
        b.totalAmount = totalAmount;
        b.createdBy = staffUserId;
        b.createdAt = createdAt;
        b.updatedAt = createdAt;
        b.confirmedBy = staffUserId;
        b.confirmedAt = createdAt;
        return b;
    }

    // Status changes (Appendix C). The services check who may make them and when.

    /** PENDING → CONFIRMED, recording the staff member and time (FR-015). */
    public void confirm(Long byUserId, OffsetDateTime at) {
        status = BookingStatus.CONFIRMED;
        confirmedBy = byUserId;
        confirmedAt = at;
        updatedAt = at;
    }

    /** PENDING → DECLINED with an optional reason (FR-016). */
    public void decline(String reason, OffsetDateTime at) {
        status = BookingStatus.DECLINED;
        statusReason = reason;
        updatedAt = at;
    }

    /** PENDING → EXPIRED by the scheduler (FR-010). */
    public void expire(OffsetDateTime at) {
        status = BookingStatus.EXPIRED;
        updatedAt = at;
    }

    /** PENDING or CONFIRMED → CANCELLED (FR-012, FR-019). */
    public void cancel(Long byUserId, String reason, OffsetDateTime at) {
        status = BookingStatus.CANCELLED;
        cancelledBy = byUserId;
        cancelledAt = at;
        statusReason = reason;
        updatedAt = at;
    }

    /** CONFIRMED → CHECKED_IN (FR-022). */
    public void checkIn(OffsetDateTime at) {
        status = BookingStatus.CHECKED_IN;
        checkedInAt = at;
        updatedAt = at;
    }

    /** New dates and/or room of a CONFIRMED booking with the recalculated rate and total (FR-018). */
    public void changeStay(Room newRoom, LocalDate newCheckIn, LocalDate newCheckOut, BigDecimal newRate,
                           BigDecimal newTotal, OffsetDateTime at) {
        room = newRoom;
        checkInDate = newCheckIn;
        checkOutDate = newCheckOut;
        nightlyRate = newRate;
        totalAmount = newTotal;
        updatedAt = at;
    }

    /** Paid when the balance is zero or less (FR-028); updated whenever a payment is recorded. */
    public void markPaid(boolean paid, OffsetDateTime at) {
        this.paid = paid;
        updatedAt = at;
    }

    /** CHECKED_IN → CHECKED_OUT (FR-023). */
    public void checkOut(OffsetDateTime at) {
        status = BookingStatus.CHECKED_OUT;
        checkedOutAt = at;
        updatedAt = at;
    }

    public int getNights() { return (int) ChronoUnit.DAYS.between(checkInDate, checkOutDate); }

    /** The values written to the audit log (NFR-08). Only plain JSON types. */
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("reference", reference);
        m.put("status", status.name());
        m.put("source", source.name());
        m.put("roomId", room.getId());
        m.put("roomNumber", room.getRoomNumber());
        m.put("checkInDate", checkInDate.toString());
        m.put("checkOutDate", checkOutDate.toString());
        m.put("guestName", guestName);
        m.put("guestMobile", guestMobile);
        m.put("nightlyRate", nightlyRate.toPlainString());
        m.put("totalAmount", totalAmount.toPlainString());
        m.put("paid", paid);
        m.put("expiresAt", expiresAt == null ? null : expiresAt.toString());
        m.put("statusReason", statusReason);
        return m;
    }

    /**
     * The Google Calendar event of this booking (FR-047). Chosen by this system when the booking is confirmed and
     * stored in the same transaction, so a retried create can never make a second event; updates and deletes use it.
     */
    public void assignCalendarEventId(String eventId) {
        if (calendarEventId == null) calendarEventId = eventId;
    }

    public String getCalendarEventId() { return calendarEventId; }
    public Long getId() { return id; }
    public String getReference() { return reference; }
    public Room getRoom() { return room; }
    public Long getGuestUserId() { return guestUserId; }
    public String getGuestName() { return guestName; }
    public String getGuestMobile() { return guestMobile; }
    public LocalDate getCheckInDate() { return checkInDate; }
    public LocalDate getCheckOutDate() { return checkOutDate; }
    public BookingSource getSource() { return source; }
    public BookingStatus getStatus() { return status; }
    public BigDecimal getNightlyRate() { return nightlyRate; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public boolean isPaid() { return paid; }
    public OffsetDateTime getExpiresAt() { return expiresAt; }
    public Long getCreatedBy() { return createdBy; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public String getStatusReason() { return statusReason; }
    public Long getCancelledBy() { return cancelledBy; }
    public OffsetDateTime getCancelledAt() { return cancelledAt; }
    public Long getConfirmedBy() { return confirmedBy; }
    public OffsetDateTime getConfirmedAt() { return confirmedAt; }
    public OffsetDateTime getCheckedInAt() { return checkedInAt; }
    public OffsetDateTime getCheckedOutAt() { return checkedOutAt; }
}
