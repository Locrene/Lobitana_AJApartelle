package edu.cit.lobitana.ajapartelle.booking.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import edu.cit.lobitana.ajapartelle.booking.entity.Booking;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * A booking as staff and the owner see it, with the actions allowed right now, so each task needs no more than
 * three actions (SO2): the page shows only buttons that will work.
 */
public record StaffBookingResponse(
        Long id,
        String reference,
        String status,
        String source,
        Long roomId,
        String roomNumber,
        String roomTypeName,
        String roomStatus,
        LocalDate checkIn,
        LocalDate checkOut,
        int nights,
        BigDecimal nightlyRate,
        BigDecimal totalAmount,
        BigDecimal amountPaid,
        BigDecimal balance,
        boolean paid,
        String guestName,
        String guestMobile,
        boolean onlineGuest,
        OffsetDateTime createdAt,
        OffsetDateTime expiresAt,
        OffsetDateTime confirmedAt,
        OffsetDateTime checkedInAt,
        OffsetDateTime checkedOutAt,
        String statusReason,
        boolean lateArrival,
        boolean overdueDeparture,
        Actions actions,
        /**
         * Google Calendar sync of this booking (FR-047 to FR-051), only on the single-booking view: SYNCED, WAITING,
         * RETRYING, FAILED or OFF (sync is turned off on this server); left out when the booking has no calendar event.
         */
        @JsonInclude(JsonInclude.Include.NON_NULL) String calendarSync
) {
    /** The same booking with its calendar sync state (booking page). */
    public StaffBookingResponse withCalendarSync(String state) {
        return new StaffBookingResponse(id, reference, status, source, roomId, roomNumber, roomTypeName, roomStatus,
                checkIn, checkOut, nights, nightlyRate, totalAmount, amountPaid, balance, paid, guestName, guestMobile,
                onlineGuest, createdAt, expiresAt, confirmedAt, checkedInAt, checkedOutAt, statusReason, lateArrival,
                overdueDeparture, actions, state);
    }

    /** Which changes the server would accept now (Appendix C, Q3, Q6, Q13). */
    public record Actions(boolean confirm, boolean decline, boolean cancel, boolean checkIn, boolean checkOut,
                          boolean recordPayment, boolean change) {}

    public static StaffBookingResponse from(Booking b, BigDecimal amountPaid, LocalDate today, OffsetDateTime now) {
        String s = b.getStatus().name();
        boolean pending = "PENDING".equals(s);
        boolean confirmed = "CONFIRMED".equals(s);
        boolean checkedIn = "CHECKED_IN".equals(s);
        boolean open = pending && b.getExpiresAt() != null && b.getExpiresAt().isAfter(now);
        boolean inStayWindow = !today.isBefore(b.getCheckInDate()) && today.isBefore(b.getCheckOutDate());
        return new StaffBookingResponse(b.getId(), b.getReference(), s, b.getSource().name(),
                b.getRoom().getId(), b.getRoom().getRoomNumber(), b.getRoom().getRoomType().getName(),
                b.getRoom().getStatus().name(), b.getCheckInDate(), b.getCheckOutDate(), b.getNights(),
                b.getNightlyRate(), b.getTotalAmount(), amountPaid, b.getTotalAmount().subtract(amountPaid), b.isPaid(),
                b.getGuestName(), b.getGuestMobile(), b.getGuestUserId() != null, b.getCreatedAt(), b.getExpiresAt(),
                b.getConfirmedAt(), b.getCheckedInAt(), b.getCheckedOutAt(), b.getStatusReason(),
                confirmed && b.getCheckInDate().isBefore(today),
                checkedIn && b.getCheckOutDate().isBefore(today),
                new Actions(open, pending, pending || confirmed, confirmed && inStayWindow, checkedIn,
                        confirmed || checkedIn || "CHECKED_OUT".equals(s), confirmed), null);
    }
}
