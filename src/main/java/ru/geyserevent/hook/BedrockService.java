package ru.geyserevent.hook;

import ru.geyserevent.shim.*;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import ru.geyserevent.GeyserEventPlugin;

import java.util.UUID;

/** In PowerNukkitX every connected client is a Bedrock client; Geyser/Floodgate probes are not needed. */
public final class BedrockService {
    private final GeyserEventPlugin plugin;

    public BedrockService(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        plugin.getLogger().info("PowerNukkitX natively serves Bedrock players; Geyser/Floodgate detection is unnecessary.");
    }

    /** Object keeps the boundary compatible while managers are migrated from Bukkit Player to PNX Player. */
    public boolean isBedrockPlayer(Object player) {
        return player != null;
    }

    public boolean isBedrockPlayer(UUID uuid, String playerName) {
        return uuid != null && Server.getInstance().getPlayer(uuid).isPresent();
    }

    /** All online clients on PNX are Bedrock; strict mode therefore accepts every connected player. */
    public boolean canParticipate(Object player) {
        return player != null;
    }

    public int getOnlineBedrockCount() {
        int count = 0;
        for (Player player : Server.getInstance().getOnlinePlayers().values()) {
            if (player.isOnline()) count++;
        }
        return count;
    }
}
