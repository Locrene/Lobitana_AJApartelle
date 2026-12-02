package edu.cit.lobitana.ajapartelle.room.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Room status board (FR-026): every active room with its status, the guest staying now and the next confirmed
 * arrival, plus how many rooms are in each status. The colour per status is added by the design.
 */
public record RoomBoardResponse(LocalDate date, Map<String, Long> counts, List<BoardRoom> rooms) {

    public record BoardRoom(Long id, String roomNumber, String roomTypeName, int capacity, String status,
                            StaffRoomResponse.CurrentGuest currentGuest, NextArrival nextArrival) {}

    public record NextArrival(Long bookingId, String reference, String guestName, LocalDate checkIn, boolean late) {}
}
