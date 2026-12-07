package edu.cit.lobitana.ajapartelle.calendar.service;

import edu.cit.lobitana.ajapartelle.booking.entity.Booking;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * What a booking's Google Calendar event shows (FR-047, FR-050, NFR-21): an all-day event from the check-in date to
 * the check-out date (Google treats the end date as exclusive, so the last night is the night before check-out),
 * titled "Rm &lt;room&gt; · &lt;first name&gt; &lt;last initial&gt;. · &lt;reference&gt;". Nothing else about the
 * guest is used: no mobile number, email address, payment or note ever leaves the system.
 */
public record CalendarEvent(String summary, String description, LocalDate startDate, LocalDate endDate) {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
    /** Letters (any language), marks, apostrophes, periods and hyphens; anything else typed into a name is dropped. */
    private static final Pattern NOT_NAME = Pattern.compile("[^\\p{L}\\p{M}'’.-]");
    private static final int MAX_FIRST_NAME = 30;

    public static CalendarEvent of(Booking b) {
        String room = b.getRoom().getRoomNumber();
        long nights = ChronoUnit.DAYS.between(b.getCheckInDate(), b.getCheckOutDate());
        String summary = "Rm " + room + " · " + shortName(b.getGuestName()) + " · " + b.getReference();
        String description = "AJ Apartelle booking " + b.getReference() + ". Room " + room + ", "
                + DAY.format(b.getCheckInDate()) + " to " + DAY.format(b.getCheckOutDate())
                + " (" + nights + (nights == 1 ? " night" : " nights") + ").";
        return new CalendarEvent(summary, description, b.getCheckInDate(), b.getCheckOutDate());
    }

    /**
     * First name and last initial (FR-050): the first word of the full name and the first letter of its last word,
     * e.g. "Juan Dela Cruz" → "Juan C.". A one-word name is shown alone; an empty one as "Guest".
     */
    static String shortName(String fullName) {
        String[] words = fullName == null ? new String[0] : fullName.trim().split("\\s+");
        String first = words.length == 0 ? "" : NOT_NAME.matcher(words[0]).replaceAll("");
        if (first.length() > MAX_FIRST_NAME) first = first.substring(0, MAX_FIRST_NAME);
        if (first.isEmpty()) return "Guest";
        if (words.length < 2) return first;
        String last = NOT_NAME.matcher(words[words.length - 1]).replaceAll("");
        int cp = last.codePoints().filter(Character::isLetter).findFirst().orElse(-1);
        return cp < 0 ? first : first + " " + new String(Character.toChars(Character.toUpperCase(cp))) + ".";
    }

    /** Stored in the outbox row with the event id; the same fields go to Google. */
    public Map<String, Object> toPayload(String eventId) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("eventId", eventId);
        p.put("summary", summary);
        p.put("description", description);
        p.put("startDate", startDate.toString());
        p.put("endDate", endDate.toString());
        return p;
    }

    public static CalendarEvent fromPayload(Map<String, Object> p) {
        return new CalendarEvent((String) p.get("summary"), (String) p.get("description"),
                LocalDate.parse((String) p.get("startDate")), LocalDate.parse((String) p.get("endDate")));
    }
}
