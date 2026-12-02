package edu.cit.lobitana.ajapartelle.room.dto;

import java.time.LocalDate;

/** A room on the staff room list (FR-025, later FR-026): housekeeping status and the guest checked in, if any. */
public record StaffRoomResponse(Long id, String roomNumber, String roomTypeName, String status, boolean active,
                                CurrentGuest currentGuest) {

    public record CurrentGuest(Long bookingId, String reference, String guestName, LocalDate checkOut) {}
}
