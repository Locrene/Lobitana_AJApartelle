package edu.cit.lobitana.ajapartelle.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.cit.lobitana.ajapartelle.auth.service.JwtService;
import edu.cit.lobitana.ajapartelle.support.TestApi;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An ended session gets the same 401 UNAUTHORIZED JSON, which the web app turns into "Your session ended. Please sign
 * in again." and a return to the same page after sign-in (hardening, audit 2.2). Covers an expired JWT (FR-042,
 * 8 hours), a token whose signature was changed, and a cookie that is not a JWT at all. Revoked tokens (FR-046) and
 * deactivated accounts (FR-045) are covered in AuthFlowIntegrationTest.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.jwt.secret=" + SessionEndedIntegrationTest.SECRET,
        "app.jwt.expiration-minutes=480",
        "app.owner.email=owner@test.local",
        "app.owner.password=OwnerPass123",
        "app.owner.full-name=Test Owner",
        "app.owner.mobile=09170000000"
})
@AutoConfigureMockMvc
class SessionEndedIntegrationTest {
    static final String SECRET = "test-secret-that-is-definitely-longer-than-32-bytes";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JwtService jwt;

    private ResultActions ownerDashboard(Cookie cookie) throws Exception {
        return mvc.perform(get("/api/v1/owner/dashboard").cookie(cookie));
    }

    private static void expectSessionEnded(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Please sign in to continue."));
    }

    @Test
    void aValidSessionWorks() throws Exception {
        Cookie owner = new TestApi(mvc, mapper).owner();
        ownerDashboard(owner).andExpect(status().isOk());
    }

    @Test
    void anExpiredTokenGets401() throws Exception {
        Cookie owner = new TestApi(mvc, mapper).owner();
        Claims claims = jwt.parse(owner.getValue()).orElseThrow();

        // Same user, role, token version and signing key, but issued 9 hours ago with the 8-hour expiry (FR-042).
        Instant issued = Instant.now().minus(Duration.ofHours(9));
        String expired = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(claims.getSubject())
                .claim("role", claims.get("role"))
                .claim(JwtService.TOKEN_VERSION_CLAIM, claims.get(JwtService.TOKEN_VERSION_CLAIM))
                .issuedAt(Date.from(issued))
                .expiration(Date.from(issued.plus(Duration.ofHours(8))))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        expectSessionEnded(ownerDashboard(new Cookie("AJ_TOKEN", expired)));
        expectSessionEnded(mvc.perform(get("/api/v1/auth/me").cookie(new Cookie("AJ_TOKEN", expired))));
    }

    @Test
    void aTamperedTokenGets401() throws Exception {
        Cookie owner = new TestApi(mvc, mapper).owner();
        String token = owner.getValue();
        char last = token.charAt(token.length() - 2);
        String tampered = token.substring(0, token.length() - 2) + (last == 'A' ? 'B' : 'A') + token.charAt(token.length() - 1);

        expectSessionEnded(ownerDashboard(new Cookie("AJ_TOKEN", tampered)));
    }

    @Test
    void aCookieThatIsNotATokenGets401() throws Exception {
        expectSessionEnded(ownerDashboard(new Cookie("AJ_TOKEN", "not-a-token")));
    }
}
