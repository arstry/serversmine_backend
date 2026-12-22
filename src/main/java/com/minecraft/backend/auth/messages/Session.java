package com.minecraft.backend.auth.messages;

/** A login: the token the panel sends as "Authorization: Bearer <token>". */
public record Session(String token) {
}
