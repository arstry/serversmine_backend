package com.minecraft.backend.addons.messages;

import java.time.Instant;

/** One plugin or mod file in a server's data volume. */
public record Addon(String name, long size, Instant modified) {
}
