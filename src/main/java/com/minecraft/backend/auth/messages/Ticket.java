package com.minecraft.backend.auth.messages;

/**
 * Lets one plain browser GET (a download link, which carries no header) in:
 * goes as {@code ?ticket=}, once, within seconds.
 */
public record Ticket(String ticket) {
}
