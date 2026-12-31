package com.winzen.winzentab.hooks;

import java.lang.reflect.Method;
import java.util.Locale;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Optional integrations through reflection, so no extra build dependencies are needed. */
public final class SoftHookManager {
    private final Plugin plugin;

    public SoftHookManager(Plugin plugin) {
        this.plugin = plugin;
    }

    public boolean hasPlaceholderApi() {
        return plugin.getServer().getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    public boolean hasVault() {
        return plugin.getServer().getPluginManager().isPluginEnabled("Vault");
    }

    public String placeholders(Player player, String text) {
        if (!hasPlaceholderApi() || text.indexOf('%') < 0) return text;
        try {
            Plugin papi = plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI");
            if (papi == null) return text;
            Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI", true,
                    papi.getClass().getClassLoader());
            Method method = api.getMethod("setPlaceholders", OfflinePlayer.class, String.class);
            return (String) method.invoke(null, player, text);
        } catch (ReflectiveOperationException | LinkageError e) {
            return text;
        }
    }

    public String placeholder(Player player, String token) {
        return placeholders(player, token);
    }

    public String balance(Player player) {
        if (!hasVault()) return "0";
        try {
            Plugin vault = plugin.getServer().getPluginManager().getPlugin("Vault");
            if (vault == null) return "0";
            Class<?> economy = Class.forName("net.milkbowl.vault.economy.Economy", true,
                    vault.getClass().getClassLoader());
            RegisteredServiceProvider<?> provider = plugin.getServer().getServicesManager().getRegistration(economy);
            if (provider == null) return "0";
            Object value = economy.getMethod("getBalance", OfflinePlayer.class).invoke(provider.getProvider(), player);
            return String.format(Locale.US, "%,.2f", (Double) value);
        } catch (ReflectiveOperationException | LinkageError e) {
            return "0";
        }
    }
}
