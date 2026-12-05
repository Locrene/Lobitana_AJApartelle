package edu.cit.lobitana.ajapartelle.booking.controller;

import edu.cit.lobitana.ajapartelle.auth.security.AuthUser;
import edu.cit.lobitana.ajapartelle.booking.dto.BookingResponse;
import edu.cit.lobitana.ajapartelle.booking.dto.ChangeBookingRequest;
import edu.cit.lobitana.ajapartelle.booking.dto.CheckOutRequest;
import edu.cit.lobitana.ajapartelle.booking.dto.CreateBookingRequest;
import edu.cit.lobitana.ajapartelle.booking.dto.ReasonRequest;
import edu.cit.lobitana.ajapartelle.booking.dto.StaffBookingResponse;
import edu.cit.lobitana.ajapartelle.booking.dto.WalkInRequest;
import edu.cit.lobitana.ajapartelle.booking.service.BookingService;
import edu.cit.lobitana.ajapartelle.booking.service.StaffBookingService;
import edu.cit.lobitana.ajapartelle.common.paging.PageResponse;
import edu.cit.lobitana.ajapartelle.common.paging.Paging;
import edu.cit.lobitana.ajapartelle.user.entity.Role;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Bookings (Appendix E /bookings/**; Appendix F). Guests submit, list and cancel their own bookings; staff and
 * the owner confirm, decline, record walk-ins, cancel any booking, check in and check out. Roles are checked by
 * URL rules in SecurityConfig and again by @PreAuthorize (FR-044).
 */
@RestController
@RequestMapping("/api/v1/bookings")
@Tag(name = "Bookings", description = "Booking requests, walk-ins, confirmation, cancellation, check-in and check-out")
public class BookingController {
    private final BookingService bookingService;
    private final StaffBookingService staffService;

    public BookingController(BookingService bookingService, StaffBookingService staffService) {
        this.bookingService = bookingService;
        this.staffService = staffService;
    }

    // ---------- guest ----------

    @PostMapping
    @PreAuthorize("hasRole('GUEST')")
    @Operation(summary = "Submit a booking request; saved as PENDING (FR-006 to FR-009). 409 ROOM_NOT_AVAILABLE on overlap")
    public ResponseEntity<BookingResponse> create(@AuthenticationPrincipal AuthUser me,
                                                  @Valid @RequestBody CreateBookingRequest req) {
        var booking = bookingService.requestBooking(me.id(), req);
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.toGuestView(booking));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('GUEST')")
    @Operation(summary = "The signed-in guest's own bookings (FR-011), one page at a time (page from 0, size 1 to 100,"
            + " default 20). tab=upcoming (soonest first), past or cancelled (latest first); without tab, all, newest first")
    public PageResponse<BookingResponse> mine(@AuthenticationPrincipal AuthUser me,
                                              @RequestParam(required = false) String tab,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
        return bookingService.listOwn(me.id(), tab, page, size);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('GUEST','STAFF','OWNER')")
    @Operation(summary = "Cancel a PENDING or CONFIRMED booking. Guest: own booking, before the check-in date, "
            + "reason optional (FR-012). Staff/owner: any booking, reason required (FR-019)")
    public ResponseEntity<?> cancel(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                    @Valid @RequestBody(required = false) ReasonRequest req) {
        String reason = req == null ? null : req.reason();
        if (me.role() == Role.GUEST) {
            return ResponseEntity.ok(bookingService.toGuestView(bookingService.cancelOwn(me.id(), id, reason)));
        }
        return ResponseEntity.ok(staffService.view(staffService.cancel(id, me.id(), reason)));
    }

    // ---------- staff and owner ----------

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('STAFF','OWNER')")
    @Operation(summary = "One booking with balance and the actions allowed now")
    public StaffBookingResponse get(@PathVariable Long id) {
        return staffService.get(id);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('STAFF','OWNER')")
    @Operation(summary = "Change the dates or room of a CONFIRMED booking; total recalculated (FR-018, Q17). "
            + "409 ROOM_NOT_AVAILABLE, INVALID_STATUS or CONCURRENT_CHANGE")
    public StaffBookingResponse change(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                       @Valid @RequestBody ChangeBookingRequest req) {
        return staffService.view(staffService.change(id, me.id(), req));
    }

    @PostMapping("/walk-in")
    @PreAuthorize("hasAnyRole('STAFF','OWNER')")
    @Operation(summary = "Record a walk-in or phone booking, saved as CONFIRMED (FR-017). 409 ROOM_NOT_AVAILABLE on overlap")
    public ResponseEntity<StaffBookingResponse> walkIn(@AuthenticationPrincipal AuthUser me,
                                                       @Valid @RequestBody WalkInRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(staffService.view(staffService.walkIn(me.id(), req)));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAnyRole('STAFF','OWNER')")
    @Operation(summary = "Confirm a pending request (FR-015). 409 INVALID_STATUS or REQUEST_EXPIRED")
    public StaffBookingResponse confirm(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return staffService.view(staffService.confirm(id, me.id()));
    }

    @PostMapping("/{id}/decline")
    @PreAuthorize("hasAnyRole('STAFF','OWNER')")
    @Operation(summary = "Decline a pending request with an optional reason (FR-016)")
    public StaffBookingResponse decline(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                        @Valid @RequestBody(required = false) ReasonRequest req) {
        return staffService.view(staffService.decline(id, me.id(), req == null ? null : req.reason()));
    }

    @PostMapping("/{id}/check-in")
    @PreAuthorize("hasAnyRole('STAFF','OWNER')")
    @Operation(summary = "Check in; room becomes OCCUPIED (FR-022). 409 NOT_CHECK_IN_DAY or ROOM_STILL_OCCUPIED")
    public StaffBookingResponse checkIn(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return staffService.view(staffService.checkIn(id, me.id()));
    }

    @PostMapping("/{id}/check-out")
    @PreAuthorize("hasAnyRole('STAFF','OWNER')")
    @Operation(summary = "Check out; room becomes CLEANING (FR-023). 409 UNPAID_BALANCE with the balance unless "
            + "confirmUnpaid is true (FR-024)")
    public StaffBookingResponse checkOut(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                         @RequestBody(required = false) CheckOutRequest req) {
        return staffService.view(staffService.checkOut(id, me.id(), req != null && req.confirmUnpaid()));
    }
}
