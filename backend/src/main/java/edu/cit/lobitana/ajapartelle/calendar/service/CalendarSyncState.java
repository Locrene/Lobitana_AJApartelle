package edu.cit.lobitana.ajapartelle.calendar.service;

import edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage;

/** The booking page's one-word view of a booking's newest calendar update (FR-051). */
public final class CalendarSyncState {
    public static final String SYNCED = "SYNCED";
    public static final String WAITING = "WAITING";
    public static final String RETRYING = "RETRYING";
    public static final String FAILED = "FAILED";
    public static final String OFF = "OFF";

    private CalendarSyncState() {}

    public static String of(OutboxMessage m, boolean syncEnabled) {
        return switch (m.getStatus()) {
            case SENT -> SYNCED;
            case FAILED -> FAILED;
            case PENDING -> !syncEnabled ? OFF : m.getAttempts() > 0 ? RETRYING : WAITING;
        };
    }
}
