package edu.cit.lobitana.ajapartelle.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * NFR-13: when 10 requests for the same room and overlapping dates arrive at the same time, exactly one is saved
 * and the other nine are rejected (FR-009). Real HTTP requests on separate connections against a real
 * PostgreSQL 16 database; the raw JDBC test shows the exclusion constraint alone gives the same result.
 * Skipped automatically when Docker is not available; it always runs in CI (NFR-26).
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.jwt.secret=test-secret-that-is-definitely-longer-than-32-bytes",
        "app.jwt.expiration-minutes=480",
        "app.owner.email=owner@test.local",
        "app.owner.password=OwnerPass123",
        "app.owner.full-name=Test Owner",
        "app.owner.mobile=09170000000"
})
class BookingConcurrencyIntegrationTest {
    private static final int REQUESTS = 10;
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Manila"));

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @LocalServerPort int port;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private String ownerCookie;

    @BeforeEach
    void signInOwner() throws Exception {
        ownerCookie = login("owner@test.local", "OwnerPass123");
    }

    private HttpResponse<String> send(String method, String path, String cookie, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (cookie != null) b.header("Cookie", cookie);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String login(String email, String password) throws Exception {
        HttpResponse<String> res = send("POST", "/api/v1/auth/login", null,
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
        assertThat(res.statusCode()).isEqualTo(200);
        String setCookie = res.headers().firstValue("Set-Cookie").orElseThrow();
        return setCookie.substring(0, setCookie.indexOf(';'));
    }

    private String newGuest() throws Exception {
        String email = "guest-" + UUID.randomUUID() + "@test.local";
        HttpResponse<String> res = send("POST", "/api/v1/auth/register", null, """
                {"fullName":"Maria Santos","email":"%s","mobileNumber":"09171234567",
                 "password":"Secret123","confirmPassword":"Secret123"}""".formatted(email));
        assertThat(res.statusCode()).isEqualTo(201);
        return login(email, "Secret123");
    }

    private long newRoom() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        HttpResponse<String> type = send("POST", "/api/v1/owner/room-types", ownerCookie, """
                {"name":"Type %s","capacity":2,"nightlyRate":1500}""".formatted(suffix));
        assertThat(type.statusCode()).isEqualTo(201);
        long typeId = mapper.readTree(type.body()).get("id").asLong();
        HttpResponse<String> room = send("POST", "/api/v1/owner/rooms", ownerCookie, """
                {"roomNumber":"C%s","roomTypeId":%d}""".formatted(suffix.substring(0, 6), typeId));
        assertThat(room.statusCode()).isEqualTo(201);
        return mapper.readTree(room.body()).get("id").asLong();
    }

    private static String bookingBody(long roomId, LocalDate in, LocalDate out) {
        return """
                {"roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"Maria Santos","guestMobile":"09171234567"}"""
                .formatted(roomId, in, out);
    }

    /** Runs the tasks on separate threads, released together by one latch. */
    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) results.add(f.get(60, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void tenSimultaneousRequestsForTheSameRoomSaveExactlyOne() throws Exception {
        long room = newRoom();
        LocalDate in = TODAY.plusDays(14);
        List<String> guests = new ArrayList<>();
        for (int i = 0; i < REQUESTS; i++) guests.add(newGuest());

        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < REQUESTS; i++) {
            String guest = guests.get(i);
            // Every range shares at least the night of check-in + 1 with every other one.
            LocalDate start = in.plusDays(i % 2);
            tasks.add(() -> send("POST", "/api/v1/bookings", guest, bookingBody(room, start, start.plusDays(2))));
        }
        List<HttpResponse<String>> responses = runTogether(tasks);

        long created = responses.stream().filter(r -> r.statusCode() == 201).count();
        List<HttpResponse<String>> refused = responses.stream().filter(r -> r.statusCode() == 409).toList();
        assertThat(created).isEqualTo(1);
        assertThat(refused).hasSize(REQUESTS - 1);
        for (HttpResponse<String> r : refused) {
            JsonNode err = mapper.readTree(r.body());
            assertThat(err.get("code").asText()).isEqualTo("ROOM_NOT_AVAILABLE");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE room_id = ?", Integer.class, room)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM audit_log a JOIN bookings b ON b.id = a.entity_id
                WHERE a.entity = 'BOOKING' AND b.room_id = ?""", Integer.class, room)).isEqualTo(1);
    }

    @Test
    void simultaneousRequestsForDifferentRoomsAllSucceed() throws Exception {
        LocalDate in = TODAY.plusDays(21);
        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            long room = newRoom();
            String guest = newGuest();
            tasks.add(() -> send("POST", "/api/v1/bookings", guest, bookingBody(room, in, in.plusDays(2))));
        }
        List<HttpResponse<String>> responses = runTogether(tasks);
        assertThat(responses).allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isEqualTo(201));
        assertThat(responses.stream().map(r -> {
            try { return mapper.readTree(r.body()).get("reference").asText(); } catch (Exception e) { throw new IllegalStateException(e); }
        }).distinct().count()).isEqualTo(5);
    }

    private String newStaff() throws Exception {
        String email = "staff-" + UUID.randomUUID() + "@test.local";
        HttpResponse<String> res = send("POST", "/api/v1/owner/staff", ownerCookie, """
                {"fullName":"Front Desk","email":"%s","mobileNumber":"09181234567","password":"Staff1234"}""".formatted(email));
        assertThat(res.statusCode()).isEqualTo(201);
        return login(email, "Staff1234");
    }

    private long newRequest(String guest, long room, LocalDate in) throws Exception {
        HttpResponse<String> res = send("POST", "/api/v1/bookings", guest, bookingBody(room, in, in.plusDays(1)));
        assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
        return mapper.readTree(res.body()).get("id").asLong();
    }

    private List<Map<String, Object>> auditTrail(long bookingId) {
        return jdbc.queryForList("""
                SELECT action, old_value->>'status' AS old_status, new_value->>'status' AS new_status
                FROM audit_log WHERE entity = 'BOOKING' AND entity_id = ? ORDER BY id""", bookingId);
    }

    /** Each audit row starts from the status the previous one ended with: no change was lost or applied twice. */
    private void assertUnbrokenAuditChain(long bookingId, String finalStatus) {
        List<Map<String, Object>> trail = auditTrail(bookingId);
        for (int i = 1; i < trail.size(); i++) {
            assertThat(trail.get(i).get("old_status")).as("audit row %d of booking %d", i, bookingId)
                    .isEqualTo(trail.get(i - 1).get("new_status"));
        }
        assertThat(trail.get(trail.size() - 1).get("new_status")).isEqualTo(finalStatus);
        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId)).isEqualTo(finalStatus);
    }

    /** FR-015, FR-016: confirm and decline pressed at the same moment on one request: exactly one wins. */
    @Test
    void simultaneousConfirmAndDeclineLetExactlyOneWin() throws Exception {
        String staff = newStaff();
        String otherStaff = newStaff();
        String guest = newGuest();
        for (int i = 0; i < 5; i++) {
            long id = newRequest(guest, newRoom(), TODAY.plusDays(40 + i));
            List<HttpResponse<String>> res = runTogether(List.of(
                    () -> send("POST", "/api/v1/bookings/" + id + "/confirm", staff, null),
                    () -> send("POST", "/api/v1/bookings/" + id + "/decline", otherStaff, "{\"reason\":\"Full\"}")));
            assertThat(res.stream().filter(r -> r.statusCode() == 200).count()).as("booking %d", id).isEqualTo(1);
            HttpResponse<String> loser = res.stream().filter(r -> r.statusCode() != 200).findFirst().orElseThrow();
            assertThat(loser.statusCode()).isEqualTo(409);
            assertThat(mapper.readTree(loser.body()).get("code").asText()).isEqualTo("INVALID_STATUS");
            String winner = res.get(0).statusCode() == 200 ? "CONFIRMED" : "DECLINED";
            assertUnbrokenAuditChain(id, winner);
            assertThat(auditTrail(id)).hasSize(2); // CREATE + the winning change
        }
    }

    /**
     * Staff confirm while the guest cancels: either the cancel comes first (confirm then gets 409) or the confirm
     * comes first and the guest then cancels the confirmed booking. Both orders end CANCELLED, nothing is lost.
     */
    @Test
    void simultaneousConfirmAndGuestCancelNeverLoseAChange() throws Exception {
        String staff = newStaff();
        String guest = newGuest();
        for (int i = 0; i < 5; i++) {
            long id = newRequest(guest, newRoom(), TODAY.plusDays(50 + i));
            List<HttpResponse<String>> res = runTogether(List.of(
                    () -> send("POST", "/api/v1/bookings/" + id + "/confirm", staff, null),
                    () -> send("POST", "/api/v1/bookings/" + id + "/cancel", guest, "{}")));
            HttpResponse<String> confirm = res.get(0);
            HttpResponse<String> cancel = res.get(1);
            assertThat(cancel.statusCode()).as(cancel.body()).isEqualTo(200);
            assertThat(confirm.statusCode()).as(confirm.body()).isIn(200, 409);
            assertUnbrokenAuditChain(id, "CANCELLED");
            assertThat(auditTrail(id)).hasSize(confirm.statusCode() == 200 ? 3 : 2);
        }
    }

    private long newWalkIn(String staff, long room, LocalDate in, int nights) throws Exception {
        HttpResponse<String> res = send("POST", "/api/v1/bookings/walk-in", staff, """
                {"source":"WALK_IN","roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"Juan Dela Cruz","guestMobile":"09181234567"}"""
                .formatted(room, in, in.plusDays(nights)));
        assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
        return mapper.readTree(res.body()).get("id").asLong();
    }

    /** FR-028: 10 payments at the same moment on one booking: all saved, the sum is right, paid flips exactly once. */
    @Test
    void simultaneousPaymentsOnOneBookingAddUpExactly() throws Exception {
        String staff = newStaff();
        long id = newWalkIn(staff, newRoom(), TODAY.plusDays(60), 1); // 1 night x 1500
        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < REQUESTS; i++) {
            tasks.add(() -> send("POST", "/api/v1/bookings/" + id + "/payments", staff, "{\"amount\":150,\"method\":\"CASH\"}"));
        }
        List<HttpResponse<String>> res = runTogether(tasks);
        assertThat(res).allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isEqualTo(201));
        assertThat(jdbc.queryForObject("SELECT SUM(amount) FROM payments WHERE booking_id = ?", java.math.BigDecimal.class, id))
                .isEqualByComparingTo("1500");
        assertThat(jdbc.queryForObject("SELECT paid FROM bookings WHERE id = ?", Boolean.class, id)).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity = 'BOOKING' AND entity_id = ? AND action = 'PAID'",
                Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log a JOIN payments p ON p.id = a.entity_id "
                + "WHERE a.entity = 'PAYMENT' AND p.booking_id = ?", Integer.class, id)).isEqualTo(REQUESTS);
    }

    /** A payment form submitted five times at once (double taps) is saved once; every reply carries that payment. */
    @Test
    void theSameFormSentFiveTimesAtOnceIsSavedOnce() throws Exception {
        String staff = newStaff();
        long id = newWalkIn(staff, newRoom(), TODAY.plusDays(61), 1);
        String body = "{\"amount\":500,\"method\":\"CASH\",\"clientRequestId\":\"%s\"}".formatted(UUID.randomUUID());
        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) tasks.add(() -> send("POST", "/api/v1/bookings/" + id + "/payments", staff, body));
        List<HttpResponse<String>> res = runTogether(tasks);
        assertThat(res.stream().filter(r -> r.statusCode() == 201).count()).isEqualTo(1);
        assertThat(res).allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isIn(200, 201));
        assertThat(res.stream().map(r -> {
            try { return mapper.readTree(r.body()).get("payment").get("id").asLong(); } catch (Exception e) { throw new IllegalStateException(e); }
        }).distinct().count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE booking_id = ?", Integer.class, id)).isEqualTo(1);
    }

    /**
     * FR-018 with FR-009: two staff members move two different bookings onto the same free nights of one room at the
     * same moment. Exactly one move is saved; the other is refused with 409 (overlap, or a "try again" when the
     * database had to break a deadlock) and its booking keeps its old room and dates.
     */
    @Test
    void twoSimultaneousMovesOntoTheSameNightsSaveExactlyOne() throws Exception {
        String staff = newStaff();
        String otherStaff = newStaff();
        for (int i = 0; i < 5; i++) {
            long target = newRoom();
            LocalDate in = TODAY.plusDays(70 + i * 3);
            long first = newWalkIn(staff, newRoom(), in, 2);
            long second = newWalkIn(staff, newRoom(), in, 2);
            String body = "{\"roomId\":%d,\"checkIn\":\"%s\",\"checkOut\":\"%s\"}".formatted(target, in, in.plusDays(2));
            List<HttpResponse<String>> res = runTogether(List.of(
                    () -> send("PATCH", "/api/v1/bookings/" + first, staff, body),
                    () -> send("PATCH", "/api/v1/bookings/" + second, otherStaff, body)));
            assertThat(res.stream().filter(r -> r.statusCode() == 200).count()).as("round %d", i).isEqualTo(1);
            HttpResponse<String> loser = res.stream().filter(r -> r.statusCode() != 200).findFirst().orElseThrow();
            assertThat(loser.statusCode()).isEqualTo(409);
            assertThat(mapper.readTree(loser.body()).get("code").asText()).isIn("ROOM_NOT_AVAILABLE", "CONCURRENT_CHANGE");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE room_id = ?", Integer.class, target)).isEqualTo(1);
        }
    }

    /** FR-029: the same payment voided twice at the same moment is voided once; the other request gets 409. */
    @Test
    void aPaymentVoidedTwiceAtOnceIsVoidedOnce() throws Exception {
        String staff = newStaff();
        long id = newWalkIn(staff, newRoom(), TODAY.plusDays(90), 1);
        HttpResponse<String> paid = send("POST", "/api/v1/bookings/" + id + "/payments", staff, "{\"amount\":1500,\"method\":\"CASH\"}");
        long paymentId = mapper.readTree(paid.body()).get("payment").get("id").asLong();
        String body = "{\"reason\":\"Entered twice\"}";
        List<HttpResponse<String>> res = runTogether(List.of(
                () -> send("POST", "/api/v1/owner/payments/" + paymentId + "/void", ownerCookie, body),
                () -> send("POST", "/api/v1/owner/payments/" + paymentId + "/void", ownerCookie, body)));
        assertThat(res.stream().filter(r -> r.statusCode() == 200).count()).isEqualTo(1);
        HttpResponse<String> loser = res.stream().filter(r -> r.statusCode() != 200).findFirst().orElseThrow();
        assertThat(loser.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(loser.body()).get("code").asText()).isEqualTo("ALREADY_VOIDED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_log WHERE entity = 'PAYMENT' AND entity_id = ? AND action = 'VOID'",
                Integer.class, paymentId)).isEqualTo(1);
    }

    /** The database rule alone (no service code): 10 concurrent inserts, each on its own connection. */
    @Test
    void exclusionConstraintAloneLetsExactlyOneConcurrentInsertThrough() throws Exception {
        long room = newRoom();
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = 'owner@test.local'", Long.class);
        LocalDate in = TODAY.plusDays(35);

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < REQUESTS; i++) {
            String ref = "AJ-9901-%04d".formatted(i + 1);
            tasks.add(() -> {
                try (Connection c = dataSource.getConnection();
                     PreparedStatement ps = c.prepareStatement("""
                             INSERT INTO bookings (reference, room_id, guest_name, guest_mobile, check_in_date,
                                 check_out_date, source, status, nightly_rate, total_amount, created_by)
                             VALUES (?, ?, 'Walk In', '09171234567', ?, ?, 'WALK_IN', 'CONFIRMED', 1500, 3000, ?)""")) {
                    c.setAutoCommit(true);
                    ps.setString(1, ref);
                    ps.setLong(2, room);
                    ps.setDate(3, Date.valueOf(in));
                    ps.setDate(4, Date.valueOf(in.plusDays(2)));
                    ps.setLong(5, userId);
                    ps.executeUpdate();
                    return "saved";
                } catch (SQLException e) {
                    return e.getSQLState();
                }
            });
        }
        List<String> results = runTogether(tasks);
        assertThat(results).as("results %s", results).filteredOn("saved"::equals).hasSize(1);
        // Every other insert is refused by the database: 23P01 exclusion_violation, or 40P01 deadlock_detected when
        // two conflicting inserts wait on each other's uncommitted row and PostgreSQL aborts one of them.
        assertThat(results).as("results %s", results).filteredOn(r -> !"saved".equals(r))
                .hasSize(REQUESTS - 1)
                .allSatisfy(state -> assertThat(state).isIn("23P01", "40P01"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE room_id = ?", Integer.class, room)).isEqualTo(1);
    }
}
