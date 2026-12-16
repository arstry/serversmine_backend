package com.minecraft.backend.auth.messages;

/** Whether the access exists yet: the panel asks to define it, or to log in. */
public record AuthState(boolean defined) {
}
