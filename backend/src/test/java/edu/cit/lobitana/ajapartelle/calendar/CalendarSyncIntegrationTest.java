package edu.cit.lobitana.ajapartelle.calendar;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.calendar.client.CalendarException;
import edu.cit.lobitana.ajapartelle.calendar.client.CalendarGateway;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarEvent;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarSyncService;
import edu.cit.lobitana.ajapartelle.support.MutableClock;
import edu.cit.lobitana.ajapartelle.support.TestApi;
import edu.cit.lobitana.ajapartelle.support.TestApi.Account;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Google Calendar sync end to end against PostgreSQL 16, with a fake Google (no real calendar is ever called):
 * outbox rows in the booking's own transaction (FR-051, NFR-12), create/update/delete with one event id
 * (FR-047 to FR-049), retries every 5 minutes and FAILED after 24 hours, order per booking, the booking page's sync
 * line, the owner's failed list, and sync turned off. The scheduled job is pushed out of the way; each test runs
 * the worker itself and moves the clock.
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
        "app.calendar.send-after-commit=false" // each test runs the worker itself; CalendarSendAfterCommitIntegrationTest covers it
})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class CalendarSyncIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    /** Stands in for Google: records every call, and can be switched off or made to fail. */
    static class FakeGoogle implements CalendarGateway {
        record Call(String op, String eventId, CalendarEvent event) {}

        final List<Call> calls = new CopyOnWriteArrayList<>();
        volatile boolean enabled = true;
        volatile String failWith; // e.g. "Timeout" or "HTTP 503"; null = success

        @Override public boolean isEnabled() { return enabled; }

        @Override public void upsert(String eventId, CalendarEvent event) {
            calls.add(new Call("UPSERT", eventId, event));
            if (failWith != null) throw new CalendarException(failWith);
        }

        @Override public void delete(String eventId) {
            calls.add(new Call("DELETE", eventId, null));
            if (failWith != null) throw new CalendarException(failWith);
        }

        void reset() { calls.clear(); enabled = true; failWith = null; }
    }

    @TestConfiguration
    static class Fakes {
        @Bean @Primary FakeGoogle fakeGoogle() { return new FakeGoogle(); }
        @Bean @Primary MutableClock testClock() { return new MutableClock(Instant.now(), ZoneId.of("Asia/Manila")); }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired FakeGoogle google;
    @Autowired MutableClock clock;
    @Autowired CalendarSyncService sync;

    private TestApi api;
    private Cookie owner;
    private Account staff;

    @BeforeEach
    void setUp() throws Exception {
        google.reset();
        clock.set(Instant.now());
        api = new TestApi(mvc, mapper);
        owner = api.owner();
        staff = api.newStaff(owner);
        // Rows left by earlier tests in this class must not be picked up by the worker here.
        jdbc.update("UPDATE outbox_messages SET status = 'FAILED' WHERE status = 'PENDING'");
    }

    private org.springframework.test.web.servlet.ResultActions patchJson(String path, Cookie cookie, String body)
            throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(path).cookie(cookie)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body));
    }

    private long walkIn(long room, LocalDate in, LocalDate out) throws Exception {
        return api.json(api.walkIn(staff.cookie(), room, in, out).andExpect(status().isCreated())).get("id").asLong();
    }

    private List<Map<String, Object>> rows(long bookingId) {
        return jdbc.queryForList("SELECT * FROM outbox_messages WHERE booking_id = ? ORDER BY id", bookingId);
    }

    private String eventIdOf(long bookingId) {
        return jdbc.queryForObject("SELECT calendar_event_id FROM bookings WHERE id = ?", String.class, bookingId);
    }

    private String reference(long bookingId) {
        return jdbc.queryForObject("SELECT reference FROM bookings WHERE id = ?", String.class, bookingId);
    }

    private String syncLine(long bookingId) throws Exception {
        JsonNode b = api.json(api.get("/api/v1/bookings/" + bookingId, staff.cookie()).andExpect(status().isOk()));
        return b.has("calendarSync") ? b.get("calendarSync").asText() : null;
    }

    // ---------- outbox rows are written with the booking change (FR-051, NFR-12) ----------

    @Test
    void outboxRowsAreWrittenInTheSameTransactionAsTheBookingChange() throws Exception {
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();

        // A guest's request is PENDING: no event yet.
        long request = api.json(api.book(guest.cookie(), room, today().plusDays(3), today().plusDays(5))
                .andExpect(status().isCreated())).get("id").asLong();
        assertThat(rows(request)).isEmpty();
        assertThat(syncLine(request)).isNull();

        // Confirming it queues the create, and the booking already knows its event id.
        api.action("/api/v1/bookings/" + request + "/confirm", staff.cookie()).andExpect(status().isOk());
        String eventId = eventIdOf(request);
        assertThat(eventId).matches("aj[0-9a-f]{32}");
        Map<String, Object> create = rows(request).get(0);
        assertThat(create.get("type")).isEqualTo("CALENDAR_CREATE");
        assertThat(create.get("status")).isEqualTo("PENDING");
        assertThat(create.get("attempts")).isEqualTo(0);
        JsonNode payload = mapper.readTree(create.get("payload").toString());
        assertThat(payload.get("eventId").asText()).isEqualTo(eventId);
        assertThat(payload.get("summary").asText()).isEqualTo("Rm " + roomNumber(room) + " · Maria S. · " + reference(request));
        assertThat(payload.toString()).doesNotContain("09171234567").doesNotContain("@");
        assertThat(syncLine(request)).isEqualTo("WAITING");

        // A change of dates queues an update for the same event; cancelling queues its removal.
        patchJson("/api/v1/bookings/" + request, staff.cookie(), """
                {"roomId":%d,"checkIn":"%s","checkOut":"%s"}""".formatted(room, today().plusDays(4), today().plusDays(6)))
                .andExpect(status().isOk());
        api.postJson("/api/v1/bookings/" + request + "/cancel", staff.cookie(), "{\"reason\":\"Guest called\"}")
                .andExpect(status().isOk());
        assertThat(rows(request)).extracting(r -> r.get("type"))
                .containsExactly("CALENDAR_CREATE", "CALENDAR_UPDATE", "CALENDAR_DELETE");
        assertThat(rows(request)).extracting(r -> mapper.convertValue(readJson(r.get("payload")), Map.class).get("eventId"))
                .containsOnly(eventId);

        // A walk-in is CONFIRMED at once: one create.
        long walkIn = walkIn(room, today().plusDays(10), today().plusDays(11));
        assertThat(rows(walkIn)).extracting(r -> r.get("type")).containsExactly("CALENDAR_CREATE");

        // No event for requests that never became confirmed.
        long declined = api.json(api.book(guest.cookie(), room, today().plusDays(20), today().plusDays(21))).get("id").asLong();
        api.postJson("/api/v1/bookings/" + declined + "/decline", staff.cookie(), "{}").andExpect(status().isOk());
        long withdrawn = api.json(api.book(guest.cookie(), room, today().plusDays(22), today().plusDays(23))).get("id").asLong();
        api.postJson("/api/v1/bookings/" + withdrawn + "/cancel", guest.cookie(), "{}").andExpect(status().isOk());
        assertThat(rows(declined)).isEmpty();
        assertThat(rows(withdrawn)).isEmpty();

        // A booking that is refused (overlap, 409) leaves no outbox row: the row is in the same transaction.
        long before = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_messages", Long.class);
        api.walkIn(staff.cookie(), room, today().plusDays(10), today().plusDays(11)).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM outbox_messages", Long.class)).isEqualTo(before);
    }

    // ---------- the external system failure case ----------

    /**
     * External system failure (hardening report): Google Calendar is down (timeout). The booking is confirmed and
     * saved anyway, nothing crashes, the update waits for the next try, and the booking page says it will retry.
     */
    @Test
    void bookingStillSucceedsWhenGoogleCalendarIsDown(CapturedOutput output) throws Exception {
        google.failWith = "Timeout";
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();
        long id = api.json(api.book(guest.cookie(), room, today().plusDays(3), today().plusDays(4))).get("id").asLong();

        api.action("/api/v1/bookings/" + id + "/confirm", staff.cookie())
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));

        CalendarSyncService.Result r = sync.runOnce();
        assertThat(r.retrying()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id)).isEqualTo("CONFIRMED");
        Map<String, Object> row = rows(id).get(0);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("attempts")).isEqualTo(1);
        assertThat(row.get("last_error")).isEqualTo("Timeout");
        assertThat(((java.sql.Timestamp) row.get("next_attempt_at")).toInstant())
                .isCloseTo(clock.instant().plus(Duration.ofMinutes(5)), within(1, ChronoUnit.MILLIS)); // DB keeps microseconds
        assertThat(syncLine(id)).isEqualTo("RETRYING");

        assertThat(output.getAll()).contains("WARN").contains("for booking " + reference(id) + " failed (Timeout)")
                .doesNotContain("Maria");
    }

    // ---------- success: one event id for create, update and delete ----------

    @Test
    void theWorkerSendsTheEventAndUpdatesAndDeletesUseTheSameEventId() throws Exception {
        long room = api.newRoom(owner, "1000");
        long id = walkIn(room, today().plusDays(2), today().plusDays(4));
        String eventId = eventIdOf(id);

        assertThat(sync.runOnce().sent()).isEqualTo(1);
        assertThat(google.calls).singleElement().satisfies(c -> {
            assertThat(c.op()).isEqualTo("UPSERT");
            assertThat(c.eventId()).isEqualTo(eventId);
            assertThat(c.event().startDate()).isEqualTo(today().plusDays(2));
            assertThat(c.event().endDate()).isEqualTo(today().plusDays(4));
        });
        assertThat(rows(id).get(0).get("status")).isEqualTo("SENT");
        assertThat(rows(id).get(0).get("sent_at")).isNotNull();
        assertThat(syncLine(id)).isEqualTo("SYNCED");

        patchJson("/api/v1/bookings/" + id, staff.cookie(), """
                {"roomId":%d,"checkIn":"%s","checkOut":"%s"}""".formatted(room, today().plusDays(2), today().plusDays(5)))
                .andExpect(status().isOk());
        api.postJson("/api/v1/bookings/" + id + "/cancel", staff.cookie(), "{\"reason\":\"No-show\"}").andExpect(status().isOk());
        assertThat(sync.runOnce().sent()).isEqualTo(2);
        assertThat(google.calls).extracting(FakeGoogle.Call::op).containsExactly("UPSERT", "UPSERT", "DELETE");
        assertThat(google.calls).extracting(FakeGoogle.Call::eventId).containsOnly(eventId);
        assertThat(google.calls.get(1).event().endDate()).isEqualTo(today().plusDays(5));
    }

    // ---------- retries every 5 minutes, FAILED after 24 hours, shown to the owner ----------

    @Test
    void aFailingUpdateIsRetriedEvery5MinutesAndMarkedFailedAfter24Hours(CapturedOutput output) throws Exception {
        google.failWith = "HTTP 503";
        long room = api.newRoom(owner, "1000");
        long id = walkIn(room, today().plusDays(2), today().plusDays(3));

        sync.runOnce();
        sync.runOnce(); // not due again yet
        assertThat(rows(id).get(0).get("attempts")).isEqualTo(1);
        assertThat(google.calls).hasSize(1);

        clock.advance(Duration.ofMinutes(5));
        sync.runOnce();
        assertThat(rows(id).get(0).get("attempts")).isEqualTo(2);
        assertThat(rows(id).get(0).get("status")).isEqualTo("PENDING");

        clock.advance(Duration.ofHours(24));
        CalendarSyncService.Result last = sync.runOnce();
        assertThat(last.failed()).isEqualTo(1);
        assertThat(rows(id).get(0).get("status")).isEqualTo("FAILED");
        assertThat(rows(id).get(0).get("last_error")).isEqualTo("HTTP 503");
        assertThat(syncLine(id)).isEqualTo("FAILED");

        clock.advance(Duration.ofHours(1));
        sync.runOnce();
        assertThat(google.calls).hasSize(3); // a FAILED row is not tried again

        api.get("/api/v1/owner/outbox?status=FAILED", owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.bookingId == " + id + ")].reference").value(reference(id)))
                .andExpect(jsonPath("$.items[?(@.bookingId == " + id + ")].lastError").value("HTTP 503"));
        api.get("/api/v1/owner/outbox?status=LOST", owner).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.status").exists());
        api.get("/api/v1/owner/outbox", staff.cookie()).andExpect(status().isForbidden());
        JsonNode calendar = api.json(api.get("/api/v1/owner/dashboard", owner)).get("calendar");
        assertThat(calendar.get("enabled").asBoolean()).isTrue();
        assertThat(calendar.get("failed").asLong()).isGreaterThanOrEqualTo(1);

        assertThat(output.getAll()).contains("ERROR").contains("for booking " + reference(id) + " failed and will not be retried");
    }

    // ---------- order per booking ----------

    @Test
    void updatesOfOneBookingGoOutInOrder() throws Exception {
        long room = api.newRoom(owner, "1000");
        long id = walkIn(room, today().plusDays(2), today().plusDays(3));
        patchJson("/api/v1/bookings/" + id, staff.cookie(), """
                {"roomId":%d,"checkIn":"%s","checkOut":"%s"}""".formatted(room, today().plusDays(2), today().plusDays(4)))
                .andExpect(status().isOk());

        google.failWith = "HTTP 500";
        sync.runOnce();
        assertThat(google.calls).hasSize(1); // the update waits behind the failed create

        google.failWith = null;
        clock.advance(Duration.ofMinutes(5));
        sync.runOnce();
        assertThat(google.calls).hasSize(3);
        assertThat(google.calls.get(1).event().endDate()).isEqualTo(today().plusDays(3));
        assertThat(google.calls.get(2).event().endDate()).isEqualTo(today().plusDays(4));
        assertThat(rows(id)).extracting(r -> r.get("status")).containsOnly("SENT");
    }

    // ---------- sync turned off ----------

    @Test
    void whileSyncIsOffUpdatesWaitAndAreSentOnceItIsOn() throws Exception {
        google.enabled = false;
        long room = api.newRoom(owner, "1000");
        long id = walkIn(room, today().plusDays(2), today().plusDays(3));

        clock.advance(Duration.ofHours(30)); // longer than 24 hours: waiting rows are not given up on
        assertThat(sync.runOnce()).isEqualTo(new CalendarSyncService.Result(0, 0, 0));
        assertThat(google.calls).isEmpty();
        Map<String, Object> row = rows(id).get(0);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("attempts")).isEqualTo(0);
        assertThat(row.get("first_attempted_at")).isNull();
        assertThat(syncLine(id)).isEqualTo("OFF");
        assertThat(api.json(api.get("/api/v1/owner/dashboard", owner)).get("calendar").get("enabled").asBoolean()).isFalse();

        google.enabled = true;
        assertThat(sync.runOnce().sent()).isGreaterThanOrEqualTo(1);
        assertThat(rows(id).get(0).get("status")).isEqualTo("SENT");
    }

    // ---------- helpers ----------

    private String roomNumber(long roomId) {
        return jdbc.queryForObject("SELECT room_number FROM rooms WHERE id = ?", String.class, roomId);
    }

    private JsonNode readJson(Object pgJson) {
        try {
            return mapper.readTree(pgJson.toString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
