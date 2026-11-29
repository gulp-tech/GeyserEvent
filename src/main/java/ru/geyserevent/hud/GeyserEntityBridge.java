package ru.geyserevent.hud;

import ru.geyserevent.shim.*;

import org.powernukkitx.plugin.PluginBase;

/**
 * Java Geyser entity mappings are not used on PowerNukkitX.
 */
public final class GeyserEntityBridge {

    private GeyserEntityBridge() {
    }

    public static void subscribe(PluginBase plugin) {
        // no-op: PNX serves Bedrock natively
    }
}
