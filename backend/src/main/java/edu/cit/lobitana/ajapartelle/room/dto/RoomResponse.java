package edu.cit.lobitana.ajapartelle.room.dto;

import edu.cit.lobitana.ajapartelle.room.entity.Room;

/** Owner view of a room, including its housekeeping status and active flag (FR-059). */
public record RoomResponse(Long id, String roomNumber, String status, boolean active, RoomTypeResponse roomType) {
    public static RoomResponse from(Room r) {
        return new RoomResponse(r.getId(), r.getRoomNumber(), r.getStatus().name(), r.isActive(),
                RoomTypeResponse.from(r.getRoomType()));
    }
}
