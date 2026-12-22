package com.minecraft.backend.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** The guard over the API, and the hash the password is kept as. */
@Configuration
public class AuthConfig implements WebMvcConfigurer {

    /** Paths open without a login: what the login form needs. */
    public static final String[] OPEN = {"/api/auth", "/api/auth/setup", "/api/auth/login"};

    private final AuthGuard guard;

    public AuthConfig(AuthGuard guard) {
        this.guard = guard;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(guard).addPathPatterns("/api/**").excludePathPatterns(OPEN);
    }

    /** bcrypt, cost 12: a quarter of a second per guess. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
