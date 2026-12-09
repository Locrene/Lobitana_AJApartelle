package edu.cit.lobitana.ajapartelle.calendar.client;

/**
 * A Google Calendar call that did not succeed (HTTP error, timeout, network error, bad key). The reason is short and
 * safe to log and store: an HTTP status or an exception class, never a URL, calendar id, key or personal data.
 */
public class CalendarException extends RuntimeException {
    private final String reason;

    public CalendarException(String reason) {
        super(reason, null, false, false);
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }
}
