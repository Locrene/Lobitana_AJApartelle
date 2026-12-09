package edu.cit.lobitana.ajapartelle.common.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * Base address of the web app, used in password reset links (FR-074, ISS-03). Read once at startup from
 * APP_FRONTEND_URL ({@code app.frontend-url}):
 * <ul>
 *   <li>It must be an absolute http or https address with a host and no user name, query or #fragment; otherwise
 *       the backend stops at startup with a clear message, instead of emailing broken links.</li>
 *   <li>Trailing slashes are removed, so a link never contains "//reset-password".</li>
 *   <li>When it is not set, or points to this computer (localhost, 127.x, ::1, 0.0.0.0), one WARNING says reset links
 *       will only open on this computer and how to set APP_FRONTEND_URL.</li>
 * </ul>
 * The address is not a secret; it is logged only after it has been checked to hold no user name or password.
 */
@Component
public class FrontendUrl {
    static final String DEFAULT = "http://localhost:5173";
    static final String LOCAL_ONLY_WARNING = "Password reset links will only open on this computer.";

    private static final Logger log = LoggerFactory.getLogger(FrontendUrl.class);
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "0.0.0.0", "::1", "[::1]");

    private final String base;
    private final boolean localOnly;

    public FrontendUrl(@Value("${app.frontend-url:}") String configured) {
        String raw = configured == null ? "" : configured.trim();
        boolean missing = raw.isEmpty();
        String value = missing ? DEFAULT : raw;

        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            throw invalid();
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null
                || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw invalid();
        }

        this.base = value.replaceAll("/+$", "");
        this.localOnly = missing || isThisComputer(uri.getHost());
        if (localOnly) {
            log.warn("{} {} To open them on another device, such as a phone on the same Wi-Fi, set APP_FRONTEND_URL to"
                    + " an address that device can reach, for example http://192.168.1.10:5173, and restart the backend.",
                    missing ? "APP_FRONTEND_URL is not set, so " + DEFAULT + " is used." : "APP_FRONTEND_URL is " + base + ".",
                    LOCAL_ONLY_WARNING);
        }
    }

    /** The web app's base address without a trailing slash, e.g. {@code http://192.168.1.10:5173}. */
    public String base() {
        return base;
    }

    /** True when reset links will only open on the computer running the backend. */
    public boolean isLocalOnly() {
        return localOnly;
    }

    private static boolean isThisComputer(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        return LOCAL_HOSTS.contains(h) || h.endsWith(".localhost") || h.startsWith("127.");
    }

    /** The bad value is not repeated: it could hold a user name and password. */
    private static IllegalStateException invalid() {
        return new IllegalStateException("APP_FRONTEND_URL must be an http or https address of the web app, such as"
                + " http://192.168.1.10:5173 (no user name, ?query or #fragment). Fix it in backend/.env and restart.");
    }
}
