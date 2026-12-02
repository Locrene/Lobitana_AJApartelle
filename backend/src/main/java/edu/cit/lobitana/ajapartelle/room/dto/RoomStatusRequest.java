package edu.cit.lobitana.ajapartelle.room.dto;

import edu.cit.lobitana.ajapartelle.room.entity.RoomStatus;
import jakarta.validation.constraints.NotNull;

/** Staff set a room to AVAILABLE, OCCUPIED or CLEANING (FR-025). */
public record RoomStatusRequest(@NotNull(message = "Choose a status") RoomStatus status) {}
