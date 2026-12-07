package edu.cit.lobitana.ajapartelle.calendar;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.calendar.client.CalendarGateway;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarEvent;
import edu.cit.lobitana.ajapartelle.support.TestApi;
import edu.cit.lobitana.ajapartelle.support.TestApi.Account;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * New calendar updates go out right after the booking commits (FR-047: within one minute; NFR-03; SRS Figure 7),
 * on a background thread, so the staff member's request never waits for Google (NFR-12). A booking that is refused
 * sends nothing. The 5-minute job is pushed out of the way here, so only the after-commit send can reach the fake.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-that-is-definitely-longer-than-32-bytes",
        "app.jwt.expiration-minutes=480",
        "app.owner.email=owner@test.local",
        "app.owner.password=OwnerPass123",
        "app.owner.full-name=Test Owner",
        "app.owner.mobile=09170000000",
        "app.calendar.sync-initial-delay=PT24H",
        "app.calendar.sync-interval=PT24H",
        "app.calendar.send-after-commit=true"
})
@AutoConfigureMockMvc
class CalendarSendAfterCommitIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    /** A fake Google that can be slow. */
    static class SlowGoogle implements CalendarGateway {
        final List<String> calls = new CopyOnWriteArrayList<>();
        volatile long delayMillis;

        @Override public boolean isEnabled() { return true; }

        @Override public void upsert(String eventId, CalendarEvent event) {
            pause();
            calls.add("UPSERT " + eventId);
        }

        @Override public void delete(String eventId) {
            pause();
            calls.add("DELETE " + eventId);
        }

        private void pause() {
            if (delayMillis <= 0) return;
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @TestConfiguration
    static class Fakes {
        @Bean @Primary SlowGoogle slowGoogle() { return new SlowGoogle(); }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired SlowGoogle google;

    private TestApi api;
    private Cookie owner;
    private Account staff;

    @BeforeEach
    void setUp() throws Exception {
        google.calls.clear();
        google.delayMillis = 0;
        api = new TestApi(mvc, mapper);
        owner = api.owner();
        staff = api.newStaff(owner);
    }

    private static boolean within(Duration limit, BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + limit.toNanos();
        while (System.nanoTime() < end) {
            if (condition.getAsBoolean()) return true;
            Thread.sleep(50);
        }
        return condition.getAsBoolean();
    }

    private String rowStatus(long bookingId) {
        return jdbc.queryForObject("SELECT status FROM outbox_messages WHERE booking_id = ? ORDER BY id DESC LIMIT 1",
                String.class, bookingId);
    }

    @Test
    void aConfirmedBookingReachesTheCalendarWithinSecondsNotMinutes() throws Exception {
        long room = api.newRoom(owner, "1000");
        long id = api.json(api.walkIn(staff.cookie(), room, today().plusDays(2), today().plusDays(3))
                .andExpect(status().isCreated())).get("id").asLong();
        String eventId = jdbc.queryForObject("SELECT calendar_event_id FROM bookings WHERE id = ?", String.class, id);

        assertThat(within(Duration.ofSeconds(10), () -> "SENT".equals(rowStatus(id)))).isTrue();
        assertThat(google.calls).containsExactly("UPSERT " + eventId);
    }

    @Test
    void theStaffRequestDoesNotWaitForASlowGoogle() throws Exception {
        google.delayMillis = 3000;
        long room = api.newRoom(owner, "1000");

        long started = System.nanoTime();
        long id = api.json(api.walkIn(staff.cookie(), room, today().plusDays(5), today().plusDays(6))
                .andExpect(status().isCreated())).get("id").asLong();
        Duration took = Duration.ofNanos(System.nanoTime() - started);

        assertThat(took).isLessThan(Duration.ofMillis(2000)); // Google takes 3 s; the booking does not wait for it
        assertThat(within(Duration.ofSeconds(10), () -> "SENT".equals(rowStatus(id)))).isTrue();
    }

    @Test
    void aRefusedBookingSendsNothing() throws Exception {
        long room = api.newRoom(owner, "1000");
        api.walkIn(staff.cookie(), room, today().plusDays(8), today().plusDays(9)).andExpect(status().isCreated());
        assertThat(within(Duration.ofSeconds(10), () -> google.calls.size() == 1)).isTrue();

        // Overlap: 409, rolled back, so no row and no wake-up.
        api.walkIn(staff.cookie(), room, today().plusDays(8), today().plusDays(9)).andExpect(status().isConflict());
        Thread.sleep(1000);
        assertThat(google.calls).hasSize(1);
    }
}
