package edu.cit.lobitana.ajapartelle.calendar.service;

import edu.cit.lobitana.ajapartelle.calendar.client.CalendarException;
import edu.cit.lobitana.ajapartelle.calendar.client.CalendarGateway;
import edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage;
import edu.cit.lobitana.ajapartelle.calendar.repository.OutboxMessageRepository;
import edu.cit.lobitana.ajapartelle.booking.repository.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Sends the outbox to Google Calendar after commit (FR-047 to FR-051, NFR-12). Each due row is claimed in a short
 * transaction, the Google call runs outside any transaction (with timeouts), and the result is saved in another
 * short transaction, so a slow or failing Google never holds a booking lock or rolls back a booking.
 * A failed row is retried every 5 minutes; 24 hours after its first attempt it is marked FAILED and shown to the
 * owner. Updates of one booking go out in order. Logs carry the booking reference and the error class only.
 */
@Service
public class CalendarSyncService {
    static final int BATCH = 50;

    private static final Logger log = LoggerFactory.getLogger(CalendarSyncService.class);

    private final OutboxMessageRepository outbox;
    private final BookingRepository bookings;
    private final CalendarGateway gateway;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final Duration retryInterval;
    private final Duration giveUpAfter;

    public CalendarSyncService(OutboxMessageRepository outbox, BookingRepository bookings, CalendarGateway gateway,
                               PlatformTransactionManager transactions, Clock clock,
                               @Value("${app.calendar.retry-interval:PT5M}") Duration retryInterval,
                               @Value("${app.calendar.give-up-after:PT24H}") Duration giveUpAfter) {
        this.outbox = outbox;
        this.bookings = bookings;
        this.gateway = gateway;
        this.tx = new TransactionTemplate(transactions);
        this.clock = clock;
        this.retryInterval = retryInterval;
        this.giveUpAfter = giveUpAfter;
    }

    /** One pass over the due rows. Does nothing while sync is off: rows wait, with their 24 hours not started. */
    public Result runOnce() {
        if (!gateway.isEnabled()) return new Result(0, 0, 0);
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<Long> due = outbox.findDueIds(now, PageRequest.of(0, BATCH));
        int sent = 0, retrying = 0, failed = 0;
        for (Long id : due) {
            switch (process(id, now)) {
                case SENT -> sent++;
                case RETRYING -> retrying++;
                case FAILED -> failed++;
                case SKIPPED -> { }
            }
        }
        return new Result(sent, retrying, failed);
    }

    public record Result(int sent, int retrying, int failed) {}

    enum Outcome { SENT, RETRYING, FAILED, SKIPPED }

    private Outcome process(Long id, OffsetDateTime now) {
        OutboxMessage m = tx.execute(s -> {
            OutboxMessage row = outbox.findById(id).orElse(null);
            if (row == null || outbox.hasOlderPending(row.getBookingId(), row.getId())) return null;
            return outbox.claim(id, now, now.plus(retryInterval)) == 1 ? row : null;
        });
        if (m == null) return Outcome.SKIPPED;

        String reference = bookings.findById(m.getBookingId()).map(b -> b.getReference()).orElse("#" + m.getBookingId());
        String eventId = (String) m.getPayload().get("eventId");
        String error = null;
        try {
            if (m.getType() == OutboxMessage.Type.CALENDAR_DELETE) gateway.delete(eventId);
            else gateway.upsert(eventId, CalendarEvent.fromPayload(m.getPayload()));
        } catch (CalendarException e) {
            error = e.reason();
        } catch (RuntimeException e) {
            error = e.getClass().getSimpleName(); // never the message: it could hold a URL or personal data
        }

        String failure = error;
        return tx.execute(s -> {
            OutboxMessage row = outbox.findById(id).orElseThrow();
            if (failure == null) {
                row.markSent(now);
                log.info("Calendar {} sent for booking {}", label(row.getType()), reference);
                return Outcome.SENT;
            }
            if (row.markAttemptFailed(failure, now, retryInterval, giveUpAfter)) {
                log.error("Calendar {} for booking {} failed and will not be retried: still failing {} after the first"
                        + " attempt ({}). The owner can see it in the calendar sync list.",
                        label(row.getType()), reference, describe(giveUpAfter), failure);
                return Outcome.FAILED;
            }
            log.warn("Calendar {} for booking {} failed ({}); next try in {}", label(row.getType()), reference, failure,
                    describe(retryInterval));
            return Outcome.RETRYING;
        });
    }

    private static String label(OutboxMessage.Type type) {
        return switch (type) {
            case CALENDAR_CREATE -> "event";
            case CALENDAR_UPDATE -> "update";
            case CALENDAR_DELETE -> "removal";
        };
    }

    private static String describe(Duration d) {
        return d.toHours() >= 1 && d.toMinutesPart() == 0 ? d.toHours() + " hours" : d.toMinutes() + " minutes";
    }
}
