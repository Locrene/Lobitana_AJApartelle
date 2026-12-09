package edu.cit.lobitana.ajapartelle.calendar.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.calendar.service.CalendarEvent;
import io.jsonwebtoken.Jwts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Google Calendar API v3 over plain REST with a service account (FR-047 to FR-051), free tier, no client library:
 * the token request and every Calendar call go through one Spring RestClient with a connect timeout (5 s) and a read
 * timeout (10 s), so a slow or unreachable Google can never hang a worker thread. The service-account assertion is
 * signed with the JWT library the app already uses (RS256), and the access token is kept in memory until shortly
 * before it expires.
 *
 * <p>Sync is off (and {@link #isEnabled()} is false) when GOOGLE_CALENDAR_CREDENTIALS_FILE and GOOGLE_CALENDAR_ID are
 * not both set, or when the key file cannot be read: the app still starts, and outbox rows wait. Nothing secret is
 * ever logged: not the key, the key file's path or contents, the calendar id, or an access token.
 */
@Component
public class GoogleCalendarGateway implements CalendarGateway {
    static final String SCOPE = "https://www.googleapis.com/auth/calendar.events";
    private static final String DEFAULT_TOKEN_URI = "https://oauth2.googleapis.com/token";
    private static final Duration TOKEN_LIFETIME = Duration.ofHours(1);
    private static final Duration TOKEN_MARGIN = Duration.ofMinutes(1);

    private static final Logger log = LoggerFactory.getLogger(GoogleCalendarGateway.class);

    private record ServiceAccount(String clientEmail, PrivateKey key, String keyId, String tokenUri) {}

    private final ServiceAccount account;
    private final String calendarId;
    private final String apiBase;
    private final RestClient http;
    private final Clock clock;

    private String accessToken;
    private Instant accessTokenExpires = Instant.EPOCH;

    public GoogleCalendarGateway(@Value("${app.calendar.credentials-file:}") String credentialsFile,
                                 @Value("${app.calendar.id:}") String calendarId,
                                 @Value("${app.calendar.api-base:https://www.googleapis.com/calendar/v3}") String apiBase,
                                 @Value("${app.calendar.connect-timeout:PT5S}") Duration connectTimeout,
                                 @Value("${app.calendar.read-timeout:PT10S}") Duration readTimeout,
                                 ObjectMapper mapper, Clock clock) {
        this.calendarId = calendarId == null ? "" : calendarId.trim();
        this.apiBase = apiBase.replaceAll("/+$", "");
        this.clock = clock;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        this.http = RestClient.builder().requestFactory(factory).build();
        this.account = load(credentialsFile == null ? "" : credentialsFile.trim(), this.calendarId, mapper);
    }

    private static ServiceAccount load(String file, String calendarId, ObjectMapper mapper) {
        if (file.isEmpty() || calendarId.isEmpty()) {
            log.info("Google Calendar sync is off: GOOGLE_CALENDAR_CREDENTIALS_FILE and GOOGLE_CALENDAR_ID are not both"
                    + " set. Confirmed bookings are queued and sent once both are set and the backend restarts.");
            return null;
        }
        try {
            JsonNode json = mapper.readTree(Files.readString(Path.of(file)));
            String email = json.path("client_email").asText("");
            String pem = json.path("private_key").asText("");
            if (email.isEmpty() || pem.isEmpty()) throw new IllegalArgumentException("missing fields");
            // Drop the PEM armour lines (-----BEGIN/END ... -----) and line breaks, keep the base64 body (PKCS#8).
            byte[] der = Base64.getDecoder().decode(pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", ""));
            PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            String keyId = json.path("private_key_id").asText(null);
            String tokenUri = json.path("token_uri").asText(DEFAULT_TOKEN_URI);
            log.info("Google Calendar sync is on.");
            return new ServiceAccount(email, key, keyId, tokenUri);
        } catch (Exception e) {
            // Class name only: the message could contain the file path or part of the key.
            log.error("Google Calendar sync is off: the service account key file could not be read ({}). Check"
                    + " GOOGLE_CALENDAR_CREDENTIALS_FILE in backend/.env and restart.", e.getClass().getSimpleName());
            return null;
        }
    }

    @Override
    public boolean isEnabled() {
        return account != null;
    }

    @Override
    public void upsert(String eventId, CalendarEvent event) {
        requireEnabled();
        Map<String, Object> body = body(eventId, event);
        try {
            call(() -> http.post().uri(apiBase + "/calendars/{cal}/events?sendUpdates=none", calendarId)
                    .headers(h -> h.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().toBodilessEntity());
        } catch (Conflict alreadyThere) {
            // The event was created by an earlier attempt whose answer got lost: bring it up to date instead.
            call(() -> http.put().uri(apiBase + "/calendars/{cal}/events/{id}?sendUpdates=none", calendarId, eventId)
                    .headers(h -> h.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().toBodilessEntity());
        }
    }

    @Override
    public void delete(String eventId) {
        requireEnabled();
        try {
            call(() -> http.delete().uri(apiBase + "/calendars/{cal}/events/{id}?sendUpdates=none", calendarId, eventId)
                    .headers(h -> h.setBearerAuth(token())).retrieve().toBodilessEntity());
        } catch (CalendarException e) {
            if (!e.reason().equals("HTTP 404") && !e.reason().equals("HTTP 410")) throw e; // already gone: done
        }
    }

    /** All-day event, Asia/Manila dates; "confirmed" also restores an event someone deleted by hand. */
    private static Map<String, Object> body(String eventId, CalendarEvent e) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("id", eventId);
        b.put("summary", e.summary());
        b.put("description", e.description());
        b.put("start", Map.of("date", e.startDate().toString(), "timeZone", "Asia/Manila"));
        b.put("end", Map.of("date", e.endDate().toString(), "timeZone", "Asia/Manila"));
        b.put("status", "confirmed");
        return b;
    }

    private void requireEnabled() {
        if (account == null) throw new CalendarException("Calendar sync is off");
    }

    /** 409 from a create, handled by the caller. */
    private static final class Conflict extends RuntimeException {
        Conflict() { super(null, null, false, false); }
    }

    /** Runs one HTTP call and turns every failure into a short, safe {@link CalendarException}. */
    private void call(Supplier<?> request) {
        try {
            request.get();
        } catch (CalendarException | Conflict e) {
            throw e;
        } catch (RestClientResponseException e) {
            HttpStatusCode code = e.getStatusCode();
            if (code.value() == 409) throw new Conflict();
            if (code.value() == 401) clearToken(); // a fresh token is fetched on the next attempt
            throw new CalendarException("HTTP " + code.value());
        } catch (ResourceAccessException e) {
            throw new CalendarException(e.getCause() instanceof SocketTimeoutException ? "Timeout"
                    : "Network error (" + (e.getCause() == null ? "unknown" : e.getCause().getClass().getSimpleName()) + ")");
        } catch (RuntimeException e) {
            throw new CalendarException(e.getClass().getSimpleName());
        }
    }

    private synchronized void clearToken() {
        accessToken = null;
        accessTokenExpires = Instant.EPOCH;
    }

    /** A service-account access token (OAuth 2.0 JWT bearer grant), reused until a minute before it expires. */
    private synchronized String token() {
        Instant now = clock.instant();
        if (accessToken != null && now.isBefore(accessTokenExpires.minus(TOKEN_MARGIN))) return accessToken;
        var builder = Jwts.builder();
        if (account.keyId() != null) builder.header().keyId(account.keyId()).and();
        String assertion = builder
                .issuer(account.clientEmail())
                .audience().single(account.tokenUri())
                .claim("scope", SCOPE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(TOKEN_LIFETIME)))
                .signWith(account.key(), Jwts.SIG.RS256)
                .compact();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
        form.add("assertion", assertion);
        JsonNode answer;
        try {
            answer = http.post().uri(account.tokenUri()).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                    .retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw new CalendarException("Token request failed (HTTP " + e.getStatusCode().value() + ")");
        } catch (ResourceAccessException e) {
            throw new CalendarException(e.getCause() instanceof SocketTimeoutException ? "Timeout" : "Network error");
        }
        String value = answer == null ? "" : answer.path("access_token").asText("");
        if (value.isEmpty()) throw new CalendarException("Token request failed (no token)");
        accessToken = value;
        accessTokenExpires = now.plusSeconds(answer.path("expires_in").asLong(3600));
        return accessToken;
    }
}
