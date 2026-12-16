package com.minecraft.backend.auth.messages;

import java.time.Duration;

/**
 * The access as kept on disk.
 *
 * @param username     the only user; empty until defined
 * @param passwordHash bcrypt hash of the password; empty until defined
 * @param maxAttempts  wrong logins in a row before the login locks
 * @param lockTime     how long it stays locked
 */
public record AuthFile(String username, String passwordHash, int maxAttempts, Duration lockTime) {

    public boolean defined() {
        return !passwordHash.isEmpty();
    }

    @Override
    public String toString() {
        return "AuthFile[username=" + username + ", defined=" + defined() + "]";
    }
}
