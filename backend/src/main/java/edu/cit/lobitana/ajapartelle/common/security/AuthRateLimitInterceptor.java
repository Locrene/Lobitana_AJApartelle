package edu.cit.lobitana.ajapartelle.common.security;

import edu.cit.lobitana.ajapartelle.common.error.TooManyRequestsException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.time.Instant;

/**
 * Per-IP limits on the public password endpoints (hardening, ISS-01).
 * <ul>
 *   <li>Sign-in (FR-071): at most 10 <em>failed</em> attempts per 15 minutes. A wrong email or password (401) or an
 *       invalid body (400) counts; a successful sign-in does not. Each attempt takes a slot before the request is
 *       handled, and the slot is given back afterwards unless the answer was 400 or 401, so parallel requests can
 *       never get past the limit.</li>
 *   <li>Forgot password (FR-074): at most 5 requests per hour; every request counts. The per-account limit of
 *       3 reset links per hour still applies.</li>
 * </ul>
 * The address is {@code request.getRemoteAddr()}. X-Forwarded-For is not read here, because any client can send
 * it; behind a trusted reverse proxy, set {@code server.forward-headers-strategy=native} instead.
 */
@Component
public class AuthRateLimitInterceptor implements HandlerInterceptor {
    public static final String LOGIN_PATH = "/api/v1/auth/login";
    public static final String FORGOT_PASSWORD_PATH = "/api/v1/auth/forgot-password";

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimitInterceptor.class);
    private static final String SLOT_KEY = AuthRateLimitInterceptor.class.getName() + ".key";
    private static final String SLOT_AT = AuthRateLimitInterceptor.class.getName() + ".at";

    private final RateLimiter limiter;
    private final int loginMaxFailed;
    private final Duration loginWindow;
    private final int forgotMax;
    private final Duration forgotWindow;

    public AuthRateLimitInterceptor(RateLimiter limiter,
                                    @Value("${app.rate-limit.login.max-failed-attempts}") int loginMaxFailed,
                                    @Value("${app.rate-limit.login.window}") Duration loginWindow,
                                    @Value("${app.rate-limit.forgot-password.max-requests}") int forgotMax,
                                    @Value("${app.rate-limit.forgot-password.window}") Duration forgotWindow) {
        this.limiter = limiter;
        this.loginMaxFailed = loginMaxFailed;
        this.loginWindow = loginWindow;
        this.forgotMax = forgotMax;
        this.forgotWindow = forgotWindow;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equals(request.getMethod())) return true;
        String path = request.getRequestURI();
        if (LOGIN_PATH.equals(path)) {
            String key = "login|" + request.getRemoteAddr();
            RateLimiter.Result result = limiter.acquire(key, loginMaxFailed, loginWindow);
            if (!result.allowed()) refuse("login", "failed sign-in attempts", result.retryAfter());
            request.setAttribute(SLOT_KEY, key);
            request.setAttribute(SLOT_AT, result.recordedAt());
        } else if (FORGOT_PASSWORD_PATH.equals(path)) {
            limiter.tryAcquire("forgot-password|" + request.getRemoteAddr(), forgotMax, forgotWindow)
                    .ifPresent(wait -> refuse("forgot-password", "password reset requests", wait));
        }
        return true;
    }

    /** Sign-in only: a slot counts as a failed attempt only when the answer was 400 or 401. */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (!(request.getAttribute(SLOT_KEY) instanceof String key)
                || !(request.getAttribute(SLOT_AT) instanceof Instant at)) return;
        int status = response.getStatus();
        if (status != 400 && status != 401) limiter.release(key, at);
    }

    private static void refuse(String bucket, String what, Duration wait) {
        // No address or email in the log (RA 10173); the bucket is enough to spot an attack.
        log.warn("Rate limit reached for {}; request refused with 429", bucket);
        long minutes = Math.max(1, (wait.toSeconds() + 59) / 60);
        throw new TooManyRequestsException("Too many " + what + ". Please wait " + minutes
                + (minutes == 1 ? " minute" : " minutes") + " and try again.", wait);
    }
}
