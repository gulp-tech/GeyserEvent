package ru.geyserevent.shim;

import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.scheduler.TaskHandler;
import ru.geyserevent.pnx.Pnx;

/** Bukkit/Nukkit repeating task stand-in for PNX Scheduler. */
public abstract class NukkitRunnable implements Runnable {

    private TaskHandler handler;

    @Override
    public abstract void run();

    public TaskHandler runTaskTimer(Plugin plugin, long delay, long period) {
        handler = Pnx.repeat(plugin, this, (int) Math.max(1, delay), (int) Math.max(1, period));
        return handler;
    }

    public TaskHandler runTaskLater(Plugin plugin, long delay) {
        handler = Pnx.later(plugin, this, (int) Math.max(1, delay));
        return handler;
    }

    public TaskHandler runTask(Plugin plugin) {
        handler = Pnx.now(plugin, this);
        return handler;
    }

    public void cancel() {
        Pnx.cancel(handler);
        handler = null;
    }
}
