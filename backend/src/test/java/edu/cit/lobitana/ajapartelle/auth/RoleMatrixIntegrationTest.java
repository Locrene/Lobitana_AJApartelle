package edu.cit.lobitana.ajapartelle.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.support.TestApi;
import jakarta.servlet.http.Cookie;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static edu.cit.lobitana.ajapartelle.support.TestApi.unique;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * FR-044 / NFR-05: every endpoint checks the role against Appendix F. Signed-out callers get 401, wrong roles
 * get 403 FORBIDDEN even with an invalid body (the role check comes before validation), and nothing changes.
 * Skipped automatically when Docker is not available; it always runs in CI (NFR-26).
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-that-is-definitely-longer-than-32-bytes",
        "app.jwt.expiration-minutes=480",
        "app.owner.email=owner@test.local",
        "app.owner.password=OwnerPass123",
        "app.owner.full-name=Test Owner",
        "app.owner.mobile=09170000000"
})
@AutoConfigureMockMvc
class RoleMatrixIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    TestApi api;
    Map<String, Cookie> signedIn;

    private static final String ANON = "ANONYMOUS";
    private static final Set<String> PUBLIC = Set.of(ANON, "GUEST", "STAFF", "OWNER");
    private static final Set<String> ANY_SIGNED_IN = Set.of("GUEST", "STAFF", "OWNER");
    private static final Set<String> GUEST = Set.of("GUEST");
    private static final Set<String> STAFF_OR_OWNER = Set.of("STAFF", "OWNER");
    private static final Set<String> OWNER = Set.of("OWNER");

    record Case(HttpMethod method, String path, String body, Set<String> allowed) {}

    @BeforeEach
    void setUp() throws Exception {
        api = new TestApi(mvc, mapper);
        Cookie owner = api.owner();
        signedIn = new LinkedHashMap<>();
        signedIn.put(ANON, null);
        signedIn.put("GUEST", api.newGuest().cookie());
        signedIn.put("STAFF", api.newStaff(owner).cookie());
        signedIn.put("OWNER", owner);
    }

    private MockHttpServletResponse call(Case c, Cookie cookie) throws Exception {
        MockHttpServletRequestBuilder req = request(c.method(), c.path());
        if (c.body() != null) req.contentType(MediaType.APPLICATION_JSON).content(c.body());
        if (cookie != null) req.cookie(cookie);
        return mvc.perform(req).andReturn().getResponse();
    }

    @Test
    void everyEndpointFollowsAppendixF() throws Exception {
        LocalDate d = today();
        String search = "/api/v1/rooms/availability?checkIn=%s&checkOut=%s".formatted(d.plusDays(1), d.plusDays(2));
        // Invalid bodies on purpose: allowed roles get 400/404, forbidden roles must still get 403.
        List<Case> cases = List.of(
                new Case(HttpMethod.GET, "/api/v1/rooms", null, PUBLIC),
                new Case(HttpMethod.GET, search, null, PUBLIC),
                new Case(HttpMethod.GET, "/api/v1/auth/me", null, ANY_SIGNED_IN),
                new Case(HttpMethod.GET, "/api/v1/me/profile", null, ANY_SIGNED_IN),
                new Case(HttpMethod.POST, "/api/v1/bookings", "{}", GUEST),
                new Case(HttpMethod.GET, "/api/v1/bookings/mine", null, GUEST),
                new Case(HttpMethod.POST, "/api/v1/bookings/999999/cancel", "{}", ANY_SIGNED_IN),
                new Case(HttpMethod.GET, "/api/v1/guest/dashboard", null, GUEST),
                new Case(HttpMethod.GET, "/api/v1/staff/dashboard", null, STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/staff/today", null, STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/staff/bookings", null, STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/staff/rooms", null, STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/bookings/999999", null, STAFF_OR_OWNER),
                new Case(HttpMethod.POST, "/api/v1/bookings/walk-in", "{}", STAFF_OR_OWNER),
                new Case(HttpMethod.POST, "/api/v1/bookings/999999/confirm", null, STAFF_OR_OWNER),
                new Case(HttpMethod.POST, "/api/v1/bookings/999999/decline", "{}", STAFF_OR_OWNER),
                new Case(HttpMethod.POST, "/api/v1/bookings/999999/check-in", null, STAFF_OR_OWNER),
                new Case(HttpMethod.POST, "/api/v1/bookings/999999/check-out", "{}", STAFF_OR_OWNER),
                new Case(HttpMethod.PATCH, "/api/v1/rooms/999999/status", "{}", STAFF_OR_OWNER),
                new Case(HttpMethod.PATCH, "/api/v1/bookings/999999", "{}", STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/owner/reports/monthly?month=2026-11", null, OWNER),
                new Case(HttpMethod.POST, "/api/v1/owner/payments/999999/void", "{}", OWNER),
                new Case(HttpMethod.GET, "/api/v1/owner/audit", null, OWNER),
                new Case(HttpMethod.GET, "/api/v1/owner/outbox", null, OWNER), // calendar sync list (FR-051)
                new Case(HttpMethod.GET, "/api/v1/staff/rooms/board", null, STAFF_OR_OWNER),
                new Case(HttpMethod.POST, "/api/v1/bookings/999999/payments", "{}", STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/bookings/999999/payments", null, STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/expense-categories", null, STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/expenses", null, STAFF_OR_OWNER),
                new Case(HttpMethod.POST, "/api/v1/expenses", "{}", STAFF_OR_OWNER),
                new Case(HttpMethod.GET, "/api/v1/owner/dashboard", null, OWNER),
                new Case(HttpMethod.GET, "/api/v1/owner/staff", null, OWNER),
                new Case(HttpMethod.POST, "/api/v1/owner/staff", "{}", OWNER),
                new Case(HttpMethod.PATCH, "/api/v1/owner/staff/999999", "{}", OWNER),
                new Case(HttpMethod.GET, "/api/v1/owner/room-types", null, OWNER),
                new Case(HttpMethod.POST, "/api/v1/owner/room-types", "{}", OWNER),
                new Case(HttpMethod.PUT, "/api/v1/owner/room-types/999999", "{}", OWNER),
                new Case(HttpMethod.GET, "/api/v1/owner/rooms", null, OWNER),
                new Case(HttpMethod.POST, "/api/v1/owner/rooms", "{}", OWNER),
                new Case(HttpMethod.PUT, "/api/v1/owner/rooms/999999", "{}", OWNER));

        SoftAssertions soft = new SoftAssertions();
        for (Case c : cases) {
            for (var who : signedIn.entrySet()) {
                MockHttpServletResponse res = call(c, who.getValue());
                String label = c.method() + " " + c.path() + " as " + who.getKey();
                if (c.allowed().contains(who.getKey())) {
                    soft.assertThat(res.getStatus()).as(label).isNotIn(401, 403);
                } else if (who.getValue() == null) {
                    soft.assertThat(res.getStatus()).as(label).isEqualTo(401);
                } else {
                    soft.assertThat(res.getStatus()).as(label).isEqualTo(403);
                    soft.assertThat(res.getContentAsString()).as(label).contains("\"code\":\"FORBIDDEN\"");
                }
            }
        }
        soft.assertAll();
    }

    @Test
    void forbiddenWritesChangeNothing() throws Exception {
        Cookie owner = signedIn.get("OWNER");
        long typeId = api.createRoomType(owner, unique("Matrix "), "1000");
        long room = api.createRoom(owner, unique("M"), typeId);
        int types = jdbc.queryForObject("SELECT COUNT(*) FROM room_types", Integer.class);
        int rooms = jdbc.queryForObject("SELECT COUNT(*) FROM rooms", Integer.class);
        int bookings = jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class);

        String validType = """
                {"name":"%s","capacity":2,"nightlyRate":999}""".formatted(unique("Forbidden "));
        String validBooking = """
                {"roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"Staff Person","guestMobile":"09171234567"}"""
                .formatted(room, today().plusDays(3), today().plusDays(4));
        for (String role : List.of("GUEST", "STAFF")) {
            Cookie c = signedIn.get(role);
            api.postJson("/api/v1/owner/room-types", c, validType).andExpect(status().isForbidden());
            api.putJson("/api/v1/owner/room-types/" + typeId, c, validType).andExpect(status().isForbidden());
            api.putJson("/api/v1/owner/rooms/" + room, c, """
                    {"roomNumber":"ZZ1","roomTypeId":%d,"active":false}""".formatted(typeId)).andExpect(status().isForbidden());
        }
        for (String role : List.of("STAFF", "OWNER")) {
            api.postJson("/api/v1/bookings", signedIn.get(role), validBooking)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        // Guests cannot record walk-ins, change room status, or act on bookings as staff.
        Cookie guest = signedIn.get("GUEST");
        api.postJson("/api/v1/bookings/walk-in", guest, """
                {"source":"WALK_IN","roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"Walk In","guestMobile":"09171234567"}"""
                .formatted(room, today().plusDays(3), today().plusDays(4))).andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/v1/rooms/" + room + "/status")
                        .cookie(guest).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLEANING\"}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT status FROM rooms WHERE id = ?", String.class, room)).isEqualTo("AVAILABLE");
        // Guests cannot record payments or expenses (Appendix F), even with a valid body.
        long walkIn = api.json(api.walkIn(signedIn.get("STAFF"), room, today().plusDays(6), today().plusDays(7))
                .andExpect(status().isCreated())).get("id").asLong();
        api.postJson("/api/v1/bookings/" + walkIn + "/payments", guest, "{\"amount\":100,\"method\":\"CASH\"}")
                .andExpect(status().isForbidden());
        api.postJson("/api/v1/expenses", guest, "{\"categoryId\":1,\"amount\":100,\"description\":\"Soap\"}")
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payments", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM expenses", Integer.class)).isZero();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM room_types", Integer.class)).isEqualTo(types);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM rooms", Integer.class)).isEqualTo(rooms);
        // Only the staff walk-in made above for the payment check was added.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class)).isEqualTo(bookings + 1);
        assertThat(jdbc.queryForObject("SELECT active FROM rooms WHERE id = ?", Boolean.class, room)).isTrue();
        assertThat(jdbc.queryForObject("SELECT nightly_rate FROM room_types WHERE id = ?", java.math.BigDecimal.class, typeId))
                .isEqualByComparingTo("1000");
    }

    @Test
    void newEndpointsAreDocumentedInOpenApi() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/rooms'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/rooms/availability'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/mine'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{id}/cancel'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/room-types'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/room-types'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/room-types/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/rooms'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/rooms'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/rooms/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/api/v1/staff/today'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/staff/bookings'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/staff/rooms'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{id}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/walk-in'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{id}/confirm'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{id}/decline'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{id}/check-in'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{id}/check-out'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/rooms/{id}/status'].patch").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{bookingId}/payments'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{bookingId}/payments'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/expense-categories'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/expenses'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/expenses'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/bookings/{id}'].patch").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/reports/monthly'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/payments/{id}/void'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/owner/audit'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/staff/rooms/board'].get").exists());
    }
}
