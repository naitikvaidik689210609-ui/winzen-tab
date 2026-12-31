package com.winzen.winzentab;

import com.winzen.winzentab.bootstrap.ServiceRegistry;
import org.bukkit.plugin.java.JavaPlugin;

public final class WinZenTabPlugin extends JavaPlugin {
    private ServiceRegistry services;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new java.io.File(getDataFolder(), "messages.yml").exists()) {
            saveResource("messages.yml", false);
        }
        services = new ServiceRegistry(this);
        try {
            services.start();
        } catch (Exception e) {
            getLogger().severe("Could not start: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (services != null) {
            services.stop();
            services = null;
        }
    }

    /** Reloads config and messages. Throws without changing anything if a file is invalid. */
    public void reload() throws Exception {
        services.reload();
    }
}
