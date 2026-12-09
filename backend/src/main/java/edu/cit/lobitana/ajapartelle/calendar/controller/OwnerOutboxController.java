package edu.cit.lobitana.ajapartelle.calendar.controller;

import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.booking.repository.BookingRepository;
import edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage;
import edu.cit.lobitana.ajapartelle.calendar.repository.OutboxMessageRepository;
import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import edu.cit.lobitana.ajapartelle.common.paging.PageResponse;
import edu.cit.lobitana.ajapartelle.common.paging.Paging;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Owner's view of the Google Calendar outbox (FR-051: failed updates are shown to the owner; a first step towards
 * the sync status page, FR-039). Lists rows by status, newest first, one page at a time. The rows hold no personal
 * data beyond what the calendar event shows, and only the booking reference is returned here.
 */
@RestController
@RequestMapping("/api/v1/owner/outbox")
@PreAuthorize("hasRole('OWNER')")
@Tag(name = "Calendar sync")
public class OwnerOutboxController {
    private final OutboxMessageRepository outbox;
    private final BookingRepository bookings;

    public OwnerOutboxController(OutboxMessageRepository outbox, BookingRepository bookings) {
        this.outbox = outbox;
        this.bookings = bookings;
    }

    public record Item(Long id, Long bookingId, String reference, String type, String status, int attempts,
                       String lastError, OffsetDateTime createdAt, OffsetDateTime firstAttemptedAt,
                       OffsetDateTime nextAttemptAt, OffsetDateTime sentAt) {}

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Google Calendar updates by status (FAILED by default, or PENDING, SENT), newest first (FR-051)")
    public PageResponse<Item> list(@RequestParam(defaultValue = "FAILED") String status,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
        OutboxMessage.Status wanted;
        try {
            wanted = OutboxMessage.Status.valueOf(status);
        } catch (IllegalArgumentException e) {
            throw ApiException.invalidField("status", "Status must be FAILED, PENDING or SENT.");
        }
        return PageResponse.of(outbox.findByStatusOrderByIdDesc(wanted, Paging.request(page, size, Paging.MAX_SIZE)),
                rows -> {
                    Map<Long, String> refs = bookings.findAllById(rows.stream().map(OutboxMessage::getBookingId)
                                    .distinct().toList()).stream()
                            .collect(Collectors.toMap(Booking::getId, Booking::getReference, (a, b) -> a));
                    return rows.stream().map(item(refs)).toList();
                });
    }

    private static Function<OutboxMessage, Item> item(Map<Long, String> refs) {
        return m -> new Item(m.getId(), m.getBookingId(), refs.get(m.getBookingId()), m.getType().name(),
                m.getStatus().name(), m.getAttempts(), m.getLastError(), m.getCreatedAt(), m.getFirstAttemptedAt(),
                m.getNextAttemptAt(), m.getSentAt());
    }
}
