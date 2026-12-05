package edu.cit.lobitana.ajapartelle.common.config;

import edu.cit.lobitana.ajapartelle.common.security.AuthRateLimitInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Spring MVC setup: per-IP limits on sign-in and forgot password (hardening, ISS-01). */
@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final AuthRateLimitInterceptor rateLimit;

    public WebConfig(AuthRateLimitInterceptor rateLimit) {
        this.rateLimit = rateLimit;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimit)
                .addPathPatterns(AuthRateLimitInterceptor.LOGIN_PATH, AuthRateLimitInterceptor.FORGOT_PASSWORD_PATH);
    }
}
