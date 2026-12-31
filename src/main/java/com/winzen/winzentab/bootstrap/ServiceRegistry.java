package com.winzen.winzentab.bootstrap;

import com.winzen.winzentab.WinZenTabPlugin;
import com.winzen.winzentab.commands.MainCommand;
import com.winzen.winzentab.gui.MenuManager;
import com.winzen.winzentab.hooks.SoftHookManager;
import com.winzen.winzentab.listeners.GameplayListener;
import com.winzen.winzentab.managers.FeatureManager;
import com.winzen.winzentab.storage.ConfigManager;
import com.winzen.winzentab.storage.DataRepository;
import com.winzen.winzentab.utils.SchedulerUtil;
import java.util.Objects;
import org.bukkit.command.PluginCommand;

public final class ServiceRegistry {
    private final WinZenTabPlugin plugin;
    private DataRepository data;
    private ConfigManager config;
    private SchedulerUtil scheduler;
    private FeatureManager features;
    private MenuManager menus;

    public ServiceRegistry(WinZenTabPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() throws Exception {
        data = new DataRepository(plugin);
        config = new ConfigManager(plugin, data);
        config.load();
        data.load();
        scheduler = new SchedulerUtil(plugin);
        features = new FeatureManager(plugin, config, data, new SoftHookManager(plugin), scheduler);
        menus = new MenuManager(config, features, scheduler);

        MainCommand command = new MainCommand(plugin, config, features, menus);
        PluginCommand registered = Objects.requireNonNull(plugin.getCommand("winzentab"), "command missing");
        registered.setExecutor(command);
        registered.setTabCompleter(command);
        plugin.getServer().getPluginManager()
                .registerEvents(new GameplayListener(features, menus, scheduler), plugin);
        features.start();
    }

    public void reload() throws Exception {
        config.load();
        features.start();
    }

    public void stop() {
        if (menus != null) menus.closeAll();
        if (scheduler != null) scheduler.cancelAll();
        if (features != null) features.shutdown();
        if (data != null) data.shutdown();
    }
}
