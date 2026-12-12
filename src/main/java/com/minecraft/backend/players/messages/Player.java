package com.minecraft.backend.players.messages;

import java.time.Instant;

/**
 * Someone the server knows: who joined, or is an op, whitelisted or banned.
 *
 * @param lastSeen   when the server last saved the player's data (on leaving and
 *                   while playing); null when it never did
 * @param highlights null when the server has no statistics for the player
 * @param opLevel    permission level, null when not an op
 * @param ban        null when not banned
 */
public record Player(
        String uuid, String name, Instant lastSeen, Highlights highlights,
        Integer opLevel, boolean whitelisted, Ban ban) {

    /**
     * The statistics shown first; all of them come from {@code /players/{uuid}/stats}.
     *
     * @param playTimeSeconds time in the world
     * @param distanceCm      walked, sprinted, swum, flown... together
     * @param blocksMined     all kinds of blocks together
     * @param itemsCrafted    all kinds of items together
     */
    public record Highlights(
            long playTimeSeconds, long deaths, long mobKills, long playerKills,
            long distanceCm, long blocksMined, long itemsCrafted) {
    }

    /**
     * As banned-players.json has it.
     *
     * @param expires a date, or "forever"
     */
    public record Ban(String reason, String source, String created, String expires) {
    }
}
