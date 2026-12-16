package com.minecraft.backend.auth;

import com.minecraft.backend.shared.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * In front of the whole API but the login itself: lets in a request with an
 * open login's token, or a GET with a download ticket; anything else is 401.
 */
@Component
public class AuthGuard implements HandlerInterceptor {

    private static final String BEARER = "Bearer ";

    private final Sessions sessions;

    public AuthGuard(Sessions sessions) {
        this.sessions = sessions;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (sessions.use(bearer(request.getHeader(HttpHeaders.AUTHORIZATION)))) {
            return true;
        }
        if (HttpMethod.GET.matches(request.getMethod()) && sessions.redeem(request.getParameter("ticket"))) {
            return true;
        }
        throw ApiException.unauthorized("Log in to use the panel");
    }

    static String bearer(String authorization) {
        return authorization != null && authorization.startsWith(BEARER)
                ? authorization.substring(BEARER.length()).trim()
                : null;
    }
}
