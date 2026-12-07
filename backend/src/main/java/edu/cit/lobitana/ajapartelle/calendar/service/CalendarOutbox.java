package edu.cit.lobitana.ajapartelle.calendar.service;

import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage;
import edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage.Type;
import edu.cit.lobitana.ajapartelle.calendar.repository.OutboxMessageRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Writes Google Calendar updates to the outbox in the booking's own transaction (FR-051, NFR-12): the row is saved
 * or rolled back together with the booking change, and Google is only called later by {@link CalendarSyncService}.
 * Create when a booking becomes CONFIRMED (FR-047, walk-ins included), update when its dates or room change
 * (FR-048), delete when a confirmed booking is cancelled (FR-049).
 */
@Service
public class CalendarOutbox {
    /** Published with every new row; {@link CalendarSendAfterCommit} sends it once the booking has committed. */
    public record Written(Long bookingId) {}

    private final OutboxMessageRepository outbox;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CalendarOutbox(OutboxMessageRepository outbox, ApplicationEventPublisher events, Clock clock) {
        this.outbox = outbox;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void bookingConfirmed(Booking b) {
        b.assignCalendarEventId(newEventId());
        save(b, Type.CALENDAR_CREATE, CalendarEvent.of(b).toPayload(b.getCalendarEventId()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void stayChanged(Booking b) {
        if (b.getCalendarEventId() == null) {
            bookingConfirmed(b); // confirmed before calendar sync existed: create the event now
            return;
        }
        save(b, Type.CALENDAR_UPDATE, CalendarEvent.of(b).toPayload(b.getCalendarEventId()));
    }

    /** Only for a booking that was CONFIRMED; a pending request never had an event. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void confirmedBookingCancelled(Booking b) {
        if (b.getCalendarEventId() == null) return; // no event was ever planned for it
        save(b, Type.CALENDAR_DELETE, Map.of("eventId", b.getCalendarEventId()));
    }

    private void save(Booking b, Type type, Map<String, Object> payload) {
        outbox.save(new OutboxMessage(b.getId(), type, payload, OffsetDateTime.now(clock)));
        events.publishEvent(new Written(b.getId())); // delivered only if the booking transaction commits
    }

    /**
     * Google event ids use the letters a to v and digits (base32hex); "aj" plus a random UUID in lower-case hex fits,
     * and is different on every installation, so two copies of the app sharing a calendar never clash.
     */
    static String newEventId() {
        return "aj" + UUID.randomUUID().toString().replace("-", "");
    }
}
