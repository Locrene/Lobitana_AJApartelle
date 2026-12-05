package edu.cit.lobitana.ajapartelle.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.booking.service.BookingExpiryJob;
import edu.cit.lobitana.ajapartelle.support.MutableClock;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FR-010: PENDING requests past their expiry become EXPIRED and release the room; the change is audited with
 * changed_by NULL (NFR-08). The business clock is replaced by a settable one, so time can pass on demand; the
 * scheduled run is kept out of the way and the job is called directly. Skipped when Docker is not available.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-that-is-definitely-longer-than-32-bytes",
        "app.jwt.expiration-minutes=480",
        "app.owner.email=owner@test.local",
        "app.owner.password=OwnerPass123",
        "app.owner.full-name=Test Owner",
        "app.owner.mobile=09170000000",
        "app.booking.expiry-initial-delay=PT1H"
})
@AutoConfigureMockMvc
class BookingExpiryIntegrationTest {
    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @TestConfiguration
    static class SettableClock {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now(), MANILA);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired MutableClock clock;
    @Autowired BookingExpiryJob job;

    TestApi api;
    Cookie owner;
    Account staff;
    Account guest;

    @BeforeEach
    void setUp() throws Exception {
        clock.set(Instant.now());
        api = new TestApi(mvc, mapper);
        owner = api.owner();
        staff = api.newStaff(owner);
        guest = api.newGuest();
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private JsonNode request(long room, LocalDate in, LocalDate out) throws Exception {
        return api.json(api.book(guest.cookie(), room, in, out).andExpect(status().isCreated()));
    }

    private String dbStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id);
    }

    private List<Long> pendingOnToday() throws Exception {
        JsonNode t = api.json(api.get("/api/v1/staff/today", staff.cookie()).andExpect(status().isOk()));
        List<Long> ids = new ArrayList<>();
        t.get("pending").get("items").forEach(i -> ids.add(i.get("id").asLong()));
        return ids;
    }

    @Test
    void theJobExpiresOnlyRequestsPastTheirExpiryAndReleasesTheRoom() throws Exception {
        long roomA = api.newRoom(owner, "1000");
        long roomB = api.newRoom(owner, "1000");
        long roomC = api.newRoom(owner, "1000");
        LocalDate tomorrow = today().plusDays(1);

        // A: check-in tomorrow → expires at the start of tomorrow (FR-008). B: later check-in → expires in 24 hours.
        JsonNode a = request(roomA, tomorrow, tomorrow.plusDays(1));
        JsonNode b = request(roomB, today().plusDays(5), today().plusDays(6));
        long c = request(roomC, tomorrow, tomorrow.plusDays(1)).get("id").asLong();
        api.action("/api/v1/bookings/" + c + "/confirm", staff.cookie()).andExpect(status().isOk());
        OffsetDateTime aExpires = OffsetDateTime.parse(a.get("expiresAt").asText());
        OffsetDateTime bExpires = OffsetDateTime.parse(b.get("expiresAt").asText());
        assertThat(aExpires.toInstant()).isEqualTo(tomorrow.atStartOfDay(MANILA).toInstant());
        assertThat(bExpires).isAfter(aExpires);

        // Before the expiry time nothing changes.
        job.run();
        assertThat(dbStatus(a.get("id").asLong())).isEqualTo("PENDING");

        clock.set(aExpires.toInstant().plus(Duration.ofMinutes(1)));
        job.run();
        long aId = a.get("id").asLong();
        assertThat(dbStatus(aId)).isEqualTo("EXPIRED");
        assertThat(dbStatus(b.get("id").asLong())).isEqualTo("PENDING");
        assertThat(dbStatus(c)).isEqualTo("CONFIRMED"); // only PENDING requests expire

        Map<String, Object> audit = jdbc.queryForMap("""
                SELECT changed_by, changed_at, old_value->>'status' AS old_status, new_value->>'status' AS new_status
                FROM audit_log WHERE entity = 'BOOKING' AND entity_id = ? AND action = 'EXPIRE'""", aId);
        assertThat(audit.get("changed_by")).isNull(); // the system made the change
        assertThat(audit.get("old_status")).isEqualTo("PENDING");
        assertThat(audit.get("new_status")).isEqualTo("EXPIRED");

        // The room is free again for those dates (FR-002, FR-009), and the request left the Today list.
        JsonNode free = api.json(api.get("/api/v1/rooms/availability?checkIn=%s&checkOut=%s"
                .formatted(tomorrow, tomorrow.plusDays(1)), null).andExpect(status().isOk()));
        List<Long> freeIds = new ArrayList<>();
        free.get("rooms").forEach(r -> freeIds.add(r.get("id").asLong()));
        assertThat(freeIds).contains(roomA).doesNotContain(roomC);
        assertThat(pendingOnToday()).doesNotContain(aId).contains(b.get("id").asLong());
        api.get("/api/v1/bookings/mine", guest.cookie())
                .andExpect(jsonPath("$.items[?(@.id == " + aId + ")].status").value("EXPIRED"))
                .andExpect(jsonPath("$.items[?(@.id == " + aId + ")].canCancel").value(false));

        // Running again changes nothing that is already expired.
        job.run();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity_id = ? AND action = 'EXPIRE'",
                Integer.class, aId)).isEqualTo(1);

        clock.set(bExpires.toInstant().plusSeconds(1));
        job.run();
        assertThat(dbStatus(b.get("id").asLong())).isEqualTo("EXPIRED");
    }

    @Test
    void aRequestPastItsExpiryCannotBeConfirmedEvenBeforeTheJobRuns() throws Exception {
        long room = api.newRoom(owner, "1000");
        JsonNode d = request(room, today().plusDays(3), today().plusDays(4));
        long id = d.get("id").asLong();
        OffsetDateTime expires = OffsetDateTime.parse(d.get("expiresAt").asText());

        clock.set(expires.toInstant().plusSeconds(1));
        api.action("/api/v1/bookings/" + id + "/confirm", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_EXPIRED"));
        assertThat(pendingOnToday()).doesNotContain(id);

        job.run();
        assertThat(dbStatus(id)).isEqualTo("EXPIRED");
        api.action("/api/v1/bookings/" + id + "/confirm", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
    }

    @Test
    void aRequestConfirmedBeforeItsExpiryIsNotExpiredLater() throws Exception {
        long room = api.newRoom(owner, "1000");
        JsonNode e = request(room, today().plusDays(3), today().plusDays(4));
        long id = e.get("id").asLong();
        OffsetDateTime expires = OffsetDateTime.parse(e.get("expiresAt").asText());

        clock.set(expires.toInstant().minus(Duration.ofMinutes(1)));
        api.action("/api/v1/bookings/" + id + "/confirm", staff.cookie()).andExpect(status().isOk());
        clock.set(expires.toInstant().plus(Duration.ofHours(1)));
        job.run();
        assertThat(dbStatus(id)).isEqualTo("CONFIRMED");
    }
}
