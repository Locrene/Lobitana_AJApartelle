package edu.cit.lobitana.ajapartelle.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** New room and dates for a CONFIRMED booking (FR-018); send the current values for what does not change. */
public record ChangeBookingRequest(
        @NotNull(message = "Choose a room")
        Long roomId,

        @NotNull(message = "Choose a check-in date")
        LocalDate checkIn,

        @NotNull(message = "Choose a check-out date")
        LocalDate checkOut
) {}
