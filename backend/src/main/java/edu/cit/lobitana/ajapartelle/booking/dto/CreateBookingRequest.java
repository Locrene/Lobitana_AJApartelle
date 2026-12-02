package edu.cit.lobitana.ajapartelle.booking.dto;

import edu.cit.lobitana.ajapartelle.user.dto.AccountRules;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

/** A guest's online booking request (FR-006, FR-007). */
public record CreateBookingRequest(
        @NotNull(message = "Choose a room")
        Long roomId,

        @NotNull(message = "Choose a check-in date")
        LocalDate checkIn,

        @NotNull(message = "Choose a check-out date")
        LocalDate checkOut,

        @NotBlank(message = "Full name is required")
        @Size(min = AccountRules.NAME_MIN, max = AccountRules.NAME_MAX, message = AccountRules.NAME_SIZE)
        String guestName,

        @NotBlank(message = "Mobile number is required")
        @Pattern(regexp = AccountRules.MOBILE_REGEX, message = AccountRules.MOBILE_FORMAT)
        String guestMobile
) {
    public CreateBookingRequest {
        // Trim before validation so that " J " is not accepted as a name (FR-007).
        if (guestName != null) guestName = guestName.trim();
        if (guestMobile != null) guestMobile = guestMobile.trim();
    }
}
