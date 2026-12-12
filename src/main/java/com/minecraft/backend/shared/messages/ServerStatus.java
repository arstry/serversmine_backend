package com.minecraft.backend.shared.messages;

/**
 * @param state  container state as Docker reports it (running, exited...), or absent
 * @param status Docker's human-readable status, e.g. "Up 5 minutes"
 */
public record ServerStatus(String name, String state, String status) {

    public static final String ABSENT = "absent";

    public boolean running() {
        return "running".equals(state);
    }
}
