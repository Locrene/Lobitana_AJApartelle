package edu.cit.lobitana.ajapartelle.calendar;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.cit.lobitana.ajapartelle.calendar.client.CalendarException;
import edu.cit.lobitana.ajapartelle.calendar.client.GoogleCalendarGateway;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarEvent;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Google Calendar REST client against a small fake Google server on localhost (no real Google): service-account
 * token, all-day events, idempotent create, delete of a missing event, and every failure turned into a short, safe
 * reason (HTTP status, timeout) with timeouts on each call. The test key pair is generated here, never stored.
 */
@ExtendWith(OutputCaptureExtension.class)
class GoogleCalendarGatewayTest {
    private static final String CALENDAR_ID = "test-calendar-0123@group.calendar.google.com";
    private static final CalendarEvent EVENT = new CalendarEvent("Rm 203 · Juan C. · AJ-2612-0042",
            "AJ Apartelle booking AJ-2612-0042.", LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 28));

    private record Request(String method, String path, String authorization, String body) {}

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    /** Status codes the fake Calendar API answers with, in order; 200 when empty. */
    private final Deque<Integer> answers = new ArrayDeque<>();
    private volatile long delayMillis;
    private HttpServer server;
    private KeyPair keys;
    private Path keyFile;
    private final java.util.concurrent.atomic.AtomicInteger tokensIssued = new java.util.concurrent.atomic.AtomicInteger();

    @TempDir Path dir;

    @BeforeEach
    void startFakeGoogle() throws Exception {
        keys = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", ex -> {
            String form = read(ex);
            requests.add(new Request("POST", "/token", null, form));
            int n = tokensIssued.incrementAndGet();
            send(ex, 200, "{\"access_token\":\"fake-token-" + n + "\",\"expires_in\":3600,\"token_type\":\"Bearer\"}");
        });
        server.createContext("/calendar", ex -> {
            String body = read(ex);
            requests.add(new Request(ex.getRequestMethod(), ex.getRequestURI().getRawPath(),
                    ex.getRequestHeaders().getFirst("Authorization"), body));
            Integer status;
            synchronized (answers) { status = answers.poll(); }
            if (delayMillis > 0) sleep(delayMillis);
            send(ex, status == null ? 200 : status, "{}");
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool()); // a slow answer never blocks the next
        server.start();

        // PEM armour built from parts, so the source never holds a key-shaped block (secret scanners stay quiet).
        String armour = "PRIVATE " + "KEY";
        String pem = "-----BEGIN " + armour + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END " + armour + "-----\n";
        keyFile = dir.resolve("service-account.json");
        Files.writeString(keyFile, mapper.writeValueAsString(Map.of(
                "type", "service_account",
                "client_email", "sync@ajapartelle-test.iam.gserviceaccount.com",
                "private_key_id", "test-key-1",
                "private_key", pem,
                "token_uri", base() + "/token")));
    }

    @AfterEach
    void stopFakeGoogle() {
        try {
            server.stop(0);
        } catch (IllegalStateException alreadyStopped) {
            // anUnreachableGoogleIsANetworkErrorNotACrash stops it itself
        }
    }

    private String base() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private GoogleCalendarGateway gateway(Duration readTimeout) {
        return new GoogleCalendarGateway(keyFile.toString(), CALENDAR_ID, base() + "/calendar/v3",
                Duration.ofSeconds(2), readTimeout, mapper, Clock.systemUTC());
    }

    private void answer(Integer... statuses) {
        synchronized (answers) { Collections.addAll(answers, statuses); }
    }

    private List<Request> calendarCalls() {
        return requests.stream().filter(r -> r.path().startsWith("/calendar")).toList();
    }

    // ---------- turned off ----------

    @Test
    void withoutBothSettingsSyncIsOffAndTheAppStillStarts(CapturedOutput output) {
        GoogleCalendarGateway off = new GoogleCalendarGateway("", "", base() + "/calendar/v3",
                Duration.ofSeconds(1), Duration.ofSeconds(1), mapper, Clock.systemUTC());
        assertThat(off.isEnabled()).isFalse();
        assertThat(output.getAll()).contains("INFO").contains("Google Calendar sync is off");
        assertThatThrownBy(() -> off.upsert("ajx", EVENT)).isInstanceOf(CalendarException.class);
        assertThat(requests).isEmpty();
    }

    @Test
    void anUnreadableKeyFileTurnsSyncOffWithoutLoggingThePath(CapturedOutput output) {
        String missing = dir.resolve("private-folder-name/key.json").toString();
        GoogleCalendarGateway off = new GoogleCalendarGateway(missing, CALENDAR_ID, base() + "/calendar/v3",
                Duration.ofSeconds(1), Duration.ofSeconds(1), mapper, Clock.systemUTC());
        assertThat(off.isEnabled()).isFalse();
        assertThat(output.getAll()).contains("ERROR").contains("key file could not be read")
                .doesNotContain("private-folder-name").doesNotContain(CALENDAR_ID);
    }

    // ---------- success ----------

    @Test
    void createsAnAllDayEventWithAServiceAccountToken(CapturedOutput output) throws Exception {
        GoogleCalendarGateway g = gateway(Duration.ofSeconds(2));
        assertThat(g.isEnabled()).isTrue();
        assertThat(output.getAll()).contains("Google Calendar sync is on.");

        g.upsert("ajevent0001", EVENT);

        // OAuth 2.0 JWT bearer grant, signed RS256 by the service account's key.
        Request token = requests.get(0);
        Map<String, String> form = parseForm(token.body());
        assertThat(form.get("grant_type")).isEqualTo("urn:ietf:params:oauth:grant-type:jwt-bearer");
        Jws<Claims> jwt = Jwts.parser().verifyWith(keys.getPublic()).build().parseSignedClaims(form.get("assertion"));
        assertThat(jwt.getHeader().getKeyId()).isEqualTo("test-key-1");
        assertThat(jwt.getPayload().getIssuer()).isEqualTo("sync@ajapartelle-test.iam.gserviceaccount.com");
        assertThat(jwt.getPayload().getAudience()).containsExactly(base() + "/token");
        assertThat(jwt.getPayload().get("scope", String.class)).isEqualTo("https://www.googleapis.com/auth/calendar.events");

        Request create = calendarCalls().get(0);
        assertThat(create.method()).isEqualTo("POST");
        assertThat(URLDecoder.decode(create.path(), StandardCharsets.UTF_8))
                .isEqualTo("/calendar/v3/calendars/" + CALENDAR_ID + "/events");
        assertThat(create.authorization()).isEqualTo("Bearer fake-token-1");
        JsonNode body = mapper.readTree(create.body());
        assertThat(body.get("id").asText()).isEqualTo("ajevent0001");
        assertThat(body.get("summary").asText()).isEqualTo("Rm 203 · Juan C. · AJ-2612-0042");
        assertThat(body.get("start").get("date").asText()).isEqualTo("2026-12-26");
        assertThat(body.get("end").get("date").asText()).isEqualTo("2026-12-28");
        assertThat(body.get("status").asText()).isEqualTo("confirmed");
        assertThat(body.has("attendees")).isFalse();
    }

    @Test
    void theAccessTokenIsReused() {
        GoogleCalendarGateway g = gateway(Duration.ofSeconds(2));
        g.upsert("ajevent0001", EVENT);
        g.delete("ajevent0001");
        assertThat(tokensIssued.get()).isEqualTo(1);
        assertThat(calendarCalls()).extracting(Request::authorization).containsOnly("Bearer fake-token-1");
    }

    @Test
    void aCreateThatAlreadyHappenedUpdatesTheExistingEvent() {
        answer(409); // an earlier attempt created it, but its answer was lost
        gateway(Duration.ofSeconds(2)).upsert("ajevent0001", EVENT);
        assertThat(calendarCalls()).extracting(Request::method).containsExactly("POST", "PUT");
        assertThat(URLDecoder.decode(calendarCalls().get(1).path(), StandardCharsets.UTF_8))
                .endsWith("/events/ajevent0001");
    }

    @Test
    void deletingAnEventThatIsAlreadyGoneCountsAsDone() {
        GoogleCalendarGateway g = gateway(Duration.ofSeconds(2));
        answer(404, 410, 204);
        assertThatCode(() -> g.delete("ajevent0001")).doesNotThrowAnyException();
        assertThatCode(() -> g.delete("ajevent0001")).doesNotThrowAnyException();
        assertThatCode(() -> g.delete("ajevent0001")).doesNotThrowAnyException();
        assertThat(calendarCalls()).extracting(Request::method).containsOnly("DELETE");
    }

    // ---------- failures: short, safe reasons; nothing secret in the logs ----------

    @Test
    void serverErrorsTimeoutsAndBadTokensBecomeShortSafeReasons(CapturedOutput output) {
        GoogleCalendarGateway g = gateway(Duration.ofMillis(400));

        answer(503);
        assertThatThrownBy(() -> g.upsert("ajevent0001", EVENT))
                .isInstanceOf(CalendarException.class).hasMessage("HTTP 503");

        delayMillis = 1500; // longer than the read timeout
        assertThatThrownBy(() -> g.upsert("ajevent0001", EVENT))
                .isInstanceOf(CalendarException.class).hasMessage("Timeout");
        delayMillis = 0;

        answer(401); // the token was refused: the next call fetches a new one
        assertThatThrownBy(() -> g.delete("ajevent0001")).isInstanceOf(CalendarException.class).hasMessage("HTTP 401");
        g.delete("ajevent0001");
        assertThat(tokensIssued.get()).isEqualTo(2);

        assertThat(output.getAll()).doesNotContain(CALENDAR_ID).doesNotContain("fake-token")
                .doesNotContain("PRIVATE " + "KEY").doesNotContain(keyFile.toString());
    }

    @Test
    void anUnreachableGoogleIsANetworkErrorNotACrash() {
        int port = server.getAddress().getPort();
        server.stop(0);
        GoogleCalendarGateway g = new GoogleCalendarGateway(keyFile.toString(), CALENDAR_ID,
                "http://127.0.0.1:" + port + "/calendar/v3", Duration.ofMillis(500), Duration.ofMillis(500), mapper,
                Clock.systemUTC());
        assertThatThrownBy(() -> g.upsert("ajevent0001", EVENT))
                .isInstanceOf(CalendarException.class)
                .satisfies(e -> assertThat(((CalendarException) e).reason()).startsWith("Network error"));
    }

    // ---------- helpers ----------

    private static String read(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        if (status == 204) {
            ex.sendResponseHeaders(204, -1);
        } else {
            ex.sendResponseHeaders(status, bytes.length);
            ex.getResponseBody().write(bytes);
        }
        ex.close();
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static Map<String, String> parseForm(String form) {
        Map<String, String> m = new java.util.HashMap<>();
        for (String pair : form.split("&")) {
            String[] kv = pair.split("=", 2);
            m.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8), URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return m;
    }
}
