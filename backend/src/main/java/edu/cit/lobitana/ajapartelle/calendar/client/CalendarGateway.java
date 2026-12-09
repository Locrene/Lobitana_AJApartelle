package edu.cit.lobitana.ajapartelle.calendar.client;

import edu.cit.lobitana.ajapartelle.calendar.service.CalendarEvent;

/** Google Calendar as seen by the outbox worker (FR-047 to FR-051). Every method is safe to repeat. */
public interface CalendarGateway {

    /** False when sync is turned off on this server (no credentials); outbox rows then wait. */
    boolean isEnabled();

    /** Creates the event with this id, or brings an existing one up to date. */
    void upsert(String eventId, CalendarEvent event);

    /** Deletes the event; an event that is already gone counts as done. */
    void delete(String eventId);
}
