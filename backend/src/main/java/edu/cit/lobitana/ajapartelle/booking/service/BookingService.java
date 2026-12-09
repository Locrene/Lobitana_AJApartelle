package edu.cit.lobitana.ajapartelle.booking.service;

import edu.cit.lobitana.ajapartelle.audit.service.AuditService;
import edu.cit.lobitana.ajapartelle.booking.dto.BookingResponse;
import edu.cit.lobitana.ajapartelle.booking.dto.CreateBookingRequest;
import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus;
import edu.cit.lobitana.ajapartelle.booking.repository.BookingRepository;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarOutbox;
import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import edu.cit.lobitana.ajapartelle.common.paging.PageResponse;
import edu.cit.lobitana.ajapartelle.common.paging.Paging;
import edu.cit.lobitana.ajapartelle.room.entity.Room;
import edu.cit.lobitana.ajapartelle.room.repository.RoomRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Guest booking requests (FR-006 to FR-009), the guest's own list (FR-011) and guest cancellation (FR-012).
 * Every create and update writes an audit row in the same transaction (NFR-08).
 */
@Service
public class BookingService {
    private final BookingRepository bookings;
    private final RoomRepository rooms;
    private final BookingReferenceService references;
    private final AuditService audit;
    private final BookingBalanceService balances;
    private final CalendarOutbox calendar;
    private final Clock clock;
    private final ZoneId zone;

