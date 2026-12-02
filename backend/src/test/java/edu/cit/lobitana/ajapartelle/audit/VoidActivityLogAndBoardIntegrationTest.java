package edu.cit.lobitana.ajapartelle.audit;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static edu.cit.lobitana.ajapartelle.support.TestApi.unique;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tier 2 against a real PostgreSQL 16 database: the owner voids a payment (FR-029), the activity log (FR-038) and
 * the room status board data (FR-026). Skipped automatically when Docker is not available; it always runs in CI.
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
class VoidActivityLogAndBoardIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    TestApi api;
    Cookie owner;
    long ownerId;
    Account staff;

    @BeforeEach
    void setUp() throws Exception {
        api = new TestApi(mvc, mapper);
        owner = api.owner();
        ownerId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'owner@test.local'", Long.class);
        staff = api.newStaff(owner);
    }

    private long walkIn(long room, int fromToday, int nights) throws Exception {
        return api.json(api.walkIn(staff.cookie(), room, today().plusDays(fromToday), today().plusDays(fromToday + nights))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private long pay(long bookingId, String amount) throws Exception {
        return api.json(api.postJson("/api/v1/bookings/" + bookingId + "/payments", staff.cookie(),
                "{\"amount\":%s,\"method\":\"CASH\"}".formatted(amount)).andExpect(status().isCreated())).get("payment").get("id").asLong();
    }

    private ResultActions voidPayment(Cookie who, long paymentId, String body) throws Exception {
        return api.postJson("/api/v1/owner/payments/" + paymentId + "/void", who, body);
    }

    private BigDecimal todayIncome() throws Exception {
        return api.json(api.get("/api/v1/owner/dashboard", owner)).get("today").get("todayIncome").decimalValue();
    }

    // ---------- FR-029 ----------

    @Test
    void theOwnerVoidsAPaymentWithAReasonAndItLeavesEveryTotal() throws Exception {
        long id = walkIn(api.newRoom(owner, "1000"), 3, 2); // total 2000
        long paymentId = pay(id, "2000");
        BigDecimal incomeBefore = todayIncome();

        JsonNode res = api.json(voidPayment(owner, paymentId, "{\"reason\":\"  Recorded on the wrong booking  \"}")
                .andExpect(status().isOk()));
        assertThat(res.get("payment").get("voided").asBoolean()).isTrue();
        assertThat(res.get("payment").get("voidReason").asText()).isEqualTo("Recorded on the wrong booking");
        assertThat(res.get("payment").get("voidedBy").asLong()).isEqualTo(ownerId);
        assertThat(res.get("booking").get("amountPaid").decimalValue()).isEqualByComparingTo("0");
        assertThat(res.get("booking").get("balance").decimalValue()).isEqualByComparingTo("2000");
        assertThat(res.get("booking").get("paid").asBoolean()).isFalse();

        // Still stored and listed (never deleted), but out of today's income (FR-035) and the booking's amount paid.
        api.get("/api/v1/bookings/" + id + "/payments", staff.cookie())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].voided").value(true));
        assertThat(todayIncome()).isEqualByComparingTo(incomeBefore.subtract(new BigDecimal("2000")));
        assertThat(jdbc.queryForObject("SELECT paid FROM bookings WHERE id = ?", Boolean.class, id)).isFalse();

        // Audit (NFR-08): the void on the payment, and the booking's paid flag change.
        var voidRow = jdbc.queryForMap("""
                SELECT changed_by, old_value->>'voidedAt' AS old_voided, new_value->>'voidReason' AS reason
                FROM audit_log WHERE entity = 'PAYMENT' AND entity_id = ? AND action = 'VOID'""", paymentId);
        assertThat(((Number) voidRow.get("changed_by")).longValue()).isEqualTo(ownerId);
        assertThat(voidRow.get("old_voided")).isNull();
        assertThat(voidRow.get("reason")).isEqualTo("Recorded on the wrong booking");
        assertThat(jdbc.queryForObject("""
                SELECT (old_value->>'paid') || '>' || (new_value->>'paid') FROM audit_log
                WHERE entity = 'BOOKING' AND entity_id = ? AND action = 'PAID' ORDER BY id DESC LIMIT 1""", String.class, id))
                .isEqualTo("true>false");

        // A repeat is refused (parked question 7), and nothing changes.
        voidPayment(owner, paymentId, "{\"reason\":\"Again\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_VOIDED"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity = 'PAYMENT' AND entity_id = ? AND action = 'VOID'",
                Integer.class, paymentId)).isEqualTo(1);
    }

    @Test
    void aVoidNeedsAReasonAndOnlyTheOwnerMayVoid() throws Exception {
        long id = walkIn(api.newRoom(owner, "1000"), 5, 1);
        long paymentId = pay(id, "1000");
        voidPayment(owner, paymentId, "{\"reason\":\"   \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());
        voidPayment(owner, paymentId, "{}").andExpect(status().isBadRequest());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/owner/payments/" + paymentId + "/void").cookie(owner))
                .andExpect(status().isBadRequest());
        voidPayment(owner, paymentId, "{\"reason\":\"%s\"}".formatted("x".repeat(251))).andExpect(status().isBadRequest());
        voidPayment(staff.cookie(), paymentId, "{\"reason\":\"Staff try\"}").andExpect(status().isForbidden());
        voidPayment(api.newGuest().cookie(), paymentId, "{\"reason\":\"Guest try\"}").andExpect(status().isForbidden());
        voidPayment(owner, 999999, "{\"reason\":\"Missing\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
        assertThat(jdbc.queryForObject("SELECT voided_at IS NULL FROM payments WHERE id = ?", Boolean.class, paymentId)).isTrue();
    }

    @Test
    void voidingAPartOfAnOverpaymentKeepsTheBookingPaid() throws Exception {
        long id = walkIn(api.newRoom(owner, "1000"), 7, 2); // total 2000
        pay(id, "2000");
        long extra = pay(id, "500");
        voidPayment(owner, extra, "{\"reason\":\"Change given back\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.amountPaid").value(2000.0))
                .andExpect(jsonPath("$.booking.paid").value(true));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity = 'BOOKING' AND entity_id = ? AND action = 'PAID'",
                Integer.class, id)).isEqualTo(1); // only the first flip to paid
    }

    // ---------- FR-038 ----------

    @Test
    void theActivityLogListsChangesWithWhoAndWhenAndFiltersByDateAndUser() throws Exception {
        long id = walkIn(api.newRoom(owner, "1000"), 0, 1);
        api.action("/api/v1/bookings/" + id + "/check-in", staff.cookie()).andExpect(status().isOk());
        long paymentId = pay(id, "1000");
        api.postJson("/api/v1/expenses", owner, "{\"categoryId\":1,\"amount\":80,\"description\":\"Light bulb\"}")
                .andExpect(status().isCreated());
        // A system change (FR-010) and an old entry from 40 days ago.
        jdbc.update("INSERT INTO audit_log (entity, entity_id, action, changed_by, changed_at, new_value) "
                + "VALUES ('BOOKING', ?, 'EXPIRE', NULL, NOW(), '{\"status\":\"EXPIRED\"}'::jsonb)", id);
        jdbc.update("INSERT INTO audit_log (entity, entity_id, action, changed_by, changed_at, new_value) "
                + "VALUES ('EXPENSE', 1, 'CREATE', ?, NOW() - INTERVAL '40 days', '{\"amount\":\"1.00\"}'::jsonb)", staff.id());

        JsonNode page = api.json(api.get("/api/v1/owner/audit?from=%s&to=%s&size=200".formatted(today(), today()), owner)
                .andExpect(status().isOk()));
        List<String> actions = new ArrayList<>();
        page.get("items").forEach(i -> actions.add(i.get("entity").asText() + " " + i.get("action").asText()));
        assertThat(actions).contains("BOOKING CREATE", "BOOKING CHECK_IN", "PAYMENT CREATE", "BOOKING PAID", "EXPENSE CREATE",
                "BOOKING EXPIRE");
        // Newest first.
        List<java.time.OffsetDateTime> times = new ArrayList<>();
        page.get("items").forEach(i -> times.add(java.time.OffsetDateTime.parse(i.get("changedAt").asText())));
        for (int k = 1; k < times.size(); k++) assertThat(times.get(k)).isBeforeOrEqualTo(times.get(k - 1));
        JsonNode payment = null;
        JsonNode system = null;
        for (JsonNode i : page.get("items")) {
            if (i.get("entity").asText().equals("PAYMENT") && i.get("entityId").asLong() == paymentId) payment = i;
            if (i.get("action").asText().equals("EXPIRE") && i.get("entityId").asLong() == id) system = i;
        }
        assertThat(system.get("changedBy").isNull()).isTrue();
        assertThat(system.get("changedByName").isNull()).isTrue(); // the system
        assertThat(payment.get("changedByName").asText()).isEqualTo("Front Desk");
        assertThat(payment.get("changedByRole").asText()).isEqualTo("STAFF");
        assertThat(payment.get("newValue").get("amount").asText()).isEqualTo("1000.00");
        assertThat(payment.get("changedAt").asText()).isNotBlank();

        // Old entries are outside today's range but found by their own date.
        api.get("/api/v1/owner/audit?from=%s&to=%s".formatted(today(), today()), owner)
                .andExpect(jsonPath("$.items[?(@.newValue.amount == '1.00')]").isEmpty());
        api.get("/api/v1/owner/audit?from=%s&to=%s".formatted(today().minusDays(41), today().minusDays(39)), owner)
                .andExpect(jsonPath("$.items[?(@.newValue.amount == '1.00')]").exists());

        // By user: only that user's changes.
        JsonNode mine = api.json(api.get("/api/v1/owner/audit?userId=" + staff.id() + "&size=200", owner).andExpect(status().isOk()));
        assertThat(mine.get("totalItems").asLong()).isGreaterThanOrEqualTo(4);
        mine.get("items").forEach(i -> assertThat(i.get("changedBy").asLong()).isEqualTo(staff.id()));
        api.get("/api/v1/owner/audit?userId=" + ownerId + "&from=" + today(), owner)
                .andExpect(jsonPath("$.items[?(@.entity == 'EXPENSE' && @.action == 'CREATE')]").exists())
                .andExpect(jsonPath("$.items[?(@.changedBy != " + ownerId + ")]").isEmpty());
    }

    @Test
    void theActivityLogIsPagedAndItsFiltersAreChecked() throws Exception {
        walkIn(api.newRoom(owner, "1000"), 9, 1);
        walkIn(api.newRoom(owner, "1000"), 11, 1);
        walkIn(api.newRoom(owner, "1000"), 13, 1);
        JsonNode p0 = api.json(api.get("/api/v1/owner/audit?userId=" + staff.id() + "&size=2", owner).andExpect(status().isOk()));
        assertThat(p0.get("items").size()).isEqualTo(2);
        assertThat(p0.get("totalItems").asLong()).isEqualTo(3);
        assertThat(p0.get("totalPages").asInt()).isEqualTo(2);
        JsonNode p1 = api.json(api.get("/api/v1/owner/audit?userId=" + staff.id() + "&size=2&page=1", owner));
        assertThat(p1.get("items").size()).isEqualTo(1);
        assertThat(p1.get("items").get(0).get("id").asLong()).isLessThan(p0.get("items").get(1).get("id").asLong());

        api.get("/api/v1/owner/audit?size=0", owner).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.size").exists());
        api.get("/api/v1/owner/audit?size=201", owner).andExpect(status().isBadRequest());
        api.get("/api/v1/owner/audit?page=-1", owner).andExpect(status().isBadRequest());
        api.get("/api/v1/owner/audit?from=%s&to=%s".formatted(today(), today().minusDays(1)), owner)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.to").exists());
        api.get("/api/v1/owner/audit", staff.cookie()).andExpect(status().isForbidden());
    }

    // ---------- FR-026 ----------

    @Test
    void theRoomBoardShowsEveryActiveRoomWithStatusGuestAndNextArrival() throws Exception {
        long inHouseRoom = api.newRoom(owner, "1000");
        long stay = walkIn(inHouseRoom, 0, 2);
        api.action("/api/v1/bookings/" + stay + "/check-in", staff.cookie()).andExpect(status().isOk());

        long cleaningRoom = api.newRoom(owner, "1000");
        mvc.perform(patch("/api/v1/rooms/" + cleaningRoom + "/status").cookie(staff.cookie())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLEANING\"}")).andExpect(status().isOk());
        long arrivalTomorrow = walkIn(cleaningRoom, 1, 1);
        walkIn(cleaningRoom, 5, 1); // a later arrival is not the next one

        long lateRoom = api.newRoom(owner, "1000");
        long late = new TestBookings(jdbc, "AJ-9906-").insert(lateRoom, staff.id(), "CONFIRMED", today().minusDays(1), today().plusDays(1));

        long closedRoom = api.newRoom(owner, "1000");
        long closedType = jdbc.queryForObject("SELECT room_type_id FROM rooms WHERE id = ?", Long.class, closedRoom);
        api.putJson("/api/v1/owner/rooms/" + closedRoom, owner, """
                {"roomNumber":"%s","roomTypeId":%d,"active":false}""".formatted(unique("Z"), closedType)).andExpect(status().isOk());

        JsonNode board = api.json(api.get("/api/v1/staff/rooms/board", staff.cookie()).andExpect(status().isOk()));
        assertThat(board.get("date").asText()).isEqualTo(today().toString());
        JsonNode in = null, cleaning = null, lateRow = null;
        long counted = 0;
        for (JsonNode r : board.get("rooms")) {
            long rid = r.get("id").asLong();
            assertThat(rid).isNotEqualTo(closedRoom);
            if (rid == inHouseRoom) in = r;
            if (rid == cleaningRoom) cleaning = r;
            if (rid == lateRoom) lateRow = r;
        }
        assertThat(in.get("status").asText()).isEqualTo("OCCUPIED");
        assertThat(in.get("currentGuest").get("bookingId").asLong()).isEqualTo(stay);
        assertThat(cleaning.get("status").asText()).isEqualTo("CLEANING");
        assertThat(cleaning.get("currentGuest").isNull()).isTrue();
        assertThat(cleaning.get("nextArrival").get("bookingId").asLong()).isEqualTo(arrivalTomorrow);
        assertThat(cleaning.get("nextArrival").get("late").asBoolean()).isFalse();
        assertThat(lateRow.get("nextArrival").get("bookingId").asLong()).isEqualTo(late);
        assertThat(lateRow.get("nextArrival").get("late").asBoolean()).isTrue();

        // Counts per status add up to the active rooms and match the database.
        for (String s : List.of("AVAILABLE", "OCCUPIED", "CLEANING")) {
            long n = board.get("counts").get(s).asLong();
            counted += n;
            assertThat(n).as(s).isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM rooms WHERE active AND status = ?", Long.class, s));
        }
        assertThat(counted).isEqualTo(board.get("rooms").size());
        api.get("/api/v1/staff/rooms/board", api.newGuest().cookie()).andExpect(status().isForbidden());
    }
}
