package com.minecraft.backend.messages;

/** What enters a pipeline: the server's name and what to do with it. */
public record Request<T>(String server, T payload) {
}
