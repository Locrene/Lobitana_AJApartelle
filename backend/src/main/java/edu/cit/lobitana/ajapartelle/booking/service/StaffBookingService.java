package edu.cit.lobitana.ajapartelle.booking.service;

import edu.cit.lobitana.ajapartelle.audit.service.AuditService;
import edu.cit.lobitana.ajapartelle.booking.dto.ChangeBookingRequest;
import edu.cit.lobitana.ajapartelle.booking.dto.StaffBookingResponse;
import edu.cit.lobitana.ajapartelle.booking.dto.TodayResponse;
import edu.cit.lobitana.ajapartelle.booking.dto.WalkInRequest;
import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.booking.entity.BookingSource;
import edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus;
import edu.cit.lobitana.ajapartelle.booking.repository.BookingRepository;
import edu.cit.lobitana.ajapartelle.calendar.client.CalendarGateway;
import edu.cit.lobitana.ajapartelle.calendar.repository.OutboxMessageRepository;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarOutbox;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarSyncState;
import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import edu.cit.lobitana.ajapartelle.common.paging.PageResponse;
import edu.cit.lobitana.ajapartelle.common.paging.Paging;
import edu.cit.lobitana.ajapartelle.room.entity.Room;
import edu.cit.lobitana.ajapartelle.room.entity.RoomStatus;
import edu.cit.lobitana.ajapartelle.room.repository.RoomRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Front-desk workflow (Features 3 and 4): the Today screen (FR-014, FR-021), confirm and decline (FR-015, FR-016),
 * walk-in and phone bookings (FR-017), staff cancellation (FR-019), check-in and check-out (FR-022 to FR-024).
 * Each status change locks the booking row and writes an audit row in the same transaction (NFR-08).
 * Changes that also touch the room lock the room first, then the booking, so they cannot deadlock with a new
 * booking of the same room (which holds the room's shared lock while it inserts).
 */
@Service
public class StaffBookingService {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.ENGLISH);

    private final BookingRepository bookings;
    private final RoomRepository rooms;
    private final BookingReferenceService references;
    private final BookingBalanceService balances;
    private final AuditService audit;
    private final CalendarOutbox calendar;
    private final OutboxMessageRepository outbox;
    private final CalendarGateway calendarGateway;
    private final Clock clock;
    private final ZoneId zone;

    public StaffBookingService(BookingRepository bookings, RoomRepository rooms, BookingReferenceService references,
                               BookingBalanceService balances, AuditService audit, CalendarOutbox calendar,
                               OutboxMessageRepository outbox, CalendarGateway calendarGateway, Clock clock,
                               ZoneId businessZone) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.references = references;
        this.balances = balances;
        this.audit = audit;
        this.calendar = calendar;
        this.outbox = outbox;
        this.calendarGateway = calendarGateway;
        this.clock = clock;
        this.zone = businessZone;
    }

    // ---------- reading ----------

    /** Pending requests, arrivals, in-house guests and departures, each with a count (FR-014, FR-021, Q4). */
    @Transactional(readOnly = true)
    public TodayResponse today() {
        LocalDate today = LocalDate.now(clock);
        return new TodayResponse(today,
                TodayResponse.Section.of(views(bookings.findOpenRequests(OffsetDateTime.now(clock)))),
                TodayResponse.Section.of(views(bookings.findArrivals(today))),
                TodayResponse.Section.of(views(bookings.findInHouse(today))),
                TodayResponse.Section.of(views(bookings.findDepartures(today))));
    }

    /**
     * Bookings by status and check-in date range, upcoming first; PENDING and CONFIRMED by default. One page at a
     * time (hardening, audit 2.3): default 20, at most 100 per page.
     */
    @Transactional(readOnly = true)
    public PageResponse<StaffBookingResponse> list(Collection<BookingStatus> statuses, LocalDate from, LocalDate to,
                                                   int page, int size) {
        PageRequest pageable = Paging.request(page, size, Paging.MAX_SIZE);
        if (from != null && to != null && to.isBefore(from)) {
            throw ApiException.invalidField("INVALID_DATES", "to", "The end date must be on or after the start date.");
        }
        Collection<BookingStatus> wanted = statuses == null || statuses.isEmpty()
                ? List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED) : statuses;
        return PageResponse.of(bookings.findForStaff(wanted, from == null ? LocalDate.of(1970, 1, 1) : from,
                to == null ? LocalDate.of(9999, 12, 31) : to, pageable), this::views);
    }

    /** One booking, with its Google Calendar sync state for the booking page (FR-051: synced, waiting or failed). */
    @Transactional(readOnly = true)
    public StaffBookingResponse get(Long id) {
        Booking b = bookings.findWithRoom(id).orElseThrow(StaffBookingService::notFound);
        String sync = outbox.findFirstByBookingIdOrderByIdDesc(id)
                .map(m -> CalendarSyncState.of(m, calendarGateway.isEnabled()))
                .orElse(null);
        return view(b).withCalendarSync(sync);
    }

    public StaffBookingResponse view(Booking b) {
        return StaffBookingResponse.from(b, balances.amountPaid(b), LocalDate.now(clock), OffsetDateTime.now(clock));
    }

    private List<StaffBookingResponse> views(List<Booking> list) {
        LocalDate today = LocalDate.now(clock);
        OffsetDateTime now = OffsetDateTime.now(clock);
        Map<Long, BigDecimal> paid = balances.amountsPaid(list);
        return list.stream().map(b -> StaffBookingResponse.from(b, paid.get(b.getId()), today, now)).toList();
    }

    // ---------- requests: confirm and decline (FR-015, FR-016) ----------

    /** One action: PENDING → CONFIRMED, recording the staff member and time. An expired request cannot be confirmed. */
    @Transactional
    public Booking confirm(Long bookingId, Long staffId) {
        Booking b = lock(bookingId);
        requireStatus(b, BookingStatus.PENDING, "Only a pending request can be confirmed.");
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (!b.getExpiresAt().isAfter(now)) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_EXPIRED",
                    "This request expired on " + b.getExpiresAt().atZoneSameInstant(zone).format(TIME)
                            + " and can no longer be confirmed. Ask the guest to book again.");
        }
        Map<String, Object> before = b.auditSnapshot();
        b.confirm(staffId, now);
        saveAndAudit(b, "CONFIRM", staffId, before);
        calendar.bookingConfirmed(b); // same transaction (FR-047, FR-051)
        return b;
    }

    /** One action: PENDING → DECLINED, with an optional reason. */
    @Transactional
    public Booking decline(Long bookingId, Long staffId, String reason) {
        Booking b = lock(bookingId);
        requireStatus(b, BookingStatus.PENDING, "Only a pending request can be declined.");
        Map<String, Object> before = b.auditSnapshot();
        b.decline(reason, OffsetDateTime.now(clock));
        return saveAndAudit(b, "DECLINE", staffId, before);
    }

    // ---------- walk-in and phone bookings (FR-017) ----------

    /** One form, saved directly as CONFIRMED; same date rules (FR-003, today allowed) and overlap rule (FR-009). */
    @Transactional
    public Booking walkIn(Long staffId, WalkInRequest req) {
        if (req.source() == BookingSource.ONLINE) {
            throw ApiException.invalidField("source", "Choose walk-in or phone.");
        }
        BookingRules.validateStay(req.checkIn(), req.checkOut(), LocalDate.now(clock), false);
        Room room = rooms.findActiveByIdForShare(req.roomId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "This room is not available for booking."));
        OffsetDateTime now = OffsetDateTime.now(clock);
        BigDecimal rate = room.getRoomType().getNightlyRate();
        Booking b = Booking.staffEntry(references.next(YearMonth.from(now.atZoneSameInstant(zone))), room, req.source(),
                req.guestName(), req.guestMobile(), req.checkIn(), req.checkOut(), rate,
                BookingRules.total(rate, BookingRules.nights(req.checkIn(), req.checkOut())), staffId, now);
        bookings.saveAndFlush(b); // overlap → 409 ROOM_NOT_AVAILABLE (FR-009)
        audit.record(AuditService.BOOKING, b.getId(), "CREATE", staffId, null, b.auditSnapshot());
        calendar.bookingConfirmed(b); // walk-ins are CONFIRMED at once (FR-047), same transaction (FR-051)
        return b;
    }

    // ---------- change dates or room (FR-018, Q17) ----------

    /**
     * Changes the dates and/or room of a CONFIRMED booking. The date rules apply (FR-003, Q12), except that a check-in
     * date that is not being changed may stay in the past (a late arrival extending the stay); the overlap rule
     * is checked again by the database (409 ROOM_NOT_AVAILABLE, FR-009), and the total is recalculated: same room
     * type keeps the booking's own rate, another room type takes that type's current rate (Q17). The paid flag
     * follows the new total (FR-028). Locks: both rooms (shared, lower id first), then the booking, the same order
     * as check-in, check-out and new bookings, so they cannot deadlock.
     */
    @Transactional
    public Booking change(Long bookingId, Long staffId, ChangeBookingRequest req) {
        Long currentRoomId = bookings.findRoomIdById(bookingId).orElseThrow(StaffBookingService::notFound);
        Long newRoomId = req.roomId();
        Room newRoom = null;
        for (Long roomId : new java.util.TreeSet<>(List.of(currentRoomId, newRoomId))) {
            if (roomId.equals(newRoomId)) {
                newRoom = rooms.findActiveByIdForShare(roomId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "ROOM_NOT_FOUND", "This room is not available for booking."));
            } else {
                rooms.findByIdForShare(roomId).orElseThrow(StaffBookingService::notFound);
            }
        }
        Booking b = lock(bookingId);
        if (!b.getRoom().getId().equals(currentRoomId)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONCURRENT_CHANGE",
                    "Someone else changed this booking at the same moment. Please try again.");
        }
        requireStatus(b, BookingStatus.CONFIRMED, "Only a confirmed booking can have its dates or room changed.");
        BookingRules.validateChange(b.getCheckInDate(), req.checkIn(), req.checkOut(), LocalDate.now(clock));
        if (newRoomId.equals(currentRoomId) && req.checkIn().equals(b.getCheckInDate())
                && req.checkOut().equals(b.getCheckOutDate())) {
            throw ApiException.invalidField("checkIn", "Change the dates or the room, or leave the booking as it is.");
        }

        boolean sameType = newRoom.getRoomType().getId().equals(b.getRoom().getRoomType().getId());
        BigDecimal rate = sameType ? b.getNightlyRate() : newRoom.getRoomType().getNightlyRate();
        BigDecimal total = BookingRules.total(rate, BookingRules.nights(req.checkIn(), req.checkOut()));
        OffsetDateTime now = OffsetDateTime.now(clock);
        Map<String, Object> before = b.auditSnapshot();
        b.changeStay(newRoom, req.checkIn(), req.checkOut(), rate, total, now);
        b.markPaid(total.subtract(balances.amountPaid(b)).signum() <= 0, now);
        bookings.saveAndFlush(b); // overlap → 409 ROOM_NOT_AVAILABLE; deadlock → 409 CONCURRENT_CHANGE
        audit.record(AuditService.BOOKING, b.getId(), "CHANGE", staffId, before, b.auditSnapshot());
        calendar.stayChanged(b); // same transaction (FR-048, FR-051)
        return b;
    }

    // ---------- cancellation by staff (FR-019, Q3) ----------

    /** Any PENDING or CONFIRMED booking, on any date (also no-shows), with a required reason. */
    @Transactional
    public Booking cancel(Long bookingId, Long staffId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.invalidField("reason", "Please give a reason for cancelling.");
        }
        Booking b = lock(bookingId);
        if (b.getStatus() != BookingStatus.PENDING && b.getStatus() != BookingStatus.CONFIRMED) {
            throw invalidStatus(b, "Only pending or confirmed bookings can be cancelled.");
        }
        boolean wasConfirmed = b.getStatus() == BookingStatus.CONFIRMED;
        Map<String, Object> before = b.auditSnapshot();
        b.cancel(staffId, reason, OffsetDateTime.now(clock));
        saveAndAudit(b, "CANCEL", staffId, before);
        if (wasConfirmed) calendar.confirmedBookingCancelled(b); // same transaction (FR-049, FR-051)
        return b;
    }

    // ---------- check-in and check-out (FR-022 to FR-024, Q6) ----------

    /**
     * CONFIRMED → CHECKED_IN and room → OCCUPIED. Allowed from the check-in date until the day before check-out (Q6),
     * and refused while another guest is still checked in to the room (late check-out).
     */
    @Transactional
    public Booking checkIn(Long bookingId, Long staffId) {
        Locked locked = lockRoomThenBooking(bookingId);
        Booking b = locked.booking();
        requireStatus(b, BookingStatus.CONFIRMED, "Only a confirmed booking can be checked in.");
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(b.getCheckInDate())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_CHECK_IN_DAY",
                    "This guest can check in from " + b.getCheckInDate() + ".");
        }
        if (!today.isBefore(b.getCheckOutDate())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_CHECK_IN_DAY",
                    "This stay ended on " + b.getCheckOutDate() + ". If the guest did not arrive, cancel the booking as a no-show.");
        }
        if (bookings.roomHasOtherGuestCheckedIn(locked.room().getId(), b.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "ROOM_STILL_OCCUPIED",
                    "Room " + locked.room().getRoomNumber() + " still has a checked-in guest. Check that guest out first.");
        }
        Map<String, Object> before = b.auditSnapshot();
        OffsetDateTime now = OffsetDateTime.now(clock);
        b.checkIn(now);
        locked.room().setStatus(RoomStatus.OCCUPIED);
        return saveAndAudit(b, "CHECK_IN", staffId, before);
    }

    /**
     * CHECKED_IN → CHECKED_OUT and room → CLEANING (FR-023). With an unpaid balance it is refused with
     * 409 UNPAID_BALANCE and the balance, unless staff confirm they want to continue (FR-024).
     */
    @Transactional
    public Booking checkOut(Long bookingId, Long staffId, boolean confirmUnpaid) {
        Locked locked = lockRoomThenBooking(bookingId);
        Booking b = locked.booking();
        requireStatus(b, BookingStatus.CHECKED_IN, "Only a checked-in guest can be checked out.");
        BigDecimal amountPaid = balances.amountPaid(b);
        BigDecimal balance = b.getTotalAmount().subtract(amountPaid);
        boolean unpaid = balance.signum() > 0;
        if (unpaid && !confirmUnpaid) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("balance", balance);
            details.put("totalAmount", b.getTotalAmount());
            details.put("amountPaid", amountPaid);
            throw ApiException.withDetails(HttpStatus.CONFLICT, "UNPAID_BALANCE",
                    "This booking still has an unpaid balance of " + peso(balance)
                            + ". Record the payment, or confirm to check out anyway.", details);
        }
        Map<String, Object> before = b.auditSnapshot();
        b.checkOut(OffsetDateTime.now(clock));
        locked.room().setStatus(RoomStatus.CLEANING);
        bookings.saveAndFlush(b);
        Map<String, Object> after = b.auditSnapshot();
        if (unpaid) after.put("checkedOutWithUnpaidBalance", balance.toPlainString()); // staff confirmed (FR-024)
        audit.record(AuditService.BOOKING, b.getId(), "CHECK_OUT", staffId, before, after);
        return b;
    }

    // ---------- helpers ----------

    private Booking lock(Long id) {
        return bookings.findByIdForUpdate(id).orElseThrow(StaffBookingService::notFound);
    }

    private record Locked(Room room, Booking booking) {}

    private Locked lockRoomThenBooking(Long bookingId) {
        Long roomId = bookings.findRoomIdById(bookingId).orElseThrow(StaffBookingService::notFound);
        Room room = rooms.findByIdForUpdate(roomId).orElseThrow(StaffBookingService::notFound);
        Booking b = lock(bookingId);
        if (!b.getRoom().getId().equals(roomId)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "This booking changed while you were working on it. Please try again.");
        }
        return new Locked(room, b);
    }

    private Booking saveAndAudit(Booking b, String action, Long staffId, Map<String, Object> before) {
        bookings.saveAndFlush(b);
        audit.record(AuditService.BOOKING, b.getId(), action, staffId, before, b.auditSnapshot());
        return b;
    }

    private static void requireStatus(Booking b, BookingStatus expected, String message) {
        if (b.getStatus() != expected) throw invalidStatus(b, message);
    }

    private static ApiException invalidStatus(Booking b, String message) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS",
                message + " Booking " + b.getReference() + " is " + b.getStatus() + ".");
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", "Booking not found.");
    }

    private static String peso(BigDecimal amount) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.US);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return "PHP " + f.format(amount);
    }
}
