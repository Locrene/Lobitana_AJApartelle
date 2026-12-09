package edu.cit.lobitana.ajapartelle.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.support.TestApi;
import edu.cit.lobitana.ajapartelle.support.TestApi.Account;
import edu.cit.lobitana.ajapartelle.support.TestBookings;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Slice B2, the front-desk workflow, against a real PostgreSQL 16 database: the Today screen (FR-014, FR-021),
 * confirm and decline (FR-015, FR-016), walk-in and phone bookings (FR-017), staff cancellation (FR-019),
 * check-in and check-out with the unpaid-balance warning (FR-022 to FR-024), room status (FR-025),
 * the staff booking list and the audit trail (NFR-08). The expiry job is kept out of the way here
 * (it has its own fixed-clock test). Skipped automatically when Docker is not available; always runs in CI.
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
class StaffWorkflowIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    TestApi api;
    TestBookings data;
    Cookie owner;
    Account staff;

    @BeforeEach
    void setUp() throws Exception {
        api = new TestApi(mvc, mapper);
        data = new TestBookings(jdbc, "AJ-9902-");
        owner = api.owner();
        staff = api.newStaff(owner);
    }

    private long request(Account guest, long room, LocalDate in, LocalDate out) throws Exception {
        return api.json(api.book(guest.cookie(), room, in, out).andExpect(status().isCreated())).get("id").asLong();
    }

    private long walkIn(long room, LocalDate in, LocalDate out) throws Exception {
        return api.json(api.walkIn(staff.cookie(), room, in, out).andExpect(status().isCreated())).get("id").asLong();
    }

    private Map<String, Object> lastAudit(long bookingId) {
        return jdbc.queryForMap("""
                SELECT action, changed_by, old_value->>'status' AS old_status, new_value->>'status' AS new_status, new_value
                FROM audit_log WHERE entity = 'BOOKING' AND entity_id = ? ORDER BY id DESC LIMIT 1""", bookingId);
    }

    private static List<Long> ids(JsonNode section) {
        List<Long> ids = new ArrayList<>();
        section.get("items").forEach(i -> ids.add(i.get("id").asLong()));
        return ids;
    }

    private static JsonNode item(JsonNode section, long id) {
        for (JsonNode i : section.get("items")) if (i.get("id").asLong() == id) return i;
        throw new AssertionError("booking " + id + " not in " + section);
    }

    // ---------- confirm and decline (FR-015, FR-016) ----------

    @Test
    void confirmIsOneActionAndRecordsStaffAndTime() throws Exception {
        long room = api.newRoom(owner, "1000");
        long id = request(api.newGuest(), room, today().plusDays(3), today().plusDays(5));
        OffsetDateTime before = OffsetDateTime.now().minusSeconds(5);

        JsonNode b = api.json(api.action("/api/v1/bookings/" + id + "/confirm", staff.cookie())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED")));
        assertThat(OffsetDateTime.parse(b.get("confirmedAt").asText())).isAfter(before);
        assertThat(jdbc.queryForObject("SELECT confirmed_by FROM bookings WHERE id = ?", Long.class, id)).isEqualTo(staff.id());
        var audit = lastAudit(id);
        assertThat(audit.get("action")).isEqualTo("CONFIRM");
        assertThat(((Number) audit.get("changed_by")).longValue()).isEqualTo(staff.id());
        assertThat(audit.get("old_status")).isEqualTo("PENDING");
        assertThat(audit.get("new_status")).isEqualTo("CONFIRMED");

        api.action("/api/v1/bookings/" + id + "/confirm", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        api.action("/api/v1/bookings/" + id + "/decline", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        api.action("/api/v1/bookings/999999/confirm", staff.cookie()).andExpect(status().isNotFound());
    }

    @Test
    void declineTakesAnOptionalReasonAndReleasesTheRoom() throws Exception {
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();
        LocalDate in = today().plusDays(6);
        long withReason = request(guest, room, in, in.plusDays(1));
        api.postJson("/api/v1/bookings/" + withReason + "/decline", staff.cookie(), "{\"reason\":\" Room under repair \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.statusReason").value("Room under repair"));
        assertThat(lastAudit(withReason).get("action")).isEqualTo("DECLINE");

        // The dates are free again, and a decline without any body works too (owner can do staff tasks).
        long noReason = request(guest, room, in, in.plusDays(1));
        api.action("/api/v1/bookings/" + noReason + "/decline", owner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.statusReason").doesNotExist());
        api.postJson("/api/v1/bookings/" + noReason + "/decline", staff.cookie(), "{\"reason\":\"%s\"}".formatted("x".repeat(251)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anExpiredRequestCannotBeConfirmedAndLeavesTheTodayList() throws Exception {
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();
        long expired = data.insert(room, guest.id(), guest.id(), "PENDING", today().plusDays(2), today().plusDays(3),
                OffsetDateTime.now().minusMinutes(1));
        api.action("/api/v1/bookings/" + expired + "/confirm", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_EXPIRED"));
        assertThat(data.status(expired)).isEqualTo("PENDING"); // the expiry job will mark it EXPIRED (FR-010)
        JsonNode today = api.json(api.get("/api/v1/staff/today", staff.cookie()).andExpect(status().isOk()));
        assertThat(ids(today.get("pending"))).doesNotContain(expired);
        api.get("/api/v1/bookings/" + expired, staff.cookie())
                .andExpect(jsonPath("$.actions.confirm").value(false))
                .andExpect(jsonPath("$.actions.decline").value(true));
    }

    // ---------- walk-in and phone bookings (FR-017) ----------

    @Test
    void walkInIsSavedConfirmedOnOneFormWithTheSameRules() throws Exception {
        long room = api.newRoom(owner, "1200");
        JsonNode b = api.json(api.walkIn(staff.cookie(), room, today(), today().plusDays(2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.source").value("WALK_IN"))
                .andExpect(jsonPath("$.onlineGuest").value(false))
                .andExpect(jsonPath("$.totalAmount").value(2400.0))
                .andExpect(jsonPath("$.reference").value(org.hamcrest.Matchers.matchesPattern("AJ-\\d{4}-\\d{4}"))));
        long id = b.get("id").asLong();
        var row = jdbc.queryForMap("SELECT guest_user_id, created_by, confirmed_by, expires_at FROM bookings WHERE id = ?", id);
        assertThat(row.get("guest_user_id")).isNull();
        assertThat(((Number) row.get("created_by")).longValue()).isEqualTo(staff.id());
        assertThat(((Number) row.get("confirmed_by")).longValue()).isEqualTo(staff.id());
        assertThat(row.get("expires_at")).isNull();
        var audit = lastAudit(id);
        assertThat(audit.get("action")).isEqualTo("CREATE");
        assertThat(((Number) audit.get("changed_by")).longValue()).isEqualTo(staff.id());

        // Same overlap rule (FR-009), same date rules (FR-003), source must be walk-in or phone.
        api.walkIn(staff.cookie(), room, today().plusDays(1), today().plusDays(3))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_NOT_AVAILABLE"));
        api.walkIn(staff.cookie(), room, today().minusDays(1), today().plusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DATES"));
        api.postJson("/api/v1/bookings/walk-in", staff.cookie(), """
                {"source":"ONLINE","roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"Juan Dela Cruz","guestMobile":"09181234567"}"""
                .formatted(room, today().plusDays(10), today().plusDays(11)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.source").exists());
        api.postJson("/api/v1/bookings/walk-in", staff.cookie(), """
                {"source":"PHONE","roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"J","guestMobile":"0918"}"""
                .formatted(room, today().plusDays(10), today().plusDays(11)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.guestName").exists())
                .andExpect(jsonPath("$.fieldErrors.guestMobile").exists());
        api.postJson("/api/v1/bookings/walk-in", owner, """
                {"source":"PHONE","roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"Ana Reyes","guestMobile":"09191234567"}"""
                .formatted(room, today().plusDays(10), today().plusDays(11)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("PHONE"));
        api.walkIn(staff.cookie(), 999999, today().plusDays(20), today().plusDays(21))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ROOM_NOT_FOUND"));
    }

    // ---------- staff cancellation (FR-019, Q3) ----------

    @Test
    void staffCancelNeedsAReasonAndWorksOnAnyDate() throws Exception {
        long room = api.newRoom(owner, "1000");
        long startsToday = walkIn(room, today(), today().plusDays(1));
        api.action("/api/v1/bookings/" + startsToday + "/cancel", staff.cookie())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());
        api.postJson("/api/v1/bookings/" + startsToday + "/cancel", staff.cookie(), "{\"reason\":\"   \"}")
                .andExpect(status().isBadRequest());
        // A guest may not cancel on the check-in date, but staff may (no-shows).
        api.postJson("/api/v1/bookings/" + startsToday + "/cancel", staff.cookie(), "{\"reason\":\"Guest did not arrive\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.statusReason").value("Guest did not arrive"));
        assertThat(jdbc.queryForObject("SELECT cancelled_by FROM bookings WHERE id = ?", Long.class, startsToday))
                .isEqualTo(staff.id());
        assertThat(lastAudit(startsToday).get("action")).isEqualTo("CANCEL");

        // A pending online request can be cancelled by the owner too.
        long pending = request(api.newGuest(), room, today().plusDays(4), today().plusDays(5));
        api.postJson("/api/v1/bookings/" + pending + "/cancel", owner, "{\"reason\":\"Guest called to cancel\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Checked-in stays are not cancelled; they are checked out.
        long inHouse = walkIn(room, today(), today().plusDays(2));
        api.action("/api/v1/bookings/" + inHouse + "/check-in", staff.cookie()).andExpect(status().isOk());
        api.postJson("/api/v1/bookings/" + inHouse + "/cancel", staff.cookie(), "{\"reason\":\"test\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
    }

    // ---------- check-in (FR-022, Q6) ----------

    @Test
    void checkInFollowsTheStayWindowAndOccupiesTheRoom() throws Exception {
        long room = api.newRoom(owner, "1000");
        long future = walkIn(room, today().plusDays(5), today().plusDays(6));
        api.action("/api/v1/bookings/" + future + "/check-in", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_CHECK_IN_DAY"));

        long pending = request(api.newGuest(), room, today().plusDays(8), today().plusDays(9));
        api.action("/api/v1/bookings/" + pending + "/check-in", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));

        long ended = data.insert(room, staff.id(), "CONFIRMED", today().minusDays(4), today().minusDays(2));
        api.action("/api/v1/bookings/" + ended + "/check-in", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_CHECK_IN_DAY"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("no-show")));

        long late = data.insert(room, staff.id(), "CONFIRMED", today().minusDays(1), today().plusDays(1));
        JsonNode b = api.json(api.action("/api/v1/bookings/" + late + "/check-in", staff.cookie())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_IN"))
                .andExpect(jsonPath("$.roomStatus").value("OCCUPIED")));
        assertThat(b.get("checkedInAt").isNull()).isFalse();
        assertThat(data.roomStatus(room)).isEqualTo("OCCUPIED");
        assertThat(lastAudit(late).get("action")).isEqualTo("CHECK_IN");
        api.action("/api/v1/bookings/" + late + "/check-in", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
    }

    @Test
    void checkInIsRefusedWhileAnotherGuestIsStillInTheRoom() throws Exception {
        long room = api.newRoom(owner, "1000");
        long overstay = data.insert(room, staff.id(), "CHECKED_IN", today().minusDays(3), today());
        long arriving = walkIn(room, today(), today().plusDays(2));
        api.action("/api/v1/bookings/" + arriving + "/check-in", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_STILL_OCCUPIED"));
        api.postJson("/api/v1/bookings/" + overstay + "/check-out", staff.cookie(), "{\"confirmUnpaid\":true}")
                .andExpect(status().isOk());
        api.action("/api/v1/bookings/" + arriving + "/check-in", staff.cookie()).andExpect(status().isOk());
    }

    // ---------- check-out with the unpaid-balance warning (FR-023, FR-024) ----------

    @Test
    void checkOutWarnsAboutAnUnpaidBalanceThenFreesTheRoomForCleaning() throws Exception {
        long room = api.newRoom(owner, "1500");
        long id = walkIn(room, today(), today().plusDays(2));
        api.action("/api/v1/bookings/" + id + "/check-out", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        api.action("/api/v1/bookings/" + id + "/check-in", staff.cookie()).andExpect(status().isOk());

        // No payment recorded yet: the whole total is unpaid, so check-out stops with a warning and changes nothing.
        api.action("/api/v1/bookings/" + id + "/check-out", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UNPAID_BALANCE"))
                .andExpect(jsonPath("$.details.balance").value(3000.0))
                .andExpect(jsonPath("$.details.totalAmount").value(3000.0))
                .andExpect(jsonPath("$.details.amountPaid").value(0.0))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("PHP 3,000.00")));
        api.postJson("/api/v1/bookings/" + id + "/check-out", staff.cookie(), "{\"confirmUnpaid\":false}")
                .andExpect(status().isConflict());
        assertThat(data.status(id)).isEqualTo("CHECKED_IN");
        assertThat(data.roomStatus(room)).isEqualTo("OCCUPIED");

        // Staff confirm and continue.
        api.postJson("/api/v1/bookings/" + id + "/check-out", staff.cookie(), "{\"confirmUnpaid\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_OUT"))
                .andExpect(jsonPath("$.roomStatus").value("CLEANING"));
        assertThat(data.roomStatus(room)).isEqualTo("CLEANING");
        var audit = jdbc.queryForMap("""
                SELECT action, new_value->>'checkedOutWithUnpaidBalance' AS unpaid FROM audit_log
                WHERE entity = 'BOOKING' AND entity_id = ? ORDER BY id DESC LIMIT 1""", id);
        assertThat(audit.get("action")).isEqualTo("CHECK_OUT");
        assertThat(audit.get("unpaid")).isEqualTo("3000.00");
        api.postJson("/api/v1/bookings/" + id + "/check-out", staff.cookie(), "{\"confirmUnpaid\":true}")
                .andExpect(status().isConflict());

        // The nights are free again for a new booking (CHECKED_OUT does not block, FR-009).
        walkIn(room, today(), today().plusDays(1));
    }

    // ---------- room status (FR-025, Q7) ----------

    @Test
    void roomStatusIsSetInOneActionAndTheRoomListShowsTheGuest() throws Exception {
        long room = api.newRoom(owner, "1000");
        patchJson("/api/v1/rooms/" + room + "/status", staff.cookie(), "{\"status\":\"CLEANING\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLEANING"));
        assertThat(data.roomStatus(room)).isEqualTo("CLEANING");
        patchJson("/api/v1/rooms/" + room + "/status", owner, "{\"status\":\"AVAILABLE\"}")
                .andExpect(status().isOk());
        patchJson("/api/v1/rooms/" + room + "/status", staff.cookie(), "{\"status\":\"DIRTY\"}")
                .andExpect(status().isBadRequest());
        patchJson("/api/v1/rooms/" + room + "/status", staff.cookie(), "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.status").exists());
        patchJson("/api/v1/rooms/999999/status", staff.cookie(), "{\"status\":\"CLEANING\"}")
                .andExpect(status().isNotFound());

        long id = walkIn(room, today(), today().plusDays(1));
        api.action("/api/v1/bookings/" + id + "/check-in", staff.cookie()).andExpect(status().isOk());
        JsonNode rooms = api.json(api.get("/api/v1/staff/rooms", staff.cookie()).andExpect(status().isOk()));
        JsonNode mine = null;
        for (JsonNode r : rooms) if (r.get("id").asLong() == room) mine = r;
        assertThat(mine.get("status").asText()).isEqualTo("OCCUPIED");
        assertThat(mine.get("currentGuest").get("bookingId").asLong()).isEqualTo(id);
        // The front desk may still set any status (Q7); the page asks first when a guest is in the room.
        patchJson("/api/v1/rooms/" + room + "/status", staff.cookie(), "{\"status\":\"AVAILABLE\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentGuest.bookingId").value(id));
    }

    // ---------- Today screen (FR-014, FR-021, Q4) ----------

    @Test
    void todayShowsFourSectionsWithCountsAndThePendingOldestFirst() throws Exception {
        JsonNode before = api.json(api.get("/api/v1/staff/today", staff.cookie()).andExpect(status().isOk()));
        Account guest = api.newGuest();
        LocalDate d = today();

        long olderRequest = request(guest, api.newRoom(owner, "1000"), d.plusDays(2), d.plusDays(3));
        long newerRequest = request(guest, api.newRoom(owner, "1000"), d.plusDays(2), d.plusDays(3));
        long expiredRequest = data.insert(api.newRoom(owner, "1000"), guest.id(), guest.id(), "PENDING",
                d.plusDays(2), d.plusDays(3), OffsetDateTime.now().minusMinutes(5));
        long arrival = walkIn(api.newRoom(owner, "1000"), d, d.plusDays(2));
        long lateArrival = data.insert(api.newRoom(owner, "1000"), staff.id(), "CONFIRMED", d.minusDays(1), d.plusDays(1));
        long future = walkIn(api.newRoom(owner, "1000"), d.plusDays(1), d.plusDays(2));
        long inHouse = data.insert(api.newRoom(owner, "1000"), staff.id(), "CHECKED_IN", d.minusDays(1), d.plusDays(2));
        long leavingToday = data.insert(api.newRoom(owner, "1000"), staff.id(), "CHECKED_IN", d.minusDays(2), d);
        long overdue = data.insert(api.newRoom(owner, "1000"), staff.id(), "CHECKED_IN", d.minusDays(3), d.minusDays(1));

        JsonNode t = api.json(api.get("/api/v1/staff/today", staff.cookie()).andExpect(status().isOk()));
        assertThat(t.get("date").asText()).isEqualTo(d.toString());
        for (String s : List.of("pending", "arrivals", "inHouse", "departures")) {
            assertThat(t.get(s).get("count").asInt()).as(s).isEqualTo(t.get(s).get("items").size());
        }
        assertThat(t.get("pending").get("count").asInt() - before.get("pending").get("count").asInt()).isEqualTo(2);
        assertThat(t.get("arrivals").get("count").asInt() - before.get("arrivals").get("count").asInt()).isEqualTo(2);
        assertThat(t.get("inHouse").get("count").asInt() - before.get("inHouse").get("count").asInt()).isEqualTo(1);
        assertThat(t.get("departures").get("count").asInt() - before.get("departures").get("count").asInt()).isEqualTo(2);

        List<Long> pending = ids(t.get("pending"));
        assertThat(pending).contains(olderRequest, newerRequest).doesNotContain(expiredRequest);
        assertThat(pending.indexOf(olderRequest)).isLessThan(pending.indexOf(newerRequest)); // oldest first (FR-014)
        JsonNode req = item(t.get("pending"), olderRequest);
        assertThat(req.get("guestName").asText()).isEqualTo("Maria Santos");
        assertThat(req.get("roomNumber").asText()).isNotBlank();
        assertThat(req.get("expiresAt").asText()).isNotBlank(); // the page shows the time left
        assertThat(ids(t.get("arrivals"))).contains(arrival, lateArrival).doesNotContain(future);
        assertThat(item(t.get("arrivals"), lateArrival).get("lateArrival").asBoolean()).isTrue();
        assertThat(item(t.get("arrivals"), arrival).get("lateArrival").asBoolean()).isFalse();
        assertThat(item(t.get("arrivals"), arrival).get("actions").get("checkIn").asBoolean()).isTrue();
        assertThat(ids(t.get("inHouse"))).contains(inHouse).doesNotContain(leavingToday, overdue);
        assertThat(ids(t.get("departures"))).contains(leavingToday, overdue);
        assertThat(item(t.get("departures"), overdue).get("overdueDeparture").asBoolean()).isTrue();
        assertThat(item(t.get("departures"), leavingToday).get("overdueDeparture").asBoolean()).isFalse();
    }

    // ---------- staff booking list and detail ----------

    @Test
    void staffBookingListFiltersByStatusAndDatesUpcomingFirst() throws Exception {
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();
        LocalDate d = today();
        long later = walkIn(room, d.plusDays(30), d.plusDays(31));
        long sooner = request(guest, room, d.plusDays(20), d.plusDays(21));
        long cancelled = walkIn(room, d.plusDays(40), d.plusDays(41));
        api.postJson("/api/v1/bookings/" + cancelled + "/cancel", staff.cookie(), "{\"reason\":\"Changed plans\"}")
                .andExpect(status().isOk());

        JsonNode all = api.json(api.get("/api/v1/staff/bookings?size=100", staff.cookie()).andExpect(status().isOk()));
        List<Long> ids = new ArrayList<>();
        all.get("items").forEach(b -> {
            ids.add(b.get("id").asLong());
            assertThat(b.get("status").asText()).isIn("PENDING", "CONFIRMED");
        });
        assertThat(ids).contains(sooner, later).doesNotContain(cancelled);
        assertThat(ids.indexOf(sooner)).isLessThan(ids.indexOf(later)); // upcoming first

        api.get("/api/v1/staff/bookings?status=CANCELLED&size=100", staff.cookie())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + cancelled + ")]").exists())
                .andExpect(jsonPath("$.items[?(@.status != 'CANCELLED')]").isEmpty());
        api.get("/api/v1/staff/bookings?from=%s&to=%s&size=100".formatted(d.plusDays(25), d.plusDays(35)), staff.cookie())
                .andExpect(jsonPath("$.items[?(@.id == " + later + ")]").exists())
                .andExpect(jsonPath("$.items[?(@.id == " + sooner + ")]").isEmpty());
        api.get("/api/v1/staff/bookings?from=%s&to=%s".formatted(d.plusDays(5), d.plusDays(1)), staff.cookie())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.to").exists());
        api.get("/api/v1/staff/bookings?status=LOST", staff.cookie()).andExpect(status().isBadRequest());

        api.get("/api/v1/bookings/" + sooner, staff.cookie())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").exists())
                .andExpect(jsonPath("$.guestMobile").value("09171234567"))
                .andExpect(jsonPath("$.onlineGuest").value(true))
                .andExpect(jsonPath("$.balance").value(1000.0))
                .andExpect(jsonPath("$.actions.confirm").value(true))
                .andExpect(jsonPath("$.actions.decline").value(true))
                .andExpect(jsonPath("$.actions.cancel").value(true))
                .andExpect(jsonPath("$.actions.checkIn").value(false))
                .andExpect(jsonPath("$.actions.checkOut").value(false));
        api.get("/api/v1/bookings/999999", staff.cookie())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_FOUND"));
    }

    @Test
    void guestCancellationStillFollowsTheGuestRules() throws Exception {
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();
        long id = request(guest, room, today().plusDays(2), today().plusDays(3));
        // A guest needs no reason (FR-012) and cannot cancel someone else's booking, even by guessing ids.
        api.action("/api/v1/bookings/" + id + "/cancel", api.newGuest().cookie()).andExpect(status().isNotFound());
        api.action("/api/v1/bookings/" + id + "/cancel", guest.cookie())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.canCancel").value(false));
    }

    /** PATCH helper lives here to keep TestApi small. */
    private org.springframework.test.web.servlet.ResultActions patchJson(String path, Cookie cookie, String body) throws Exception {
        return mvc.perform(patch(path).cookie(cookie).contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body));
    }
}