    public BookingService(BookingRepository bookings, RoomRepository rooms, BookingReferenceService references,
                          AuditService audit, BookingBalanceService balances, CalendarOutbox calendar, Clock clock,
                          ZoneId businessZone) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.references = references;
        this.audit = audit;
        this.balances = balances;
        this.calendar = calendar;
        this.clock = clock;
        this.zone = businessZone;
    }

    /**
     * Saves an online request as PENDING with a reference, the room's current rate and an expiry time (FR-008).
     * An overlap is refused by the database exclusion constraint (FR-009): nothing is saved, the reference number
     * is given back, and the handler answers 409 ROOM_NOT_AVAILABLE.
     */
    @Transactional
    public Booking requestBooking(Long guestUserId, CreateBookingRequest req) {
        LocalDate today = LocalDate.now(clock);
        BookingRules.validateStay(req.checkIn(), req.checkOut(), today, true);
        Room room = rooms.findActiveByIdForShare(req.roomId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND",
                        "This room is not available for booking."));

        OffsetDateTime now = OffsetDateTime.now(clock);
        String reference = references.next(YearMonth.from(now.atZoneSameInstant(zone)));
        BigDecimal rate = room.getRoomType().getNightlyRate();
        BigDecimal total = BookingRules.total(rate, BookingRules.nights(req.checkIn(), req.checkOut()));
        Booking booking = Booking.pendingRequest(reference, room, guestUserId, req.guestName(), req.guestMobile(),
                req.checkIn(), req.checkOut(), rate, total, now, BookingRules.expiresAt(now, req.checkIn(), zone));

        bookings.saveAndFlush(booking);
        audit.record(AuditService.BOOKING, booking.getId(), "CREATE", guestUserId, null, booking.auditSnapshot());
        return booking;
    }

    /** PENDING and CONFIRMED: not stayed yet, may still become a stay. */
    private static final List<BookingStatus> OPEN = List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);
    /** Ended without a stay (Cancelled tab). */
    private static final List<BookingStatus> ENDED = List.of(BookingStatus.CANCELLED, BookingStatus.DECLINED,
            BookingStatus.EXPIRED);

    /**
     * The guest's own bookings (FR-011), one page at a time (hardening, audit 2.3). The tab filters like the My
     * Bookings tabs: upcoming (soonest first), past and cancelled (latest check-in first); without a tab, all
     * bookings, newest first. Only the guest's own bookings are ever read.
     */
    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> listOwn(Long guestUserId, String tab, int page, int size) {
        PageRequest pageable = Paging.request(page, size, Paging.MAX_SIZE);
        LocalDate today = LocalDate.now(clock);
        Page<Booking> rows;
        if (tab == null || tab.isBlank()) rows = bookings.findOwn(guestUserId, pageable);
        else rows = switch (tab) {
            case "upcoming" -> bookings.findOwnUpcoming(guestUserId, OPEN, today, pageable);
            case "past" -> bookings.findOwnPast(guestUserId, OPEN, today, pageable);
            case "cancelled" -> bookings.findOwnCancelled(guestUserId, ENDED, pageable);
            default -> throw ApiException.invalidField("tab", "Tab must be upcoming, past or cancelled.");
        };
        return PageResponse.of(rows, list -> toGuestViews(list, today));
    }

    /** How many of the guest's bookings each My Bookings tab holds (counted apart from the paged list). */
    @Transactional(readOnly = true)
    public Map<String, Long> tabCounts(Long guestUserId) {
        LocalDate today = LocalDate.now(clock);
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("upcoming", bookings.countOwnUpcoming(guestUserId, OPEN, today));
        counts.put("past", bookings.countOwnPast(guestUserId, OPEN, today));
        counts.put("cancelled", bookings.countOwnCancelled(guestUserId, ENDED));
        return counts;
    }

    /**
     * A guest cancels his or her own PENDING or CONFIRMED booking before the check-in date (FR-012, Q3).
     * Another guest's booking is answered with 404, so its existence is not revealed (Q18).
     */
    @Transactional
    public Booking cancelOwn(Long guestUserId, Long bookingId, String reason) {
        Booking b = bookings.findByIdForUpdate(bookingId)
                .filter(x -> guestUserId.equals(x.getGuestUserId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", "Booking not found."));
        if (b.getStatus() != BookingStatus.PENDING && b.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS",
                    "Only pending or confirmed bookings can be cancelled. This booking is " + b.getStatus() + ".");
        }
        if (!LocalDate.now(clock).isBefore(b.getCheckInDate())) {
            throw new ApiException(HttpStatus.CONFLICT, "CANCEL_TOO_LATE",
                    "Bookings can be cancelled online only before the check-in date. Please contact the front desk.");
        }
        boolean wasConfirmed = b.getStatus() == BookingStatus.CONFIRMED;
        Map<String, Object> before = b.auditSnapshot();
        b.cancel(guestUserId, reason, OffsetDateTime.now(clock));
        bookings.saveAndFlush(b);
        audit.record(AuditService.BOOKING, b.getId(), "CANCEL", guestUserId, before, b.auditSnapshot());
        if (wasConfirmed) calendar.confirmedBookingCancelled(b); // same transaction (FR-049, FR-051)
        return b;
    }

    /** Current stays and upcoming bookings of a guest, nearest check-in first (guest dashboard). */
    @Transactional(readOnly = true)
    public List<BookingResponse> listCurrentAndUpcoming(Long guestUserId) {
        LocalDate today = LocalDate.now(clock);
        return toGuestViews(bookings.findCurrentAndUpcoming(guestUserId, BookingStatus.BLOCKING, today), today);
    }

    public BookingResponse toGuestView(Booking b) {
        return toGuestView(b, balances.amountPaid(b), LocalDate.now(clock));
    }

    /** Guest views with the amount paid of every booking read in one query (FR-011). */
    private List<BookingResponse> toGuestViews(List<Booking> list, LocalDate today) {
        Map<Long, BigDecimal> paid = balances.amountsPaid(list);
        return list.stream().map(b -> toGuestView(b, paid.get(b.getId()), today)).toList();
    }

    private static BookingResponse toGuestView(Booking b, BigDecimal amountPaid, LocalDate today) {
        boolean canCancel = (b.getStatus() == BookingStatus.PENDING || b.getStatus() == BookingStatus.CONFIRMED)
                && today.isBefore(b.getCheckInDate());
        return BookingResponse.from(b, amountPaid, canCancel);
    }
}
