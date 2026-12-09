package edu.cit.lobitana.ajapartelle.payment;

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
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static edu.cit.lobitana.ajapartelle.support.TestApi.unique;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Slice B3 against a real PostgreSQL 16 database: payments (FR-027), balance and paid flag (FR-028), the
 * check-out warning with payments (FR-024), the amount paid shown to guests (FR-011), expenses (FR-031, FR-032),
 * the owner dashboard figures (FR-035) and the audit trail and no-delete rules (NFR-08).
 * Skipped automatically when Docker is not available; it always runs in CI (NFR-26).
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
class PaymentsAndExpensesIntegrationTest {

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
        data = new TestBookings(jdbc, "AJ-9903-");
        owner = api.owner();
        staff = api.newStaff(owner);
    }

    /** A confirmed walk-in for today in a new room with the given nightly rate; returns its id. */
    private long walkInToday(String rate, int nights) throws Exception {
        long room = api.newRoom(owner, rate);
        return api.json(api.walkIn(staff.cookie(), room, today(), today().plusDays(nights))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private ResultActions pay(long bookingId, String body) throws Exception {
        return api.postJson("/api/v1/bookings/" + bookingId + "/payments", staff.cookie(), body);
    }

    private ResultActions payCash(long bookingId, String amount) throws Exception {
        return pay(bookingId, "{\"amount\":%s,\"method\":\"CASH\"}".formatted(amount));
    }

    private int auditCount(String entity, long id, String action) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity = ? AND entity_id = ? AND action = ?",
                Integer.class, entity, id, action);
    }

    // ---------- payments (FR-027) ----------

    @Test
    void paymentInputIsValidated() throws Exception {
        long id = walkInToday("1000", 1);
        pay(id, "{\"amount\":0,\"method\":\"CASH\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());
        pay(id, "{\"amount\":-5,\"method\":\"CASH\"}").andExpect(status().isBadRequest());
        pay(id, "{\"amount\":10.555,\"method\":\"CASH\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());
        // Business cap: one payment is at most PHP 100,000.00 (Increment 3 decision; SRS v1.4).
        pay(id, "{\"amount\":100000.01,\"method\":\"CASH\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").value(org.hamcrest.Matchers.containsString("100,000.00")));
        pay(id, "{\"amount\":250000,\"method\":\"CASH\"}").andExpect(status().isBadRequest());
        pay(id, "{\"amount\":100}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.method").exists());
        pay(id, "{\"amount\":100,\"method\":\"CARD\"}").andExpect(status().isBadRequest());
        pay(id, "{\"amount\":100,\"method\":\"GCASH\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.gcashReference").value("Enter the GCash reference number."));
        pay(id, "{\"amount\":100,\"method\":\"GCASH\",\"gcashReference\":\"12-34#56\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.gcashReference").exists());
        pay(id, "{\"amount\":100,\"method\":\"CASH\",\"gcashReference\":\"1234567890123\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.gcashReference").exists());
        api.postJson("/api/v1/bookings/999999/payments", staff.cookie(), "{\"amount\":100,\"method\":\"CASH\"}")
                .andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE booking_id = ?", Integer.class, id)).isZero();

        // Exactly PHP 100,000.00 is allowed (overpaying is fine, FR-028).
        payCash(id, "100000.00").andExpect(status().isCreated());
        // Spaces typed inside a GCash reference are dropped.
        pay(id, "{\"amount\":100,\"method\":\"GCASH\",\"gcashReference\":\"1009 2345 67890\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.gcashReference").value("1009234567890"))
                .andExpect(jsonPath("$.payment.receivedByName").value("Front Desk"));
    }

    @Test
    void paymentsUpdateTheBalanceAndPaidFlagAndAreAudited() throws Exception {
        long id = walkInToday("1500", 2); // total 3000
        JsonNode first = api.json(payCash(id, "1000").andExpect(status().isCreated()));
        assertThat(first.get("booking").get("amountPaid").decimalValue()).isEqualByComparingTo("1000");
        assertThat(first.get("booking").get("balance").decimalValue()).isEqualByComparingTo("2000");
        assertThat(first.get("booking").get("paid").asBoolean()).isFalse();
        assertThat(first.get("payment").get("receivedBy").asLong()).isEqualTo(staff.id());

        JsonNode second = api.json(pay(id, "{\"amount\":2000,\"method\":\"GCASH\",\"gcashReference\":\"5012345678901\"}")
                .andExpect(status().isCreated()));
        assertThat(second.get("booking").get("balance").decimalValue()).isEqualByComparingTo("0");
        assertThat(second.get("booking").get("paid").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("SELECT paid FROM bookings WHERE id = ?", Boolean.class, id)).isTrue();

        // Paying more than the total is allowed; the balance goes below zero and the booking stays paid (FR-028).
        payCash(id, "500").andExpect(status().isCreated())
                .andExpect(jsonPath("$.booking.balance").value(-500.0))
                .andExpect(jsonPath("$.booking.paid").value(true));

        // Audit: one CREATE per payment by the staff member, and the booking's paid flag change once.
        Map<String, Object> created = jdbc.queryForMap("""
                SELECT changed_by, new_value->>'amount' AS amount, new_value->>'method' AS method FROM audit_log
                WHERE entity = 'PAYMENT' AND entity_id = ?""", first.get("payment").get("id").asLong());
        assertThat(((Number) created.get("changed_by")).longValue()).isEqualTo(staff.id());
        assertThat(created.get("amount")).isEqualTo("1000.00");
        assertThat(created.get("method")).isEqualTo("CASH");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log a JOIN payments p ON p.id = a.entity_id "
                + "WHERE a.entity = 'PAYMENT' AND a.action = 'CREATE' AND p.booking_id = ?", Integer.class, id)).isEqualTo(3);
        assertThat(auditCount("BOOKING", id, "PAID")).isEqualTo(1);

        api.get("/api/v1/bookings/" + id + "/payments", staff.cookie())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].amount").value(1000.0))
                .andExpect(jsonPath("$[1].method").value("GCASH"));

        // A voided payment (FR-029, voided by the owner later) is left out of the amount paid.
        long voided = first.get("payment").get("id").asLong();
        jdbc.update("UPDATE payments SET voided_at = NOW(), voided_by = (SELECT id FROM users WHERE email = 'owner@test.local'), "
                + "void_reason = 'Entered twice' WHERE id = ?", voided);
        api.get("/api/v1/bookings/" + id, staff.cookie())
                .andExpect(jsonPath("$.amountPaid").value(2500.0))
                .andExpect(jsonPath("$.balance").value(500.0));
        api.get("/api/v1/bookings/" + id + "/payments", staff.cookie())
                .andExpect(jsonPath("$[0].voided").value(true))
                .andExpect(jsonPath("$[0].voidReason").value("Entered twice"));
    }

    @Test
    void guestsSeeTheAmountPaidOnTheirBookings() throws Exception {
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();
        long id = api.json(api.book(guest.cookie(), room, today().plusDays(3), today().plusDays(5))
                .andExpect(status().isCreated())).get("id").asLong();
        api.action("/api/v1/bookings/" + id + "/confirm", staff.cookie()).andExpect(status().isOk());
        payCash(id, "750").andExpect(status().isCreated());
        api.get("/api/v1/bookings/mine", guest.cookie())
                .andExpect(jsonPath("$.items[0].amountPaid").value(750.0))
                .andExpect(jsonPath("$.items[0].balance").value(1250.0))
                .andExpect(jsonPath("$.items[0].paid").value(false));
    }

    @Test
    void paymentsAreTakenOnlyForConfirmedCheckedInOrCheckedOutBookings() throws Exception {
        long room = api.newRoom(owner, "1000");
        Account guest = api.newGuest();
        long pending = api.json(api.book(guest.cookie(), room, today().plusDays(3), today().plusDays(4))
                .andExpect(status().isCreated())).get("id").asLong();
        payCash(pending, "100").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATUS"));

        api.postJson("/api/v1/bookings/" + pending + "/cancel", staff.cookie(), "{\"reason\":\"Guest called\"}")
                .andExpect(status().isOk());
        payCash(pending, "100").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATUS"));

        long declined = data.insert(api.newRoom(owner, "1000"), staff.id(), "DECLINED", today().plusDays(2), today().plusDays(3));
        long expired = data.insert(api.newRoom(owner, "1000"), staff.id(), "EXPIRED", today().plusDays(2), today().plusDays(3));
        payCash(declined, "100").andExpect(status().isConflict());
        payCash(expired, "100").andExpect(status().isConflict());

        // A guest who already left can still settle the balance (Q13).
        long stay = walkInToday("1000", 1);
        api.action("/api/v1/bookings/" + stay + "/check-in", staff.cookie()).andExpect(status().isOk());
        api.postJson("/api/v1/bookings/" + stay + "/check-out", staff.cookie(), "{\"confirmUnpaid\":true}").andExpect(status().isOk());
        payCash(stay, "1000").andExpect(status().isCreated()).andExpect(jsonPath("$.booking.paid").value(true));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE booking_id IN (?, ?, ?)", Integer.class,
                pending, declined, expired)).isZero();
    }

    /**
     * ISS-10: the web app shows "Nothing owed" for a booking that ended without a stay, using only the status and
     * balance the API already returns. This pins that data: the balance is still total − valid payments (FR-028),
     * earlier payments stay listed and counted, no payment form is offered and a new payment is refused (FR-027),
     * and the owner's figures (FR-035, FR-036) do not move when the booking is cancelled.
     */
    @Test
    void aCancelledBookingKeepsItsBalanceAndPaymentsButTakesNoNewPayment() throws Exception {
        long id = walkInToday("1000", 2);
        payCash(id, "500").andExpect(status().isCreated());
        String month = java.time.YearMonth.from(today()).toString();
        JsonNode dashBefore = api.json(api.get("/api/v1/owner/dashboard", owner)).get("today");
        JsonNode reportBefore = api.json(api.get("/api/v1/owner/reports/monthly?month=" + month, owner));

        api.postJson("/api/v1/bookings/" + id + "/cancel", staff.cookie(), "{\"reason\":\"Guest changed plans\"}")
                .andExpect(status().isOk());

        api.get("/api/v1/bookings/" + id, staff.cookie())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.totalAmount").value(2000.0))
                .andExpect(jsonPath("$.amountPaid").value(500.0))
                .andExpect(jsonPath("$.balance").value(1500.0))
                .andExpect(jsonPath("$.paid").value(false))
                .andExpect(jsonPath("$.actions.recordPayment").value(false));
        api.get("/api/v1/bookings/" + id + "/payments", staff.cookie())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].amount").value(500.0));
        payCash(id, "100").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_STATUS"));

        JsonNode dashAfter = api.json(api.get("/api/v1/owner/dashboard", owner)).get("today");
        JsonNode reportAfter = api.json(api.get("/api/v1/owner/reports/monthly?month=" + month, owner));
        assertThat(dashAfter.get("todayIncome").decimalValue()).isEqualByComparingTo(dashBefore.get("todayIncome").decimalValue());
        assertThat(reportAfter.get("incomeByMethod")).isEqualTo(reportBefore.get("incomeByMethod"));
        assertThat(reportAfter.get("netIncome").decimalValue()).isEqualByComparingTo(reportBefore.get("netIncome").decimalValue());
    }

    @Test
    void aFormSentTwiceIsSavedOnce() throws Exception {
        long id = walkInToday("1000", 1);
        String requestId = UUID.randomUUID().toString();
        String body = "{\"amount\":400,\"method\":\"CASH\",\"clientRequestId\":\"%s\"}".formatted(requestId);
        long firstId = api.json(pay(id, body).andExpect(status().isCreated())).get("payment").get("id").asLong();
        pay(id, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.payment.id").value(firstId))
                .andExpect(jsonPath("$.booking.amountPaid").value(400.0));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE client_request_id = ?", Integer.class, requestId))
                .isEqualTo(1);
        // The same request id cannot be reused for another booking.
        pay(walkInToday("1000", 1), body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REQUEST"));
    }

    // ---------- check-out with payments (FR-024 complete) ----------

    @Test
    void checkOutWarnsWithWhatIsLeftAndPassesOncePaid() throws Exception {
        long id = walkInToday("1500", 2); // total 3000
        api.action("/api/v1/bookings/" + id + "/check-in", staff.cookie()).andExpect(status().isOk());
        payCash(id, "1000").andExpect(status().isCreated());
        api.action("/api/v1/bookings/" + id + "/check-out", staff.cookie())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UNPAID_BALANCE"))
                .andExpect(jsonPath("$.details.balance").value(2000.0))
                .andExpect(jsonPath("$.details.amountPaid").value(1000.0));
        payCash(id, "2000").andExpect(status().isCreated());
        api.action("/api/v1/bookings/" + id + "/check-out", staff.cookie())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_OUT"))
                .andExpect(jsonPath("$.paid").value(true));
        assertThat(jdbc.queryForObject("""
                SELECT new_value->>'checkedOutWithUnpaidBalance' FROM audit_log
                WHERE entity = 'BOOKING' AND entity_id = ? AND action = 'CHECK_OUT'""", String.class, id)).isNull();
    }

    // ---------- never deleted (NFR-08) ----------

    @Test
    void paymentsAndExpensesCannotBeDeletedOrTruncated() throws Exception {
        long id = walkInToday("1000", 1);
        payCash(id, "100").andExpect(status().isCreated());
        api.postJson("/api/v1/expenses", staff.cookie(), "{\"categoryId\":1,\"amount\":50,\"description\":\"Soap\"}")
                .andExpect(status().isCreated());
        for (String table : new String[] {"payments", "expenses"}) {
            assertThatThrownBy(() -> jdbc.update("DELETE FROM " + table)).as(table)
                    .isInstanceOf(DataAccessException.class).hasMessageContaining("never deleted");
            assertThatThrownBy(() -> jdbc.execute("TRUNCATE " + table + " CASCADE")).as(table)
                    .isInstanceOf(DataAccessException.class).hasMessageContaining("never deleted");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE booking_id = ?", Integer.class, id)).isEqualTo(1);
    }

    // ---------- expenses (FR-031, FR-032) ----------

    @Test
    void expensesAreRecordedOnOneFormAndListedWithTodaysTotal() throws Exception {
        JsonNode categories = api.json(api.get("/api/v1/expense-categories", staff.cookie()).andExpect(status().isOk()));
        assertThat(categories.size()).isEqualTo(6);
        assertThat(categories.get(0).get("name").asText()).isEqualTo("Supplies");
        long supplies = categories.get(0).get("id").asLong();

        BigDecimal before = api.json(api.get("/api/v1/expenses", staff.cookie())).get("total").decimalValue();
        JsonNode e = api.json(api.postJson("/api/v1/expenses", staff.cookie(), """
                {"categoryId":%d,"amount":125.50,"description":"  Detergent and trash bags  "}""".formatted(supplies))
                .andExpect(status().isCreated()));
        assertThat(e.get("expenseDate").asText()).isEqualTo(today().toString()); // default today
        assertThat(e.get("description").asText()).isEqualTo("Detergent and trash bags");
        assertThat(e.get("category").asText()).isEqualTo("Supplies");
        assertThat(e.get("recordedByName").asText()).isEqualTo("Front Desk");
        // An expense from yesterday is allowed but not part of today's list.
        api.postJson("/api/v1/expenses", owner, """
                {"categoryId":%d,"amount":80,"description":"Light bulb","expenseDate":"%s"}""".formatted(supplies, today().minusDays(1)))
                .andExpect(status().isCreated());

        JsonNode todayList = api.json(api.get("/api/v1/expenses", staff.cookie()).andExpect(status().isOk()));
        assertThat(todayList.get("date").asText()).isEqualTo(today().toString());
        assertThat(todayList.get("total").decimalValue()).isEqualByComparingTo(before.add(new BigDecimal("125.50")));
        assertThat(todayList.get("count").asInt()).isEqualTo(todayList.get("items").size());
        assertThat(todayList.get("items").get(0).get("id").asLong()).isEqualTo(e.get("id").asLong()); // newest first
        api.get("/api/v1/expenses?date=" + today().minusDays(1), staff.cookie())
                .andExpect(jsonPath("$.items[?(@.description == 'Light bulb')]").exists());

        Map<String, Object> audit = jdbc.queryForMap("""
                SELECT action, changed_by, new_value->>'amount' AS amount, new_value->>'category' AS category
                FROM audit_log WHERE entity = 'EXPENSE' AND entity_id = ?""", e.get("id").asLong());
        assertThat(audit.get("action")).isEqualTo("CREATE");
        assertThat(((Number) audit.get("changed_by")).longValue()).isEqualTo(staff.id());
        assertThat(audit.get("amount")).isEqualTo("125.50");
        assertThat(audit.get("category")).isEqualTo("Supplies");
    }

    @Test
    void expenseInputIsValidatedAndAFormSentTwiceIsSavedOnce() throws Exception {
        api.postJson("/api/v1/expenses", staff.cookie(), "{\"categoryId\":1,\"amount\":0,\"description\":\" \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists())
                .andExpect(jsonPath("$.fieldErrors.description").exists());
        api.postJson("/api/v1/expenses", staff.cookie(), "{\"amount\":10,\"description\":\"x\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.categoryId").exists());
        api.postJson("/api/v1/expenses", staff.cookie(), """
                {"categoryId":1,"amount":10,"description":"%s"}""".formatted("x".repeat(151)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.description").exists());
        api.postJson("/api/v1/expenses", staff.cookie(), """
                {"categoryId":1,"amount":10,"description":"Advance","expenseDate":"%s"}""".formatted(today().plusDays(1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.expenseDate").value("The expense date cannot be in the future."));
        api.postJson("/api/v1/expenses", staff.cookie(), "{\"categoryId\":999,\"amount\":10,\"description\":\"x\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.categoryId").exists());
        long hidden = jdbc.queryForObject("INSERT INTO expense_categories (name, active) VALUES (?, FALSE) RETURNING id",
                Long.class, unique("Old "));
        api.postJson("/api/v1/expenses", staff.cookie(), "{\"categoryId\":%d,\"amount\":10,\"description\":\"x\"}".formatted(hidden))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.categoryId").exists());
        assertThat(api.json(api.get("/api/v1/expense-categories", staff.cookie())).findValues("id").stream()
                .map(JsonNode::asLong)).doesNotContain(hidden);

        String requestId = UUID.randomUUID().toString();
        String body = "{\"categoryId\":2,\"amount\":300,\"description\":\"Faucet repair\",\"clientRequestId\":\"%s\"}".formatted(requestId);
        long first = api.json(api.postJson("/api/v1/expenses", staff.cookie(), body).andExpect(status().isCreated())).get("id").asLong();
        api.postJson("/api/v1/expenses", staff.cookie(), body).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(first));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM expenses WHERE client_request_id = ?", Integer.class, requestId))
                .isEqualTo(1);
    }

    // ---------- owner dashboard (FR-035, Q10) ----------

    @Test
    void ownerDashboardFiguresMatchEverythingSavedUntilItLoads() throws Exception {
        JsonNode before = api.json(api.get("/api/v1/owner/dashboard", owner).andExpect(status().isOk())).get("today");

        // +1 occupied room; four new rooms, of which three stay active.
        long stay = walkInToday("1500", 2);
        api.action("/api/v1/bookings/" + stay + "/check-in", staff.cookie()).andExpect(status().isOk());
        // +1200 income; a voided payment does not count.
        payCash(stay, "1200").andExpect(status().isCreated());
        long voided = api.json(payCash(stay, "300").andExpect(status().isCreated())).get("payment").get("id").asLong();
        jdbc.update("UPDATE payments SET voided_at = NOW(), voided_by = (SELECT id FROM users WHERE email = 'owner@test.local'), "
                + "void_reason = 'Wrong booking' WHERE id = ?", voided);
        // +450.50 expenses today; yesterday's expense does not count.
        api.postJson("/api/v1/expenses", staff.cookie(), "{\"categoryId\":3,\"amount\":450.50,\"description\":\"Water bill\"}")
                .andExpect(status().isCreated());
        api.postJson("/api/v1/expenses", staff.cookie(), """
                {"categoryId":3,"amount":99,"description":"Old bill","expenseDate":"%s"}""".formatted(today().minusDays(1)))
                .andExpect(status().isCreated());
        // +1 pending request; an expired one does not count.
        Account guest = api.newGuest();
        api.book(guest.cookie(), api.newRoom(owner, "1000"), today().plusDays(4), today().plusDays(5)).andExpect(status().isCreated());
        data.insert(api.newRoom(owner, "1000"), guest.id(), guest.id(), "PENDING", today().plusDays(4), today().plusDays(5),
                OffsetDateTime.now().minusMinutes(1));
        long closed = api.newRoom(owner, "1000");
        api.putJson("/api/v1/owner/rooms/" + closed, owner, """
                {"roomNumber":"%s","roomTypeId":%d,"active":false}""".formatted(unique("Z"),
                jdbc.queryForObject("SELECT room_type_id FROM rooms WHERE id = ?", Long.class, closed)))
                .andExpect(status().isOk());

        JsonNode after = api.json(api.get("/api/v1/owner/dashboard", owner).andExpect(status().isOk())).get("today");
        assertThat(after.get("date").asText()).isEqualTo(today().toString());
        assertThat(after.get("occupiedRooms").asLong() - before.get("occupiedRooms").asLong()).isEqualTo(1);
        assertThat(after.get("totalRooms").asLong() - before.get("totalRooms").asLong()).isEqualTo(3);
        assertThat(after.get("todayIncome").decimalValue().subtract(before.get("todayIncome").decimalValue()))
                .isEqualByComparingTo("1200");
        assertThat(after.get("todayExpenses").decimalValue().subtract(before.get("todayExpenses").decimalValue()))
                .isEqualByComparingTo("450.50");
        assertThat(after.get("pendingRequests").asLong() - before.get("pendingRequests").asLong()).isEqualTo(1);

        // The figures agree with the database right now.
        assertThat(after.get("todayIncome").decimalValue()).isEqualByComparingTo(jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM payments WHERE voided_at IS NULL
                AND (received_at AT TIME ZONE 'Asia/Manila')::date = (NOW() AT TIME ZONE 'Asia/Manila')::date""", BigDecimal.class));
        assertThat(after.get("todayExpenses").decimalValue()).isEqualByComparingTo(jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE expense_date = (NOW() AT TIME ZONE 'Asia/Manila')::date""",
                BigDecimal.class));
        assertThat(after.get("totalRooms").asLong())
                .isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM rooms WHERE active", Long.class));
    }
}
