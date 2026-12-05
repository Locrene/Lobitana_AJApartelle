package edu.cit.lobitana.ajapartelle.auth;

import edu.cit.lobitana.ajapartelle.support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Per-IP limits on the public password endpoints (hardening, ISS-01): sign-in at most 10 failed attempts per
 * 15 minutes (a successful sign-in does not count), forgot password at most 5 requests per hour (every request counts).
 * Over the limit: 429 TOO_MANY_REQUESTS in the usual {code, message, fieldErrors} format with a Retry-After header.
 * The real limits are set here, because the test-only config raises them for the other integration tests.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-that-is-definitely-longer-than-32-bytes",
        "app.jwt.expiration-minutes=480",
        "app.owner.email=owner@test.local",
        "app.owner.password=OwnerPass123",
        "app.owner.full-name=Test Owner",
        "app.owner.mobile=09170000000",
        "app.rate-limit.login.max-failed-attempts=10",
        "app.rate-limit.login.window=PT15M",
        "app.rate-limit.forgot-password.max-requests=5",
        "app.rate-limit.forgot-password.window=PT1H"
})
@AutoConfigureMockMvc
class RateLimitIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @TestConfiguration
    static class SettableClock {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now(), ZoneId.of("Asia/Manila"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired MutableClock clock;
    @MockBean JavaMailSender mail;

    private ResultActions login(String ip, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .with(r -> { r.setRemoteAddr(ip); return r; })
                .content("{\"email\":\"owner@test.local\",\"password\":\"%s\"}".formatted(password)));
    }

    private ResultActions forgot(String ip) throws Exception {
        return mvc.perform(post("/api/v1/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
                .with(r -> { r.setRemoteAddr(ip); return r; })
                .content("{\"email\":\"nobody@test.local\"}"));
    }

    @Test
    void signInIsLimitedTo10FailedAttemptsPer15MinutesPerAddress() throws Exception {
        String ip = "203.0.113.10";
        for (int i = 0; i < 10; i++) {
            login(ip, "WrongPass123").andExpect(status().isUnauthorized());
        }

        // After 10 failures the next attempt is refused before the password is checked, even when it is correct.
        String retryAfter = login(ip, "OwnerPass123")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.message").value("Too many failed sign-in attempts. Please wait 15 minutes and try again."))
                .andExpect(jsonPath("$.fieldErrors").hasJsonPath())
                .andReturn().getResponse().getHeader(HttpHeaders.RETRY_AFTER);
        assertThat(Long.parseLong(retryAfter)).isBetween(1L, 900L);

        // Another address is not affected.
        login("203.0.113.11", "OwnerPass123").andExpect(status().isOk());

        // Once the window has passed, the first address may try again.
        clock.advance(Duration.ofMinutes(15));
        login(ip, "OwnerPass123").andExpect(status().isOk());
    }

    @Test
    void successfulSignInsDoNotUseUpTheLimit() throws Exception {
        String ip = "203.0.113.15";
        for (int i = 0; i < 15; i++) {
            login(ip, "OwnerPass123").andExpect(status().isOk());
        }
        // 9 failures, then a success: the success neither counts nor clears the earlier failures.
        for (int i = 0; i < 9; i++) {
            login(ip, "WrongPass123").andExpect(status().isUnauthorized());
        }
        login(ip, "OwnerPass123").andExpect(status().isOk());
        login(ip, "WrongPass123").andExpect(status().isUnauthorized()); // the 10th failure
        login(ip, "OwnerPass123").andExpect(status().isTooManyRequests());
    }

    @Test
    void invalidSignInRequestsCountToo() throws Exception {
        String ip = "203.0.113.20";
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .with(r -> { r.setRemoteAddr(ip); return r; })
                            .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                    .andExpect(status().isBadRequest());
        }
        login(ip, "OwnerPass123").andExpect(status().isTooManyRequests());
    }

    @Test
    void forgotPasswordIsLimitedTo5RequestsPerHourPerAddress() throws Exception {
        String ip = "203.0.113.30";
        for (int i = 0; i < 5; i++) {
            forgot(ip).andExpect(status().isOk());
        }

        String retryAfter = forgot(ip)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.message").value("Too many password reset requests. Please wait 60 minutes and try again."))
                .andExpect(jsonPath("$.fieldErrors").hasJsonPath())
                .andReturn().getResponse().getHeader(HttpHeaders.RETRY_AFTER);
        assertThat(Long.parseLong(retryAfter)).isBetween(1L, 3600L);

        forgot("203.0.113.31").andExpect(status().isOk());

        clock.advance(Duration.ofHours(1));
        forgot(ip).andExpect(status().isOk());
    }

    @Test
    void otherAuthEndpointsAreNotLimited() throws Exception {
        String ip = "203.0.113.40";
        for (int i = 0; i < 12; i++) {
            mvc.perform(post("/api/v1/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                            .with(r -> { r.setRemoteAddr(ip); return r; })
                            .content("{\"token\":\"x\",\"newPassword\":\"Secret123\",\"confirmPassword\":\"Secret123\"}"))
                    .andExpect(status().isBadRequest());
        }
    }
}
