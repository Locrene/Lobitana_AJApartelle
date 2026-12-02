package edu.cit.lobitana.ajapartelle.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Shared steps for MockMvc integration tests: accounts, rooms and bookings through the real API. */
public class TestApi {
    public static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    public static final String OWNER_EMAIL = "owner@test.local";
    public static final String OWNER_PASSWORD = "OwnerPass123";
    /** Properties every integration test context uses, so the seeded owner exists. */
    public static final String[] PROPERTIES = {
            "app.jwt.secret=test-secret-that-is-definitely-longer-than-32-bytes",
            "app.jwt.expiration-minutes=480",
            "app.owner.email=" + OWNER_EMAIL,
            "app.owner.password=" + OWNER_PASSWORD,
            "app.owner.full-name=Test Owner",
            "app.owner.mobile=09170000000"
    };

    private final MockMvc mvc;
    private final ObjectMapper mapper;

    public TestApi(MockMvc mvc, ObjectMapper mapper) {
        this.mvc = mvc;
        this.mapper = mapper;
    }

    public static LocalDate today() {
        return LocalDate.now(MANILA);
    }

    public static String unique(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
    }

    public JsonNode json(ResultActions actions) throws Exception {
        String body = actions.andReturn().getResponse().getContentAsString();
        return body.isEmpty() ? null : mapper.readTree(body);
    }

    public Cookie login(String email, String password) throws Exception {
        String setCookie = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);
        return new Cookie("AJ_TOKEN", setCookie.substring("AJ_TOKEN=".length(), setCookie.indexOf(';')));
    }

    public Cookie owner() throws Exception {
        return login(OWNER_EMAIL, OWNER_PASSWORD);
    }

    /** A new GUEST account (registered through the API), signed in. */
    public Account newGuest() throws Exception {
        String email = unique("guest-").toLowerCase(Locale.ROOT) + "@test.local";
        JsonNode created = json(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Maria Santos","email":"%s","mobileNumber":"09171234567",
                                 "password":"Secret123","confirmPassword":"Secret123"}""".formatted(email)))
                .andExpect(status().isCreated()));
        return new Account(created.get("id").asLong(), email, login(email, "Secret123"));
    }

    /** A new STAFF account added by the owner, signed in. */
    public Account newStaff(Cookie owner) throws Exception {
        String email = unique("staff-").toLowerCase(Locale.ROOT) + "@test.local";
        JsonNode created = json(mvc.perform(post("/api/v1/owner/staff").cookie(owner).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Front Desk","email":"%s","mobileNumber":"09181234567","password":"Staff1234"}"""
                                .formatted(email)))
                .andExpect(status().isCreated()));
        return new Account(created.get("id").asLong(), email, login(email, "Staff1234"));
    }

    public ResultActions postJson(String path, Cookie cookie, String body) throws Exception {
        var req = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(cookie == null ? req : req.cookie(cookie));
    }

    public ResultActions putJson(String path, Cookie cookie, String body) throws Exception {
        var req = put(path).contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(cookie == null ? req : req.cookie(cookie));
    }

    public ResultActions get(String path, Cookie cookie) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path);
        return mvc.perform(cookie == null ? req : req.cookie(cookie));
    }

    public long createRoomType(Cookie owner, String name, String rate) throws Exception {
        JsonNode t = json(postJson("/api/v1/owner/room-types", owner, """
                {"name":"%s","description":"Queen bed, air-conditioned","capacity":2,"nightlyRate":%s}"""
                .formatted(name, rate)).andExpect(status().isCreated()));
        return t.get("id").asLong();
    }

    public long createRoom(Cookie owner, String roomNumber, long roomTypeId) throws Exception {
        JsonNode r = json(postJson("/api/v1/owner/rooms", owner, """
                {"roomNumber":"%s","roomTypeId":%d}""".formatted(roomNumber, roomTypeId))
                .andExpect(status().isCreated()));
        return r.get("id").asLong();
    }

    /** A new active room of a new room type with the given nightly rate. */
    public long newRoom(Cookie owner, String rate) throws Exception {
        return createRoom(owner, unique("R"), createRoomType(owner, unique("Type "), rate));
    }

    public ResultActions book(Cookie guest, long roomId, LocalDate checkIn, LocalDate checkOut) throws Exception {
        return postJson("/api/v1/bookings", guest, """
                {"roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"Maria Santos","guestMobile":"09171234567"}"""
                .formatted(roomId, checkIn, checkOut));
    }

    /** A walk-in booking recorded by staff (FR-017). */
    public ResultActions walkIn(Cookie staff, long roomId, LocalDate checkIn, LocalDate checkOut) throws Exception {
        return postJson("/api/v1/bookings/walk-in", staff, """
                {"source":"WALK_IN","roomId":%d,"checkIn":"%s","checkOut":"%s","guestName":"Juan Dela Cruz","guestMobile":"09181234567"}"""
                .formatted(roomId, checkIn, checkOut));
    }

    /** POST without a body, e.g. confirm or check-in. */
    public ResultActions action(String path, Cookie cookie) throws Exception {
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path);
        return mvc.perform(cookie == null ? req : req.cookie(cookie));
    }

    public record Account(long id, String email, Cookie cookie) {}
}
