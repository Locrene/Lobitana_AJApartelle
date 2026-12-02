package edu.cit.lobitana.ajapartelle.room.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Rooms free for the whole stay, each with its total price (FR-002, FR-005). */
public record AvailabilityResponse(LocalDate checkIn, LocalDate checkOut, int nights, List<AvailableRoom> rooms) {

    public record AvailableRoom(Long id, String roomNumber, RoomTypeResponse roomType, BigDecimal totalAmount) {}
}
