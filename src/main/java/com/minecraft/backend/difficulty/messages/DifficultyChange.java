package com.minecraft.backend.difficulty.messages;

/** Body of PUT /api/servers/{name}/difficulty. */
public record DifficultyChange(String difficulty) {
}
