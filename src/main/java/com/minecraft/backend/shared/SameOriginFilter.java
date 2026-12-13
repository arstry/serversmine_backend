package com.minecraft.backend.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Refuses changes a page of another site sends through the browser: a plain
 * form can POST to the panel (upload a jar, stop a server, restore a world)
 * without the panel's own page. Reads stay open; requests without a browser
 * behind them (curl, scripts) send neither header and pass.
 *
 * <p>Sec-Fetch-Site says it directly where the browser sends it (HTTPS and
 * localhost). Elsewhere, such as the panel over plain HTTP on the LAN, the
 * Origin must name the host the request came to. nginx passes that host
 * without its port, and then only the names are compared.
 */
@Component
public class SameOriginFilter extends OncePerRequestFilter {

    private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> SAME_SITE = Set.of("same-origin", "none");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (READS.contains(request.getMethod()) || allowed(request)) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,"
                + "\"detail\":\"Changes are only accepted from the panel's own page\"}");
    }

    static boolean allowed(HttpServletRequest request) {
        String site = request.getHeader("Sec-Fetch-Site");
        if (site != null) {
            return SAME_SITE.contains(site.toLowerCase(Locale.ROOT));
        }
        String origin = request.getHeader("Origin");
        if (origin == null) {
            return true;
        }
        String host = request.getHeader("X-Forwarded-Host");
        if (host == null) {
            host = request.getHeader("Host");
        }
        return host != null && sameHost(origin, host.split(",")[0].trim());
    }

    /** The Origin's host and port against the Host header's; the port only when the header has one. */
    private static boolean sameHost(String origin, String host) {
        URI from;
        URI to;
        try {
            from = URI.create(origin);
            to = URI.create("//" + host);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (from.getHost() == null || to.getHost() == null || !from.getHost().equalsIgnoreCase(to.getHost())) {
            return false;
        }
        return to.getPort() == -1 || port(from) == to.getPort();
    }

    private static int port(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }
}
