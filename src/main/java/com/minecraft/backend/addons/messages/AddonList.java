package com.minecraft.backend.addons.messages;

import java.util.List;

/**
 * A server's plugins or mods.
 *
 * @param folder where they are in the data volume: plugins (Paper) or mods (Fabric, Forge)
 */
public record AddonList(String folder, List<Addon> files) {
}
