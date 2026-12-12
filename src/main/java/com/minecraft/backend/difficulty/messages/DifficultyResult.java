package com.minecraft.backend.difficulty.messages;

/**
 * @param appliedNow true when the server was running and got the command in its
 *                   console; otherwise the saved value applies on its next start
 */
public record DifficultyResult(String difficulty, boolean appliedNow) {
}
