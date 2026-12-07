package edu.cit.lobitana.ajapartelle.calendar.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends new calendar updates right after the booking transaction commits (FR-047 to FR-049: within one minute;
 * NFR-03; SRS Figure 7: the commit wakes the outbox worker). The send runs on its own background thread, so the
 * staff member's request never waits for Google; a failure is simply retried by the 5-minute job (FR-051).
 * One run waiting is enough: it picks up every due row, so further wake-ups while it waits are dropped.
 */
@Component
public class CalendarSendAfterCommit implements DisposableBean {
    private static final Logger log = LoggerFactory.getLogger(CalendarSendAfterCommit.class);

    private final CalendarSyncService sync;
    private final boolean enabled;
    private final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

    public CalendarSendAfterCommit(CalendarSyncService sync,
                                   @Value("${app.calendar.send-after-commit:true}") boolean enabled) {
        this.sync = sync;
        this.enabled = enabled;
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(1);
        executor.setThreadNamePrefix("calendar-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOutboxWritten(CalendarOutbox.Written event) {
        if (!enabled) return;
        try {
            executor.execute(this::run);
        } catch (TaskRejectedException alreadyQueued) {
            // A run is already waiting; it will send this row too.
        }
    }

    private void run() {
        try {
            sync.runOnce();
        } catch (RuntimeException e) {
            log.warn("Calendar sync after a booking change did not finish ({}); the 5-minute job will retry",
                    e.getClass().getSimpleName());
        }
    }

    @Override
    public void destroy() {
        executor.shutdown();
    }
}
