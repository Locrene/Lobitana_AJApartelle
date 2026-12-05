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
import java.util.ArrayList;
import java.util.List;

import static edu.cit.lobitana.ajapartelle.support.TestApi.today;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Paged booking lists (hardening, audit 2.3): GET /staff/bookings and GET /bookings/mine return
 * {items, page, size, totalItems, totalPages}, default size 20, at most 100, in a stable order. A guest only ever
 * sees his or her own bookings on every page (FR-011), and the My Bookings tabs and their counts (from
 * /guest/dashboard) stay right however many pages there are.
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
class BookingPagingIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;

    private TestApi api;
    private TestBookings data;
    private Cookie owner;
    private Account staff;

    @BeforeEach
    void setUp() throws Exception {
        api = new TestApi(mvc, mapper);
        data = new TestBookings(jdbc, "AJ-9907-");
        owner = api.owner();
        staff = api.newStaff(owner);
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        page.get("items").forEach(b -> ids.add(b.get("id").asLong()));
        return ids;
    }

    private static List<LocalDate> checkIns(JsonNode page) {
        List<LocalDate> dates = new ArrayList<>();
        page.get("items").forEach(b -> dates.add(LocalDate.parse(b.get("checkIn").asText())));
        return dates;
    }

    // ---------- staff booking list ----------

    @Test
    void staffListIsPagedWithDefaultSize20InCheckInOrder() throws Exception {
        long room = api.newRoom(owner, "1000");
        LocalDate base = today().plusDays(200);
        List<Long> inserted = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            inserted.add(data.insert(room, staff.id(), "CONFIRMED", base.plusDays(2L * i), base.plusDays(2L * i + 1)));
        }
        String range = "from=%s&to=%s".formatted(base, base.plusDays(60));

        JsonNode first = api.json(api.get("/api/v1/staff/bookings?" + range, staff.cookie()).andExpect(status().isOk()));
        assertThat(first.get("page").asInt()).isZero();
        assertThat(first.get("size").asInt()).isEqualTo(20);
        assertThat(first.get("totalItems").asLong()).isEqualTo(25);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(first.get("items").size()).isEqualTo(20);

        JsonNode second = api.json(api.get("/api/v1/staff/bookings?page=1&" + range, staff.cookie()));
        assertThat(second.get("page").asInt()).isEqualTo(1);
        assertThat(second.get("items").size()).isEqualTo(5);

        // Same order as before paging: check-in date ascending, and the second page continues the first.
        List<Long> all = new ArrayList<>(ids(first));
        all.addAll(ids(second));
        assertThat(all).containsExactlyElementsOf(inserted);
        List<LocalDate> dates = new ArrayList<>(checkIns(first));
        dates.addAll(checkIns(second));
        assertThat(dates).isSorted();

        JsonNode beyond = api.json(api.get("/api/v1/staff/bookings?page=2&" + range, staff.cookie()));
        assertThat(beyond.get("items").size()).isZero();
        assertThat(beyond.get("totalItems").asLong()).isEqualTo(25);

        JsonNode big = api.json(api.get("/api/v1/staff/bookings?size=100&" + range, staff.cookie()));
        assertThat(big.get("items").size()).isEqualTo(25);
        assertThat(big.get("totalPages").asInt()).isEqualTo(1);
    }

    @Test
    void pageAndSizeOutOfRangeGive400WithFieldErrors() throws Exception {
        Account guest = api.newGuest();
        for (String path : List.of("/api/v1/staff/bookings", "/api/v1/bookings/mine")) {
            Cookie who = path.contains("staff") ? staff.cookie() : guest.cookie();
            api.get(path + "?size=101", who).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.fieldErrors.size").value("Page size must be 1 to 100."));
            api.get(path + "?size=0", who).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.size").exists());
            api.get(path + "?page=-1", who).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.page").value("Page must be 0 or more."));
            api.get(path + "?page=-1&size=500", who).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.page").exists())
                    .andExpect(jsonPath("$.fieldErrors.size").exists());
            api.get(path + "?page=abc", who).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.page").exists());
            api.get(path + "?size=100", who).andExpect(status().isOk());
        }
        api.get("/api/v1/bookings/mine?tab=later", guest.cookie()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.tab").value("Tab must be upcoming, past or cancelled."));
    }

    // ---------- a guest's own bookings ----------

    @Test
    void aGuestSeesOnlyOwnBookingsOnEveryPage() throws Exception {
        Account guest = api.newGuest();
        Account other = api.newGuest();
        long room = api.newRoom(owner, "1000");
        LocalDate base = today().plusDays(30);
        List<Long> mine = new ArrayList<>();
        for (int i = 0; i < 23; i++) {
            mine.add(data.insert(room, guest.id(), guest.id(), "CONFIRMED", base.plusDays(2L * i), base.plusDays(2L * i + 1), null));
        }
        List<Long> theirs = List.of(
                data.insert(room, other.id(), other.id(), "CONFIRMED", base.plusDays(100), base.plusDays(101), null),
                data.insert(room, other.id(), other.id(), "CONFIRMED", base.plusDays(102), base.plusDays(103), null));

        List<Long> seen = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            JsonNode p = api.json(api.get("/api/v1/bookings/mine?size=10&page=" + page, guest.cookie())
                    .andExpect(status().isOk()));
            assertThat(p.get("totalItems").asLong()).isEqualTo(23);
            assertThat(p.get("totalPages").asInt()).isEqualTo(3);
            seen.addAll(ids(p));
        }
        // Every one of the guest's bookings exactly once, newest first, and none of the other guest's.
        assertThat(seen).hasSize(23).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(mine)
                .doesNotContainAnyElementsOf(theirs);
        assertThat(seen).isSortedAccordingTo((a, b) -> Long.compare(b, a));

        JsonNode otherPage = api.json(api.get("/api/v1/bookings/mine", other.cookie()));
        assertThat(otherPage.get("totalItems").asLong()).isEqualTo(2);
        assertThat(ids(otherPage)).containsExactlyInAnyOrderElementsOf(theirs);
    }

    @Test
    void tabsFilterAcrossPagesAndTheDashboardCountsThem() throws Exception {
        Account guest = api.newGuest();
        long roomA = api.newRoom(owner, "1000");
        long roomB = api.newRoom(owner, "1000");
        LocalDate t = today();
        long g = guest.id();
        // Upcoming: checked in now, and confirmed or pending stays still to come (soonest first).
        long staying = data.insert(roomA, g, g, "CHECKED_IN", t.minusDays(1), t.plusDays(1), null);
        long soon = data.insert(roomA, g, g, "CONFIRMED", t.plusDays(3), t.plusDays(4), null);
        long later = data.insert(roomA, g, g, "PENDING", t.plusDays(10), t.plusDays(11), t.plusDays(1).atStartOfDay(TestApi.MANILA).toOffsetDateTime());
        long latest = data.insert(roomA, g, g, "CONFIRMED", t.plusDays(20), t.plusDays(21), null);
        // Past: checked out, and a confirmed stay whose check-out date has passed (latest check-in first).
        long pastOld = data.insert(roomB, g, g, "CHECKED_OUT", t.minusDays(30), t.minusDays(28), null);
        long pastNoShow = data.insert(roomB, g, g, "CONFIRMED", t.minusDays(10), t.minusDays(9), null);
        long pastRecent = data.insert(roomB, g, g, "CHECKED_OUT", t.minusDays(5), t.minusDays(3), null);
        // Cancelled: cancelled, declined or expired.
        long cancelled = data.insert(roomB, g, g, "CANCELLED", t.plusDays(40), t.plusDays(41), null);
        long declined = data.insert(roomB, g, g, "DECLINED", t.plusDays(50), t.plusDays(51), null);
        long expired = data.insert(roomB, g, g, "EXPIRED", t.plusDays(60), t.plusDays(61), null);

        JsonNode tabs = api.json(api.get("/api/v1/guest/dashboard", guest.cookie()).andExpect(status().isOk()))
                .get("bookings").get("tabs");
        assertThat(tabs.get("upcoming").asLong()).isEqualTo(4);
        assertThat(tabs.get("past").asLong()).isEqualTo(3);
        assertThat(tabs.get("cancelled").asLong()).isEqualTo(3);

        JsonNode up0 = api.json(api.get("/api/v1/bookings/mine?tab=upcoming&size=2", guest.cookie()));
        JsonNode up1 = api.json(api.get("/api/v1/bookings/mine?tab=upcoming&size=2&page=1", guest.cookie()));
        assertThat(up0.get("totalItems").asLong()).isEqualTo(4);
        List<Long> upcoming = new ArrayList<>(ids(up0));
        upcoming.addAll(ids(up1));
        assertThat(upcoming).containsExactly(staying, soon, later, latest);

        JsonNode past = api.json(api.get("/api/v1/bookings/mine?tab=past", guest.cookie()));
        assertThat(ids(past)).containsExactly(pastRecent, pastNoShow, pastOld);

        JsonNode ended = api.json(api.get("/api/v1/bookings/mine?tab=cancelled&size=2", guest.cookie()));
        assertThat(ended.get("totalItems").asLong()).isEqualTo(3);
        assertThat(ended.get("totalPages").asInt()).isEqualTo(2);
        assertThat(ids(ended)).containsExactly(expired, declined);
        assertThat(ids(api.json(api.get("/api/v1/bookings/mine?tab=cancelled&size=2&page=1", guest.cookie()))))
                .containsExactly(cancelled);

        // Without a tab: all ten, newest first.
        assertThat(api.json(api.get("/api/v1/bookings/mine", guest.cookie())).get("totalItems").asLong()).isEqualTo(10);
    }
}
