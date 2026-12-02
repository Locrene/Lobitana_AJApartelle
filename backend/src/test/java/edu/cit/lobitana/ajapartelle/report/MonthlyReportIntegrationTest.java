package edu.cit.lobitana.ajapartelle.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.support.TestApi;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static edu.cit.lobitana.ajapartelle.support.TestApi.unique;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FR-036 monthly summary with the Increment 3 definitions, against a real PostgreSQL 16 database. Data for March
 * 2027 is written straight to the tables (dates the API would refuse today), with stays crossing both month edges,
 * payments either side of midnight Manila time, a voided payment, and expenses on the first and last day.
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
class MonthlyReportIntegrationTest {
    private static final AtomicInteger REF = new AtomicInteger();

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    TestApi api;
    Cookie owner;
    long ownerId;

    @BeforeEach
    void setUp() throws Exception {
        api = new TestApi(mvc, mapper);
        owner = api.owner();
        ownerId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'owner@test.local'", Long.class);
    }

    private long booking(long room, String source, String status, String in, String out) {
        Long guest = "ONLINE".equals(source) ? ownerId : null; // ONLINE needs a guest account (CHECK)
        return jdbc.queryForObject("""
                INSERT INTO bookings (reference, room_id, guest_user_id, guest_name, guest_mobile, check_in_date,
                    check_out_date, source, status, nightly_rate, total_amount, expires_at, created_by)
                VALUES (?, ?, ?, 'Report Guest', '09171234567', ?::date, ?::date, ?, ?, 1000, 1000, ?, ?) RETURNING id""",
                Long.class, "AJ-9904-%04d".formatted(REF.incrementAndGet()), room, guest, in, out, source, status,
                "PENDING".equals(status) ? OffsetDateTime.now().plusDays(1) : null, ownerId);
    }

    private void payment(long bookingId, String amount, String method, String receivedAt, boolean voided) {
        jdbc.update("""
                INSERT INTO payments (booking_id, amount, method, gcash_reference, received_by, received_at,
                    voided_at, voided_by, void_reason)
                VALUES (?, ?::numeric, ?, ?, ?, ?::timestamptz, ?, ?, ?)""",
                bookingId, amount, method, "GCASH".equals(method) ? "5012345678901" : null, ownerId, receivedAt,
                voided ? OffsetDateTime.now() : null, voided ? ownerId : null, voided ? "Entered twice" : null);
    }

    private void expense(long categoryId, String amount, String date) {
        jdbc.update("INSERT INTO expenses (category_id, amount, description, expense_date, recorded_by) "
                + "VALUES (?, ?::numeric, 'Report test', ?::date, ?)", categoryId, amount, date, ownerId);
    }

