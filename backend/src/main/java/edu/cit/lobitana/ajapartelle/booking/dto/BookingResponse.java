package edu.cit.lobitana.ajapartelle.booking.dto;

import edu.cit.lobitana.ajapartelle.booking.entity.Booking;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** A booking as its guest sees it (FR-011): reference, room, dates, status, total and amount paid. */
public record BookingResponse(
        Long id,
        String reference,
        String status,
        String source,
        Long roomId,
        String roomNumber,
        String roomTypeName,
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
        OffsetDateTime expiresAt,
        OffsetDateTime createdAt,
        String statusReason,
        boolean canCancel
) {
    public static BookingResponse from(Booking b, BigDecimal amountPaid, boolean canCancel) {
        return new BookingResponse(b.getId(), b.getReference(), b.getStatus().name(), b.getSource().name(),
                b.getRoom().getId(), b.getRoom().getRoomNumber(), b.getRoom().getRoomType().getName(),
                b.getCheckInDate(), b.getCheckOutDate(), b.getNights(), b.getNightlyRate(), b.getTotalAmount(),
                amountPaid, b.getTotalAmount().subtract(amountPaid), b.isPaid(), b.getGuestName(), b.getGuestMobile(),
                b.getExpiresAt(), b.getCreatedAt(), b.getStatusReason(), canCancel);
    }
}
