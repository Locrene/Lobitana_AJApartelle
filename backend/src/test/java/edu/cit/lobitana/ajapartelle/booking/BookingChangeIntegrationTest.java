package edu.cit.lobitana.ajapartelle.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.support.TestApi;
import edu.cit.lobitana.ajapartelle.support.TestApi.Account;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static edu.cit.lobitana.ajapartelle.support.TestApi.unique;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FR-018: staff change the dates or room of a CONFIRMED booking; the overlap rule is checked again (FR-009),
 * the total is recalculated with the Q17 rate rule, the paid flag follows the new total (FR-028), and the change
 * is audited (NFR-08). Skipped automatically when Docker is not available; it always runs in CI (NFR-26).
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
class BookingChangeIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    TestApi api;
    Cookie owner;
    Account staff;

    @BeforeEach
    void setUp() throws Exception {
        api = new TestApi(mvc, mapper);
        owner = api.owner();
        staff = api.newStaff(owner);
    }

    private ResultActions change(long bookingId, long roomId, LocalDate in, LocalDate out) throws Exception {
        return mvc.perform(patch("/api/v1/bookings/" + bookingId).cookie(staff.cookie()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"roomId\":%d,\"checkIn\":\"%s\",\"checkOut\":\"%s\"}".formatted(roomId, in, out)));
    }

    private long walkIn(long room, LocalDate in, LocalDate out) throws Exception {
        return api.json(api.walkIn(staff.cookie(), room, in, out).andExpect(status().isCreated())).get("id").asLong();
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("SELECT room_id, check_in_date, check_out_date, nightly_rate, total_amount, paid, status "
                + "FROM bookings WHERE id = ?", id);
    }

    private static List<Long> ids(JsonNode availability) {
        List<Long> ids = new ArrayList<>();
        availability.get("rooms").forEach(r -> ids.add(r.get("id").asLong()));
        return ids;
    }

    @Test
    void sameRoomTypeKeepsTheBookingsOwnRateAndTheChangeIsAudited() throws Exception {
        long typeId = api.createRoomType(owner, unique("Std "), "1000");
        long roomA = api.createRoom(owner, unique("A"), typeId);
        long roomA2 = api.createRoom(owner, unique("A"), typeId);
        LocalDate d = today().plusDays(5);
        long id = walkIn(roomA, d, d.plusDays(2)); // 2 x 1000

        // The owner raises the rate afterwards; this booking keeps 1000 (FR-060, Q17).
        api.putJson("/api/v1/owner/room-types/" + typeId, owner, """
                {"name":"%s","capacity":2,"nightlyRate":1500}""".formatted(unique("Std "))).andExpect(status().isOk());

        change(id, roomA, d, d.plusDays(3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkOut").value(d.plusDays(3).toString()))
                .andExpect(jsonPath("$.nightlyRate").value(1000.0))
                .andExpect(jsonPath("$.totalAmount").value(3000.0))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        // Another room of the same type: still the booking's own rate.
        change(id, roomA2, d.plusDays(1), d.plusDays(3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomId").value(roomA2))
                .andExpect(jsonPath("$.totalAmount").value(2000.0));

        var audit = jdbc.queryForList("""
                SELECT changed_by, old_value->>'checkOutDate' AS old_out, new_value->>'checkOutDate' AS new_out,
                       old_value->>'totalAmount' AS old_total, new_value->>'totalAmount' AS new_total,
                       new_value->>'roomId' AS new_room
                FROM audit_log WHERE entity = 'BOOKING' AND entity_id = ? AND action = 'CHANGE' ORDER BY id""", id);
        assertThat(audit).hasSize(2);
        assertThat(((Number) audit.get(0).get("changed_by")).longValue()).isEqualTo(staff.id());
        assertThat(audit.get(0).get("old_out")).isEqualTo(d.plusDays(2).toString());
        assertThat(audit.get(0).get("new_out")).isEqualTo(d.plusDays(3).toString());
        assertThat(audit.get(0).get("old_total")).isEqualTo("2000.00");
        assertThat(audit.get(0).get("new_total")).isEqualTo("3000.00");
        assertThat(audit.get(1).get("new_room")).isEqualTo(String.valueOf(roomA2));

        // The old room is free again for the nights the booking left.
        JsonNode free = api.json(api.get("/api/v1/rooms/availability?checkIn=%s&checkOut=%s".formatted(d, d.plusDays(3)), null));
        assertThat(ids(free)).contains(roomA).doesNotContain(roomA2);
    }

    @Test
    void anotherRoomTypeTakesThatTypesCurrentRate() throws Exception {
        long standard = api.newRoom(owner, "1000");
        long suiteType = api.createRoomType(owner, unique("Suite "), "2500");
        long suite = api.createRoom(owner, unique("S"), suiteType);
        LocalDate d = today().plusDays(8);
        long id = walkIn(standard, d, d.plusDays(2));
        change(id, suite, d, d.plusDays(2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomTypeName").value(org.hamcrest.Matchers.startsWith("Suite ")))
                .andExpect(jsonPath("$.nightlyRate").value(2500.0))
                .andExpect(jsonPath("$.totalAmount").value(5000.0));
    }

    @Test
    void anOverlapIsRefusedAndNothingChanges() throws Exception {
        long room = api.newRoom(owner, "1000");
        LocalDate d = today().plusDays(12);
        long first = walkIn(room, d, d.plusDays(2));
        long second = walkIn(room, d.plusDays(4), d.plusDays(6));
        Map<String, Object> before = row(second);
        change(second, room, d.plusDays(1), d.plusDays(5))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_NOT_AVAILABLE"));
        assertThat(row(second)).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity_id = ? AND action = 'CHANGE'",
                Integer.class, second)).isZero();
        // Moving onto its own nights (overlapping only itself) is fine, and so are back-to-back stays.
        change(second, room, d.plusDays(2), d.plusDays(5)).andExpect(status().isOk());
        change(first, room, d, d.plusDays(2)).andExpect(status().isBadRequest()); // nothing changed
    }

    @Test
    void onlyConfirmedBookingsChangeAndTheSameDateRulesApply() throws Exception {
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();
        LocalDate d = today().plusDays(15);
        long pending = api.json(api.book(guest.cookie(), room, d, d.plusDays(1)).andExpect(status().isCreated())).get("id").asLong();
        change(pending, room, d, d.plusDays(2)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));

        long stay = walkIn(api.newRoom(owner, "1000"), today(), today().plusDays(1));
        long stayRoom = jdbc.queryForObject("SELECT room_id FROM bookings WHERE id = ?", Long.class, stay);
        api.action("/api/v1/bookings/" + stay + "/check-in", staff.cookie()).andExpect(status().isOk());
        change(stay, stayRoom, today(), today().plusDays(2)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));

        long id = walkIn(room, d.plusDays(3), d.plusDays(4));
        change(id, room, today().minusDays(1), d).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DATES"));
        change(id, room, d.plusDays(4), d.plusDays(4)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.checkOut").exists());
        change(id, 999999, d.plusDays(3), d.plusDays(4)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));
        mvc.perform(patch("/api/v1/bookings/" + id).cookie(staff.cookie()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.roomId").exists());
        change(999999, room, d.plusDays(3), d.plusDays(4)).andExpect(status().isNotFound());

        // A deactivated room cannot receive a booking.
        long closedType = jdbc.queryForObject("SELECT room_type_id FROM rooms WHERE id = ?", Long.class, room);
        long closed = api.createRoom(owner, unique("C"), closedType);
        api.putJson("/api/v1/owner/rooms/" + closed, owner, """
                {"roomNumber":"%s","roomTypeId":%d,"active":false}""".formatted(unique("C"), closedType)).andExpect(status().isOk());
        change(id, closed, d.plusDays(3), d.plusDays(4)).andExpect(status().isNotFound());
    }

    @Test
    void aLateArrivalKeepsItsPastCheckInWhenOnlyTheCheckOutChanges() throws Exception {
        long room = api.newRoom(owner, "1000");
        // Confirmed for yesterday to tomorrow (2 nights at 1000), guest has not arrived yet.
        long id = new edu.cit.lobitana.ajapartelle.support.TestBookings(jdbc, "AJ-9905-")
                .insert(room, staff.id(), "CONFIRMED", today().minusDays(1), today().plusDays(1));
        // The owner raised the type's rate meanwhile; the booking keeps its own rate for the added night (Q17).
        long typeId = jdbc.queryForObject("SELECT room_type_id FROM rooms WHERE id = ?", Long.class, room);
        api.putJson("/api/v1/owner/room-types/" + typeId, owner, """
                {"name":"%s","capacity":2,"nightlyRate":1800}""".formatted(unique("Late "))).andExpect(status().isOk());

        change(id, room, today().minusDays(1), today().plusDays(2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkIn").value(today().minusDays(1).toString()))
                .andExpect(jsonPath("$.checkOut").value(today().plusDays(2).toString()))
                .andExpect(jsonPath("$.nights").value(3))
                .andExpect(jsonPath("$.nightlyRate").value(1000.0))
                .andExpect(jsonPath("$.totalAmount").value(3000.0)); // 2000 before + 1 added night at the booking's rate
        assertThat(jdbc.queryForObject("""
                SELECT (old_value->>'totalAmount') || '>' || (new_value->>'totalAmount') FROM audit_log
                WHERE entity_id = ? AND entity = 'BOOKING' AND action = 'CHANGE'""", String.class, id)).isEqualTo("2000.00>3000.00");
        // Moving the check-in to another past date is still refused (FR-003 applies to a new check-in date).
        change(id, room, today().minusDays(2), today().plusDays(2))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.checkIn").exists());
        // The guest can now check in today, within the stay.
        api.action("/api/v1/bookings/" + id + "/check-in", staff.cookie()).andExpect(status().isOk());
    }

    @Test
    void thePaidFlagFollowsTheNewTotal() throws Exception {
        long room = api.newRoom(owner, "1000");
        LocalDate d = today().plusDays(20);
        long id = walkIn(room, d, d.plusDays(2)); // total 2000
        api.postJson("/api/v1/bookings/" + id + "/payments", staff.cookie(), "{\"amount\":2000,\"method\":\"CASH\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.booking.paid").value(true));

        change(id, room, d, d.plusDays(3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(3000.0))
                .andExpect(jsonPath("$.balance").value(1000.0))
                .andExpect(jsonPath("$.paid").value(false));
        assertThat(jdbc.queryForObject("""
                SELECT old_value->>'paid' || '>' || (new_value->>'paid') FROM audit_log
                WHERE entity_id = ? AND action = 'CHANGE' ORDER BY id DESC LIMIT 1""", String.class, id)).isEqualTo("true>false");

        change(id, room, d, d.plusDays(1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(-1000.0))
                .andExpect(jsonPath("$.paid").value(true));
        assertThat(row(id).get("paid")).isEqualTo(true);
    }
}
