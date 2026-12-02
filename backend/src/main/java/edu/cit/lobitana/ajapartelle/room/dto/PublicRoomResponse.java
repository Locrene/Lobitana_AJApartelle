package edu.cit.lobitana.ajapartelle.room.dto;

import edu.cit.lobitana.ajapartelle.room.entity.Room;

/** What any visitor sees of a room (FR-001): number and type details, no housekeeping status. */
public record PublicRoomResponse(Long id, String roomNumber, RoomTypeResponse roomType) {
    public static PublicRoomResponse from(Room r) {
        return new PublicRoomResponse(r.getId(), r.getRoomNumber(), RoomTypeResponse.from(r.getRoomType()));
    }
}
