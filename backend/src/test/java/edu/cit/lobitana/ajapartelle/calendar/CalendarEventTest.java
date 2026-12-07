package edu.cit.lobitana.ajapartelle.calendar;

import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarEvent;
import edu.cit.lobitana.ajapartelle.room.entity.Room;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** What a Google Calendar event may show (FR-047, FR-050, NFR-21 / RA 10173). */
class CalendarEventTest {

    private static Booking booking(String guestName) {
        Room room = mock(Room.class);
        when(room.getRoomNumber()).thenReturn("203");
        Booking b = mock(Booking.class);
        when(b.getRoom()).thenReturn(room);
        when(b.getReference()).thenReturn("AJ-2612-0042");
        when(b.getGuestName()).thenReturn(guestName);
        when(b.getGuestMobile()).thenReturn("09171234567");
        when(b.getTotalAmount()).thenReturn(new BigDecimal("2400.00"));
        when(b.getCheckInDate()).thenReturn(LocalDate.of(2026, 12, 26));
        when(b.getCheckOutDate()).thenReturn(LocalDate.of(2026, 12, 28));
        return b;
    }

    @Test
    void theEventShowsOnlyRoomFirstNameLastInitialDatesAndReference() {
        CalendarEvent e = CalendarEvent.of(booking("Juan Dela Cruz"));

        assertThat(e.summary()).isEqualTo("Rm 203 · Juan C. · AJ-2612-0042");
        assertThat(e.description()).isEqualTo("AJ Apartelle booking AJ-2612-0042. Room 203, Dec 26, 2026 to Dec 28, 2026 (2 nights).");
        // All-day event from check-in to check-out (Google's end date is exclusive: the last night is Dec 27).
        assertThat(e.startDate()).isEqualTo("2026-12-26");
        assertThat(e.endDate()).isEqualTo("2026-12-28");

        // Privacy: no mobile number, no email address, no amount, no surname beyond its initial.
        Map<String, Object> payload = e.toPayload("ajtest");
        String everything = payload.toString();
        assertThat(everything).doesNotContain("0917", "1234567", "@", "2400", "₱", "Dela", "Cruz");
        assertThat(payload).containsOnlyKeys("eventId", "summary", "description", "startDate", "endDate");
        assertThat(CalendarEvent.fromPayload(payload)).isEqualTo(e);
    }

    @Test
    void namesAreShortenedAndCleaned() {
        assertThat(CalendarEvent.of(booking("Maria")).summary()).isEqualTo("Rm 203 · Maria · AJ-2612-0042");
        assertThat(CalendarEvent.of(booking("  maria   santos ")).summary()).contains("· maria S. ·");
        assertThat(CalendarEvent.of(booking("Ñoño Ödegaard")).summary()).contains("· Ñoño Ö. ·");
        // Anything that is not part of a name is dropped, so a typed phone number or link cannot reach the calendar.
        assertThat(CalendarEvent.of(booking("Ana<script> 0917-123-4567")).summary()).contains("· Anascript ·")
                .doesNotContain("0917");
        assertThat(CalendarEvent.of(booking("   ")).summary()).isEqualTo("Rm 203 · Guest · AJ-2612-0042");
    }

    @Test
    void aOneNightStaySaysNight() {
        Booking b = booking("Juan Dela Cruz");
        when(b.getCheckOutDate()).thenReturn(LocalDate.of(2026, 12, 27));
        assertThat(CalendarEvent.of(b).description()).endsWith("(1 night).");
    }
}
