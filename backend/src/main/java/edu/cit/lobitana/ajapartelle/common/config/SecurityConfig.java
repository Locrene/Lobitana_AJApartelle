package edu.cit.lobitana.ajapartelle.common.config;

import edu.cit.lobitana.ajapartelle.auth.security.JwtAuthenticationFilter;
import edu.cit.lobitana.ajapartelle.common.error.ApiError;
import edu.cit.lobitana.ajapartelle.common.security.StrictBCryptPasswordEncoder;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new StrictBCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter,
                                           ObjectMapper mapper) throws Exception {
        http
            // Stateless JWT in a SameSite=Strict httpOnly cookie; no server session, no CSRF token needed.
            .csrf(AbstractHttpConfigurer::disable)
            .cors(c -> {})
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/logout",
                        "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password").permitAll()
                // API documentation (NFR-18)
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                // Room list and availability are public (FR-001, FR-002, Appendix F); only GET.
                .requestMatchers(HttpMethod.GET, "/api/v1/rooms", "/api/v1/rooms/availability").permitAll()
                // Guest bookings (Appendix F: submit, view and cancel own bookings). Checked here as well as
                // with @PreAuthorize, so a wrong role gets 403 before its request body is validated (FR-044).
                .requestMatchers(HttpMethod.POST, "/api/v1/bookings").hasRole("GUEST")
                .requestMatchers(HttpMethod.GET, "/api/v1/bookings/mine").hasRole("GUEST")
                // Cancel: guests their own (FR-012), staff and owner any booking (FR-019).
                .requestMatchers(HttpMethod.POST, "/api/v1/bookings/*/cancel").hasAnyRole("GUEST", "STAFF", "OWNER")
                // Front-desk booking work (FR-015 to FR-017, FR-022, FR-023) and room status (FR-025).
                .requestMatchers(HttpMethod.POST, "/api/v1/bookings/walk-in", "/api/v1/bookings/*/confirm",
                        "/api/v1/bookings/*/decline", "/api/v1/bookings/*/check-in", "/api/v1/bookings/*/check-out")
                    .hasAnyRole("STAFF", "OWNER")
                .requestMatchers(HttpMethod.GET, "/api/v1/bookings/*").hasAnyRole("STAFF", "OWNER") // after /mine
                .requestMatchers(HttpMethod.PATCH, "/api/v1/bookings/*").hasAnyRole("STAFF", "OWNER") // FR-018
                .requestMatchers(HttpMethod.PATCH, "/api/v1/rooms/*/status").hasAnyRole("STAFF", "OWNER")
                // Payments and expenses (FR-027, FR-031; Appendix F: staff and owner).
                .requestMatchers("/api/v1/bookings/*/payments", "/api/v1/expenses", "/api/v1/expense-categories")
                    .hasAnyRole("STAFF", "OWNER")
                .requestMatchers("/api/v1/guest/**").hasRole("GUEST")
                .requestMatchers("/api/v1/staff/**").hasAnyRole("STAFF", "OWNER")
                .requestMatchers("/api/v1/owner/**").hasRole("OWNER")
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(401);
                    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    mapper.writeValue(res.getOutputStream(), new ApiError("UNAUTHORIZED", "Please sign in to continue."));
                })
                .accessDeniedHandler((req, res, ex) -> {
                    res.setStatus(403);
                    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    mapper.writeValue(res.getOutputStream(), new ApiError("FORBIDDEN", "You do not have permission to access this resource."));
                }))
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origin}") String origin) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(List.of(origin));
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Content-Type"));
        cfg.setExposedHeaders(List.of("Retry-After")); // 429 TOO_MANY_REQUESTS (ISS-01)
        cfg.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cfg);
        return source;
    }
}
