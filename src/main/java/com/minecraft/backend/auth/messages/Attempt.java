package com.minecraft.backend.auth.messages;

/** Credentials sent, beside the access on disk they are checked against. */
public record Attempt(Credentials credentials, AuthFile file) {
}
