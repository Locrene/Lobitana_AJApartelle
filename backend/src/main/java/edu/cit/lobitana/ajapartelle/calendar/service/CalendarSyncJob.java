package edu.cit.lobitana.ajapartelle.calendar.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the Google Calendar outbox every 5 minutes (FR-051), and soon after start-up so updates queued while the
 * backend was off go out at once (D-07, NFR-12). One pass handles up to 50 due rows; the next pass takes the rest.
 */
@Component
public class CalendarSyncJob {
    private final CalendarSyncService sync;

    public CalendarSyncJob(CalendarSyncService sync) {
        this.sync = sync;
    }

    @Scheduled(fixedDelayString = "${app.calendar.sync-interval:PT5M}",
            initialDelayString = "${app.calendar.sync-initial-delay:PT30S}")
    public void run() {
        CalendarSyncService.Result r;
        do {
            r = sync.runOnce();
        } while (r.sent() + r.retrying() + r.failed() == CalendarSyncService.BATCH);
    }
}
