package com.winzen.winzentab.utils;

import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Thin BukkitScheduler wrapper. Paper only; this build does not support Folia. */
public final class SchedulerUtil {
    private final Plugin plugin;

    public SchedulerUtil(Plugin plugin) {
        this.plugin = plugin;
    }

    public void sync(Runnable task) {
        if (plugin.isEnabled()) plugin.getServer().getScheduler().runTask(plugin, task);
    }

    public void later(Runnable task, long ticks) {
        if (plugin.isEnabled()) plugin.getServer().getScheduler().runTaskLater(plugin, task, ticks);
    }

    public BukkitTask repeat(Runnable task, long period) {
        return plugin.getServer().getScheduler().runTaskTimer(plugin, task, 1L, period);
    }

    public void cancelAll() {
        plugin.getServer().getScheduler().cancelTasks(plugin);
    }
}
