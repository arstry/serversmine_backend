package com.minecraft.backend.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Open logins, in memory only: a restart of the backend ends them all, and the
 * panel keeps its token in memory too, so every new visit logs in again.
 */
@Component
public class Sessions {

    /** A download ticket is used right after it is made. */
    static final Duration TICKET_LIFE = Duration.ofSeconds(30);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Duration timeout;
    private final Clock clock;
    /** Token → when it was last used. */
    private final Map<String, Instant> sessions = new ConcurrentHashMap<>();
    /** Ticket → when it expires. */
    private final Map<String, Instant> tickets = new ConcurrentHashMap<>();

    @Autowired
    public Sessions(@Value("${minecraft.session-timeout}") Duration timeout) {
        this(timeout, Clock.systemUTC());
    }

    public Sessions(Duration timeout, Clock clock) {
        this.timeout = timeout;
        this.clock = clock;
    }

    public String open() {
        purge();
        String token = random();
        sessions.put(token, clock.instant());
        return token;
    }

    /** Whether the token is an open login; using it keeps it open. */
    public boolean use(String token) {
        if (token == null) {
            return false;
        }
        Instant now = clock.instant();
        return sessions.computeIfPresent(token,
                (key, seen) -> now.isAfter(seen.plus(timeout)) ? null : now) != null;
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
        sessions.values().removeIf(seen -> now.isAfter(seen.plus(timeout)));
        tickets.values().removeIf(now::isAfter);
    }

    private static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
