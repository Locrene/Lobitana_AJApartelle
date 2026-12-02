package edu.cit.lobitana.ajapartelle.room.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.Locale;

/** Owner adds or edits a room (FR-059). Room numbers are stored in capitals, so "2a" and "2A" are the same room. */
public record RoomRequest(
        @NotBlank(message = "Room number is required")
        @Pattern(regexp = "^[A-Z0-9-]{1,10}$",
                message = "Room number must be 1 to 10 letters, digits or dashes")
        String roomNumber,

        @NotNull(message = "Choose a room type")
        Long roomTypeId,

        /** Omitted when adding a room: new rooms are active. */
        Boolean active
) {
    public RoomRequest {
        if (roomNumber != null) roomNumber = roomNumber.trim().toUpperCase(Locale.ROOT);
    }
}
