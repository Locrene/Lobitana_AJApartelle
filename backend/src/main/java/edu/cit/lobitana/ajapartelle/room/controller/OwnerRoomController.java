package edu.cit.lobitana.ajapartelle.room.controller;

import edu.cit.lobitana.ajapartelle.room.dto.RoomRequest;
import edu.cit.lobitana.ajapartelle.room.dto.RoomResponse;
import edu.cit.lobitana.ajapartelle.room.dto.RoomTypeRequest;
import edu.cit.lobitana.ajapartelle.room.dto.RoomTypeResponse;
import edu.cit.lobitana.ajapartelle.room.service.RoomService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Owner management of room types, rates and rooms (FR-059, FR-060; Appendix E /owner/rooms, /owner/room-types).
 * OWNER only, by the /owner/** URL rule and @PreAuthorize (FR-044).
 */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasRole('OWNER')")
@Tag(name = "Owner rooms", description = "Owner management of rooms, room types and nightly rates")
public class OwnerRoomController {
    private final RoomService roomService;

    public OwnerRoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping("/room-types")
    @Operation(summary = "All room types with their nightly rates")
    public List<RoomTypeResponse> listRoomTypes() {
        return roomService.listRoomTypes().stream().map(RoomTypeResponse::from).toList();
    }

    @PostMapping("/room-types")
    @Operation(summary = "Add a room type (FR-060)")
    public ResponseEntity<RoomTypeResponse> createRoomType(@Valid @RequestBody RoomTypeRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(RoomTypeResponse.from(roomService.createRoomType(req)));
    }

    @PutMapping("/room-types/{id}")
    @Operation(summary = "Edit a room type or its rate; existing bookings keep their rate (FR-060)")
    public RoomTypeResponse updateRoomType(@PathVariable Long id, @Valid @RequestBody RoomTypeRequest req) {
        return RoomTypeResponse.from(roomService.updateRoomType(id, req));
    }

    @GetMapping("/rooms")
    @Operation(summary = "All rooms, active and deactivated (FR-059)")
    public List<RoomResponse> listRooms() {
        return roomService.listAllRooms().stream().map(RoomResponse::from).toList();
    }

    @PostMapping("/rooms")
    @Operation(summary = "Add a room (FR-059)")
    public ResponseEntity<RoomResponse> createRoom(@Valid @RequestBody RoomRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(RoomResponse.from(roomService.createRoom(req)));
    }

    @PutMapping("/rooms/{id}")
    @Operation(summary = "Edit a room, or deactivate/reactivate it with active=false/true (FR-059)")
    public RoomResponse updateRoom(@PathVariable Long id, @Valid @RequestBody RoomRequest req) {
        return RoomResponse.from(roomService.updateRoom(id, req));
    }
}
