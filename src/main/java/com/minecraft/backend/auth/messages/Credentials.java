package com.minecraft.backend.auth.messages;

/** What the login form sends: to define the access, or to log in. */
public record Credentials(String username, String password) {

    /** Never the password in logs or errors. */
    @Override
    public String toString() {
        return "Credentials[username=" + username + "]";
    }
}
