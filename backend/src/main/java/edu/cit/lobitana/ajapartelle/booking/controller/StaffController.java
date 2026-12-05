package edu.cit.lobitana.ajapartelle.booking.controller;

import edu.cit.lobitana.ajapartelle.booking.dto.StaffBookingResponse;
import edu.cit.lobitana.ajapartelle.booking.dto.TodayResponse;
import edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus;
import edu.cit.lobitana.ajapartelle.booking.service.StaffBookingService;
import edu.cit.lobitana.ajapartelle.common.paging.PageResponse;
import edu.cit.lobitana.ajapartelle.common.paging.Paging;
import edu.cit.lobitana.ajapartelle.room.dto.RoomBoardResponse;
import edu.cit.lobitana.ajapartelle.room.dto.StaffRoomResponse;
import edu.cit.lobitana.ajapartelle.room.service.RoomService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Staff workspace (STAFF and OWNER; /staff/** URL rule and @PreAuthorize, FR-044). */
@RestController
@RequestMapping("/api/v1/staff")
@PreAuthorize("hasAnyRole('STAFF','OWNER')")
@Tag(name = "Staff", description = "Today screen, booking list and room status for the front desk")
public class StaffController {
    private final StaffBookingService staffService;
    private final RoomService roomService;

    public StaffController(StaffBookingService staffService, RoomService roomService) {
        this.staffService = staffService;
        this.roomService = roomService;
    }

    @GetMapping("/today")
    @Operation(summary = "Pending requests, arrivals, in-house guests and departures, with counts (FR-014, FR-021)")
    public TodayResponse today() {
        return staffService.today();
    }

    @GetMapping("/bookings")
    @Operation(summary = "Bookings by status (default PENDING and CONFIRMED) and check-in date range, upcoming first;"
            + " one page at a time (page from 0, size 1 to 100, default 20)")
    public PageResponse<StaffBookingResponse> bookings(
            @RequestParam(required = false) List<BookingStatus> status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
        return staffService.list(status, from, to, page, size);
    }

    @GetMapping("/rooms/board")
    @Operation(summary = "Room status board: every active room with status, guest now, next arrival, and counts (FR-026)")
    public RoomBoardResponse board() {
        return roomService.board();
    }

    @GetMapping("/rooms")
    @Operation(summary = "Active rooms with housekeeping status and the guest checked in (FR-025)")
    public List<StaffRoomResponse> rooms() {
        return roomService.staffRooms();
    }
}
