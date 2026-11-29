package ru.geyserevent.shim;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.level.Level;
import org.powernukkitx.plugin.PluginManager;
import ru.geyserevent.pnx.Pnx;

import java.util.Collection;
import java.util.UUID;

/** Static Bukkit.* facades used by the incomplete mechanical port. */
public final class Bukkit {

    private static final Scheduler SCHEDULER = new Scheduler();

    private Bukkit() {
    }

    public static Scheduler getScheduler() {
        return SCHEDULER;
    }

    public static Player getPlayer(UUID uuid) {
        return Pnx.player(uuid);
    }

    public static Player getPlayer(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return Server.getInstance().getPlayer(name);
    }

    public static Entity getEntity(UUID uuid) {
        return Pnx.entity(uuid);
    }

    public static Collection<Level> getWorlds() {
        return Server.getInstance().getLevels().values();
    }

    public static PluginManager getPluginManager() {
        return Server.getInstance().getPluginManager();
    }

    public static CommandSender getConsoleSender() {
        return Server.getInstance().getConsoleSender();
    }

    public static boolean dispatchCommand(CommandSender sender, String command) {
        if (command == null || command.isBlank()) {
            return false;
        }
        try {
            Server.getInstance().executeCommand(sender, command);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static BossBar createBossBar(String title, BarColor color, BarStyle style) {
        return new BossBar(title);
    }

    public static BlockData createBlockData(String id) {
        return BlockData.create(id);
    }
}
