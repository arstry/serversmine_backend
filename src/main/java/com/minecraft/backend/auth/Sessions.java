package com.minecraft.backend.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Open logins, in memory only. A login never expires: it lasts until logout
 * or a restart of the backend. The panel keeps its token in memory too, so it
 * lasts while that page stays open, and every new visit logs in again.
 */
@Component
public class Sessions {

    /** A download ticket is used right after it is made. */
    static final Duration TICKET_LIFE = Duration.ofSeconds(30);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Clock clock;
    private final Set<String> sessions = ConcurrentHashMap.newKeySet();
    /** Ticket → when it expires. */
    private final Map<String, Instant> tickets = new ConcurrentHashMap<>();

    @Autowired
    public Sessions() {
        this(Clock.systemUTC());
    }

    /** The clock times the download tickets. */
    public Sessions(Clock clock) {
        this.clock = clock;
    }

    public String open() {
        String token = random();
        sessions.add(token);
        return token;
    }

    /** Whether the token is an open login. */
    public boolean use(String token) {
        return token != null && sessions.contains(token);
    }

    public void close(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    public String ticket() {
        purge();
        String ticket = random();
        tickets.put(ticket, clock.instant().plus(TICKET_LIFE));
        return ticket;
    }

    /** A ticket lets one request in: it is gone once checked. */
    public boolean redeem(String ticket) {
        Instant expires = ticket == null ? null : tickets.remove(ticket);
        return expires != null && clock.instant().isBefore(expires);
    }

    private void purge() {
        Instant now = clock.instant();
        tickets.values().removeIf(now::isAfter);
    }

    private static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
