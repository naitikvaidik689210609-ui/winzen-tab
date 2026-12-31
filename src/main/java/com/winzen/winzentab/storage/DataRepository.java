package com.winzen.winzentab.storage;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/** Per-player toggles (data.yml) and the single ordered file-writing thread. */
public final class DataRepository {
    private final Plugin plugin;
    private final Set<UUID> hidden = ConcurrentHashMap.newKeySet();
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    public DataRepository(Plugin plugin) {
        this.plugin = plugin;
    }

    /** One small read during startup, before any player can join. */
    public void load() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "data.yml"));
        for (String raw : yaml.getStringList("hidden")) {
            try {
                hidden.add(UUID.fromString(raw));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Ignoring bad UUID in data.yml: " + raw);
            }
        }
    }

    public boolean isHidden(UUID id) {
        return hidden.contains(id);
    }

    /** @return true if now hidden */
    public boolean toggle(UUID id) {
        boolean nowHidden = hidden.add(id);
        if (!nowHidden) hidden.remove(id);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("hidden", hidden.stream().map(UUID::toString).toList());
        write(new File(plugin.getDataFolder(), "data.yml").toPath(), yaml.saveToString());
        return nowHidden;
    }

    public void write(Path target, String content) {
        io.execute(() -> {
            try {
                Files.createDirectories(target.getParent());
                Path temp = target.resolveSibling(target.getFileName() + ".tmp");
                Files.writeString(temp, content, StandardCharsets.UTF_8);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                plugin.getLogger().severe("Could not save " + target.getFileName() + ": " + e.getMessage());
            }
        });
    }

    /** Waits for queued writes, so reload never reads a half-saved file. */
    public void flush() {
        try {
            io.submit(() -> { }).get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            plugin.getLogger().warning("Pending saves did not finish: " + e);
        }
    }

    public void shutdown() {
        io.shutdown();
        try {
            if (!io.awaitTermination(10, TimeUnit.SECONDS)) plugin.getLogger().warning("Saves still pending");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
