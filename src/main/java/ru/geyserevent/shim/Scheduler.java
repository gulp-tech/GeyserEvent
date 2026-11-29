package ru.geyserevent.shim;

import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.scheduler.TaskHandler;
import ru.geyserevent.pnx.Pnx;

public final class Scheduler {

    public TaskHandler scheduleDelayedTask(Plugin plugin, Runnable task, int ticks) {
        return Pnx.later(plugin, task, ticks);
    }

    public TaskHandler scheduleDelayedTask(Plugin plugin, Runnable task, long ticks) {
        return Pnx.later(plugin, task, (int) ticks);
    }

    public TaskHandler scheduleTask(Plugin plugin, Runnable task) {
        return Pnx.now(plugin, task);
    }

    public TaskHandler scheduleDelayedRepeatingTask(Plugin plugin, Runnable task, int delay, int period) {
        return Pnx.repeat(plugin, task, delay, period);
    }

    public TaskHandler scheduleDelayedRepeatingTask(Plugin plugin, Runnable task, long delay, long period) {
        return Pnx.repeat(plugin, task, (int) delay, (int) period);
    }

    public TaskHandler runTaskLater(Plugin plugin, Runnable task, long ticks) {
        return Pnx.later(plugin, task, (int) ticks);
    }

    public TaskHandler runTaskTimer(Plugin plugin, Runnable task, long delay, long period) {
        return Pnx.repeat(plugin, task, (int) delay, (int) period);
    }

    public TaskHandler runTask(Plugin plugin, Runnable task) {
        return Pnx.now(plugin, task);
    }

    public TaskHandler scheduleSyncRepeatingTask(Plugin plugin, Runnable task, long delay, long period) {
        return Pnx.repeat(plugin, task, (int) delay, (int) period);
    }
}
