package edu.cit.lobitana.ajapartelle.booking.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Runs the request expiry (FR-010) every 5 minutes, well within the required 15. It also runs right after
 * start-up, so requests that expired while the backend was off are handled at once (SRS D-07, NFR-12).
 */
@Component
public class BookingExpiryJob {
    private static final Logger log = LoggerFactory.getLogger(BookingExpiryJob.class);

    private final BookingExpiryService expiry;
    private final Clock clock;

    public BookingExpiryJob(BookingExpiryService expiry, Clock clock) {
        this.expiry = expiry;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.booking.expiry-interval:PT5M}",
            initialDelayString = "${app.booking.expiry-initial-delay:PT0S}")
    public void run() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        int total = 0;
        int batch;
        do {
            batch = expiry.expireBatch(now);
            total += batch;
        } while (batch == BookingExpiryService.BATCH);
        if (total > 0) log.info("Expired {} unanswered booking request(s) (FR-010)", total);
    }
}
