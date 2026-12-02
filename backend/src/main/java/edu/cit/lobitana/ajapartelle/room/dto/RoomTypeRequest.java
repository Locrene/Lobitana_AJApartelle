package edu.cit.lobitana.ajapartelle.room.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** Owner adds or edits a room type and its nightly rate (FR-060). */
public record RoomTypeRequest(
        @NotBlank(message = "Name is required")
        @Size(min = 2, max = 50, message = "Name must be 2 to 50 characters")
        String name,

        @Size(max = 500, message = "Description must be at most 500 characters")
        String description,

        @NotNull(message = "Capacity is required")
        @Min(value = 1, message = "Capacity must be at least 1 guest")
        @Max(value = 20, message = "Capacity must be at most 20 guests")
        Integer capacity,

        @NotNull(message = "Nightly rate is required")
        @DecimalMin(value = "1.00", message = "Nightly rate must be at least PHP 1.00")
        @DecimalMax(value = "100000.00", message = "Nightly rate must be at most PHP 100,000.00")
        @Digits(integer = 6, fraction = 2, message = "Nightly rate can have at most 2 decimal places")
        BigDecimal nightlyRate
) {
    public RoomTypeRequest {
        if (name != null) name = name.trim();
        if (description != null) {
            description = description.trim();
            if (description.isEmpty()) description = null;
        }
    }
}
