package ru.geyserevent.hud;

import ru.geyserevent.shim.*;

import org.powernukkitx.plugin.PluginBase;

import java.io.File;

/**
 * Geyser pack API is not used on PowerNukkitX — packs are installed by
 * {@link ru.geyserevent.hud.BedrockPackManager} / {@link PnxResourcePackInstaller}.
 */
public final class GeyserPackBridge {

    private GeyserPackBridge() {
    }

    public static boolean isGeyserApiPresent() {
        return false;
    }

    public static File geyserPacksDirectory() {
        return null;
    }

    public static void subscribe(PluginBase plugin, File mcpack) {
        // no-op: PNX resource packs are registered natively
    }
}