    @Test
    void marchFiguresFollowTheAgreedDefinitions() throws Exception {
        long roomA = api.newRoom(owner, "1000");
        long roomB = api.newRoom(owner, "1000");
        long roomC = api.newRoom(owner, "1000");
        long roomD = api.newRoom(owner, "1000");
        // A deactivated room is not part of the occupancy denominator.
        long closed = api.newRoom(owner, "1000");
        long closedType = jdbc.queryForObject("SELECT room_type_id FROM rooms WHERE id = ?", Long.class, closed);
        api.putJson("/api/v1/owner/rooms/" + closed, owner, """
                {"roomNumber":"%s","roomTypeId":%d,"active":false}""".formatted(unique("Z"), closedType)).andExpect(status().isOk());

        long b1 = booking(roomA, "WALK_IN", "CHECKED_OUT", "2027-02-27", "2027-03-03"); // Feb check-in; 2 March nights
        booking(roomA, "PHONE", "CONFIRMED", "2027-03-30", "2027-04-02");              // counted; 2 March nights
        booking(roomA, "WALK_IN", "CONFIRMED", "2027-02-10", "2027-02-12");            // all in February
        booking(roomA, "WALK_IN", "CONFIRMED", "2027-04-10", "2027-04-12");            // all in April
        booking(roomB, "WALK_IN", "CHECKED_IN", "2027-03-10", "2027-03-15");           // counted; 5 nights
        booking(roomB, "WALK_IN", "CANCELLED", "2027-03-10", "2027-03-12");            // counted; no nights sold
        booking(roomC, "ONLINE", "PENDING", "2027-03-20", "2027-03-22");               // counted; no nights sold
        booking(roomC, "ONLINE", "DECLINED", "2027-03-05", "2027-03-06");              // counted
        booking(roomC, "ONLINE", "EXPIRED", "2027-03-31", "2027-04-01");               // counted
        booking(roomD, "WALK_IN", "CONFIRMED", "2027-02-25", "2027-04-05");            // whole month: 31 nights

        payment(b1, "1000.00", "CASH", "2027-03-01T00:30:00+08:00", false);   // March in Manila (Feb 28 in UTC)
        payment(b1, "500.00", "CASH", "2027-02-28T23:30:00+08:00", false);    // February
        payment(b1, "2000.00", "GCASH", "2027-03-31T23:59:00+08:00", false);  // March
        payment(b1, "300.00", "CASH", "2027-04-01T00:00:30+08:00", false);    // April
        payment(b1, "700.00", "CASH", "2027-03-15T10:00:00+08:00", true);     // voided: left out

        expense(1, "100.50", "2027-03-01");  // Supplies
        expense(3, "400.00", "2027-03-31");  // Utilities
        expense(1, "50.00", "2027-02-28");   // February
        expense(4, "75.00", "2027-04-01");   // April

        JsonNode r = api.json(api.get("/api/v1/owner/reports/monthly?month=2027-03", owner).andExpect(status().isOk()));
        assertThat(r.get("month").asText()).isEqualTo("2027-03");
        assertThat(r.get("firstDay").asText()).isEqualTo("2027-03-01");
        assertThat(r.get("lastDay").asText()).isEqualTo("2027-03-31");
        assertThat(r.get("daysInMonth").asInt()).isEqualTo(31);

        // Bookings whose check-in date is in March, by status and by source.
        assertThat(r.get("bookingsTotal").asLong()).isEqualTo(6);
        JsonNode st = r.get("bookingsByStatus");
        assertThat(st.get("PENDING").asLong()).isEqualTo(1);
        assertThat(st.get("CONFIRMED").asLong()).isEqualTo(1);
        assertThat(st.get("DECLINED").asLong()).isEqualTo(1);
        assertThat(st.get("EXPIRED").asLong()).isEqualTo(1);
        assertThat(st.get("CANCELLED").asLong()).isEqualTo(1);
        assertThat(st.get("CHECKED_IN").asLong()).isEqualTo(1);
        assertThat(st.get("CHECKED_OUT").asLong()).isZero();
        JsonNode src = r.get("bookingsBySource");
        assertThat(src.get("ONLINE").asLong()).isEqualTo(3);
        assertThat(src.get("WALK_IN").asLong()).isEqualTo(2);
        assertThat(src.get("PHONE").asLong()).isEqualTo(1);

        // Nights inside March of CONFIRMED, CHECKED_IN and CHECKED_OUT stays, clipped at the month edges: 2 + 2 + 5 + 31.
        assertThat(r.get("nightsSold").asLong()).isEqualTo(40);
        long activeRooms = jdbc.queryForObject("SELECT COUNT(*) FROM rooms WHERE active", Long.class);
        assertThat(r.get("activeRooms").asLong()).isEqualTo(activeRooms);
        BigDecimal expectedOccupancy = BigDecimal.valueOf(4000).divide(BigDecimal.valueOf(activeRooms * 31), 1, RoundingMode.HALF_UP);
        assertThat(r.get("occupancyRate").decimalValue()).isEqualByComparingTo(expectedOccupancy);

        // Non-voided payments received in March (Asia/Manila), by method.
        assertThat(r.get("incomeByMethod").get("CASH").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(r.get("incomeByMethod").get("GCASH").decimalValue()).isEqualByComparingTo("2000.00");
        assertThat(r.get("totalIncome").decimalValue()).isEqualByComparingTo("3000.00");

        // Expenses dated in March, by category; net income = income − expenses.
        JsonNode ex = r.get("expensesByCategory");
        assertThat(ex.size()).isEqualTo(2);
        assertThat(ex.get(0).get("category").asText()).isEqualTo("Supplies");
        assertThat(ex.get(0).get("total").decimalValue()).isEqualByComparingTo("100.50");
        assertThat(ex.get(1).get("category").asText()).isEqualTo("Utilities");
        assertThat(ex.get(1).get("total").decimalValue()).isEqualByComparingTo("400.00");
        assertThat(r.get("totalExpenses").decimalValue()).isEqualByComparingTo("500.50");
        assertThat(r.get("netIncome").decimalValue()).isEqualByComparingTo("2499.50");

        // February sees its own side of the edges: Feb 27–28 of b1 (2), the Feb 10–12 stay (2) and Feb 25–28 of the
        // long stay (4) = 8 nights; three February check-ins; the Feb 28 payment and expense.
        JsonNode feb = api.json(api.get("/api/v1/owner/reports/monthly?month=2027-02", owner).andExpect(status().isOk()));
        assertThat(feb.get("daysInMonth").asInt()).isEqualTo(28);
        assertThat(feb.get("nightsSold").asLong()).isEqualTo(8);
        assertThat(feb.get("bookingsTotal").asLong()).isEqualTo(3);
        assertThat(feb.get("totalIncome").decimalValue()).isEqualByComparingTo("500.00");
        assertThat(feb.get("totalExpenses").decimalValue()).isEqualByComparingTo("50.00");
    }

    @Test
    void anEmptyMonthIsAllZerosAndABadMonthIsRefused() throws Exception {
        JsonNode r = api.json(api.get("/api/v1/owner/reports/monthly?month=2031-02", owner).andExpect(status().isOk()));
        assertThat(r.get("bookingsTotal").asLong()).isZero();
        assertThat(r.get("bookingsByStatus").size()).isEqualTo(7);
        assertThat(r.get("bookingsBySource").size()).isEqualTo(3);
        assertThat(r.get("nightsSold").asLong()).isZero();
        assertThat(r.get("incomeByMethod").get("CASH").decimalValue()).isEqualByComparingTo("0");
        assertThat(r.get("expensesByCategory").size()).isZero();
        assertThat(r.get("netIncome").decimalValue()).isEqualByComparingTo("0");

        api.get("/api/v1/owner/reports/monthly?month=2027-13", owner).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.month").exists());
        api.get("/api/v1/owner/reports/monthly?month=March", owner).andExpect(status().isBadRequest());
        api.get("/api/v1/owner/reports/monthly", owner).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.month").exists());
    }
}
