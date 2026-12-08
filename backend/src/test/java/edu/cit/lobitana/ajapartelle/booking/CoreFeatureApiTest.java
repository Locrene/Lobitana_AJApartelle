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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Core feature checks for the guest booking request (FR-006 to FR-009, FR-011, FR-012) through the real API and a
 * real PostgreSQL 16 database: one valid request, one invalid request (400), no sign-in (401), a guest acting on
 * another guest's booking (404, so it does not reveal that the booking exists), a guest calling a staff endpoint (403,
 * FR-044) and a double booking (409, FR-009, NFR-13). Each test checks the status code, the error code and that
 * nothing was saved or changed when the request was refused. The external system failure tests are
 * CalendarSyncIntegrationTest.bookingStillSucceedsWhenGoogleCalendarIsDown (Google Calendar, FR-051, NFR-12) and
 * ProfileAndPasswordIntegrationTest.mailFailureStillReturnsTheSameResponse (Gmail SMTP, FR-074).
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
class CoreFeatureApiTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    private TestApi api;
    private Cookie owner;
    private long room;
    private Account guest;

    @BeforeEach
    void setUp() throws Exception {
        api = new TestApi(mvc, mapper);
        owner = api.owner();
        room = api.newRoom(owner, "1500.00");
        guest = api.newGuest();
    }

    private int bookingsInRoom() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE room_id = ?", Integer.class, room);
    }

    /** Valid request: a signed-in guest asks for 2 free nights and gets a PENDING booking with its total (FR-006, FR-007). */
    @Test
    void createBooking_validRequest_returns201() throws Exception {
        LocalDate checkIn = today().plusDays(3);

        JsonNode b = api.json(api.book(guest.cookie(), room, checkIn, checkIn.plusDays(2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.reference").exists())
                .andExpect(jsonPath("$.nights").value(2))
                .andExpect(jsonPath("$.totalAmount").value(3000.0)));

        assertThat(bookingsInRoom()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT guest_user_id FROM bookings WHERE id = ?", Long.class,
                b.get("id").asLong())).isEqualTo(guest.id());
    }

    /** Invalid request: no check-in or check-out date gives 400 with a message for each field, and saves nothing (FR-007). */
    @Test
    void createBooking_missingDates_returns400() throws Exception {
        api.postJson("/api/v1/bookings", guest.cookie(), """
                {"roomId":%d,"guestName":"Maria Santos","guestMobile":"09171234567"}""".formatted(room))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.checkIn").value("Choose a check-in date"))
                .andExpect(jsonPath("$.fieldErrors.checkOut").value("Choose a check-out date"));

        assertThat(bookingsInRoom()).isZero();
    }

    /** Unauthenticated: without a sign-in cookie, a guest's own bookings are not shown (401, FR-044). */
    @Test
    void getMyBookings_noToken_returns401() throws Exception {
        api.book(guest.cookie(), room, today().plusDays(5), today().plusDays(6)).andExpect(status().isCreated());

        api.get("/api/v1/bookings/mine", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.items").doesNotExist());
    }

    /**
     * Another user's record: a guest cannot cancel another guest's booking. The answer is 404, the same as for a
     * booking that does not exist, so it does not reveal that the booking exists (FR-012); the booking is unchanged.
     */
    @Test
    void cancelBooking_otherGuest_returns404() throws Exception {
        long id = api.json(api.book(guest.cookie(), room, today().plusDays(7), today().plusDays(8))
                .andExpect(status().isCreated())).get("id").asLong();
        Account otherGuest = api.newGuest();

        api.postJson("/api/v1/bookings/" + id + "/cancel", otherGuest.cookie(), "{}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_FOUND"));

        assertThat(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id))
                .isEqualTo("PENDING");
    }

    /** Wrong role: a signed-in guest cannot open the staff booking list (403, FR-044, NFR-05). */
    @Test
    void staffEndpoint_asGuest_returns403() throws Exception {
        api.get("/api/v1/staff/bookings", guest.cookie())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.items").doesNotExist());
    }

    /** Double booking: a second request for overlapping nights in the same room gets 409 and is not saved (FR-009, NFR-13). */
    @Test
    void doubleBooking_returns409() throws Exception {
        LocalDate checkIn = today().plusDays(10);
        api.book(guest.cookie(), room, checkIn, checkIn.plusDays(3)).andExpect(status().isCreated());
        Account secondGuest = api.newGuest();

        api.book(secondGuest.cookie(), room, checkIn.plusDays(2), checkIn.plusDays(4))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_NOT_AVAILABLE"));

        assertThat(bookingsInRoom()).isEqualTo(1);
    }
}
