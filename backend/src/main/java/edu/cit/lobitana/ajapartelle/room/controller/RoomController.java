package edu.cit.lobitana.ajapartelle.room.controller;

import edu.cit.lobitana.ajapartelle.room.dto.AvailabilityResponse;
import edu.cit.lobitana.ajapartelle.room.dto.PublicRoomResponse;
import edu.cit.lobitana.ajapartelle.room.dto.RoomStatusRequest;
import edu.cit.lobitana.ajapartelle.room.dto.StaffRoomResponse;
import edu.cit.lobitana.ajapartelle.room.service.RoomService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Public room list and availability (FR-001 to FR-003; Appendix E GET /rooms, /rooms/availability). */
@RestController
@RequestMapping("/api/v1/rooms")
@Tag(name = "Rooms", description = "Room list and availability, open to everyone")
public class RoomController {
    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping
    @Operation(summary = "Active rooms with type, capacity, nightly rate and description (FR-001)")
    public List<PublicRoomResponse> list() {
        return roomService.listActive().stream().map(PublicRoomResponse::from).toList();
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('STAFF','OWNER')")
    @Operation(summary = "Set a room to AVAILABLE, OCCUPIED or CLEANING (FR-025); staff and owner only")
    public StaffRoomResponse setStatus(@PathVariable Long id, @Valid @RequestBody RoomStatusRequest req) {
        return roomService.setStatus(id, req.status());
    }

    @GetMapping("/availability")
    @Operation(summary = "Rooms free for the whole stay, with total price (FR-002, FR-003, FR-005)")
    public AvailabilityResponse availability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        return roomService.availability(checkIn, checkOut);
    }
}
