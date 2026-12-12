package com.minecraft.backend.players.messages;

import java.util.List;

/**
 * Who is in the server now, as its "list" command answers over RCON.
 *
 * @param running false when the server is not running: then nobody can be online
 * @param names   everyone online, not a sample
 */
public record OnlinePlayers(boolean running, int online, int max, List<String> names) {

    public static final OnlinePlayers STOPPED = new OnlinePlayers(false, 0, 0, List.of());
}
