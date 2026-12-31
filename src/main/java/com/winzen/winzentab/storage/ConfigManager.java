package com.winzen.winzentab.storage;

import com.winzen.winzentab.utils.TextUtil;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/** Loads config.yml and messages.yml and performs all in-game edits. Main thread only. */
public final class ConfigManager {
    public static final int MAX_ENTRIES = 45;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private final Plugin plugin;
    private final DataRepository data;
    private YamlConfiguration config;
    private YamlConfiguration messages;

    public ConfigManager(Plugin plugin, DataRepository data) {
        this.plugin = plugin;
        this.data = data;
    }

    public void load() throws IOException, InvalidConfigurationException {
        data.flush();
        YamlConfiguration newConfig = read("config.yml");
        YamlConfiguration newMessages = read("messages.yml");
        try (InputStream in = plugin.getResource("messages.yml")) {
            if (in != null) {
                newMessages.setDefaults(YamlConfiguration.loadConfiguration(
                        new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        }
        config = newConfig;
        messages = newMessages;
    }

    private YamlConfiguration read(String name) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(new File(plugin.getDataFolder(), name));
        return yaml;
    }

    public YamlConfiguration get() {
        return config;
    }

    public List<String> keys(String section) {
        ConfigurationSection s = config.getConfigurationSection(section);
        if (s == null) return List.of();
        Set<String> keys = s.getKeys(false);
        return new ArrayList<>(keys);
    }

    /** Message with optional name/value pairs for &lt;name&gt; markers. Values are escaped. */
    public Component message(String key, String... pairs) {
        return TextUtil.parse(messages.getString("prefix", "") + fill(messages.getString(key, key), pairs));
    }

    public List<Component> messageList(String key) {
        return messages.getStringList(key).stream().map(TextUtil::parse).toList();
    }

    private static String fill(String text, String... pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            text = text.replace("<" + pairs[i] + ">", TextUtil.escape(TextUtil.legacyToMini(pairs[i + 1])));
        }
        return text;
    }

    /** Sets a single value, or a comma-separated value for colors and worlds. */
    public void set(String path, String raw) {
        if (config.isConfigurationSection(path)) throw new IllegalArgumentException(path + " is a section");
        String[] parts = path.split("\\.");
        for (String part : parts) requireName(part);
        String root = parts[0];
        if (!List.of("settings", "layouts", "groups", "animations", "name-format").contains(root)) {
            throw new IllegalArgumentException("unknown root " + root);
        }
        String leaf = parts[parts.length - 1];
        Object value = raw.equals("empty") ? "" : raw;
        if (List.of("header", "footer", "frames").contains(leaf)) {
            throw new IllegalArgumentException("use the line or anim command for lists");
        } else if (leaf.equals("colors") || leaf.equals("worlds")) {
            value = List.of(raw.split("\\s*,\\s*"));
        } else if (config.isBoolean(path)) {
            if (!raw.equalsIgnoreCase("true") && !raw.equalsIgnoreCase("false")) {
                throw new IllegalArgumentException("expected true or false");
            }
            value = Boolean.parseBoolean(raw);
        } else if (config.isInt(path) || leaf.equals("weight") || leaf.equals("interval") || leaf.equals("width")) {
            value = Integer.parseInt(raw);
        } else if (leaf.equals("speed")) {
            value = Double.parseDouble(raw);
        }
        config.set(path, value);
        save();
    }

    public List<String> list(String path) {
        return new ArrayList<>(config.getStringList(path));
    }

    public void addLine(String path, String text) {
        List<String> list = list(path);
        if (list.size() >= MAX_ENTRIES) throw new IllegalArgumentException("list is full");
        list.add(text.equals("empty") ? "" : text);
        config.set(path, list);
        save();
    }

    public void setLine(String path, int index, String text) {
        List<String> list = list(path);
        check(list, index);
        list.set(index, text.equals("empty") ? "" : text);
        config.set(path, list);
        save();
    }

    public void removeLine(String path, int index) {
        List<String> list = list(path);
        check(list, index);
        list.remove(index);
        config.set(path, list);
        save();
    }

    public void moveUp(String path, int index) {
        List<String> list = list(path);
        check(list, index);
        if (index == 0) return;
        java.util.Collections.swap(list, index, index - 1);
        config.set(path, list);
        save();
    }

    /** kind is layouts, groups or animations. */
    public void create(String kind, String name, String type) {
        requireName(name);
        String base = kind + "." + name;
        if (config.contains(base)) throw new IllegalArgumentException(name + " already exists");
        if (keys(kind).size() >= MAX_ENTRIES) throw new IllegalArgumentException("too many " + kind);
        switch (kind) {
            case "layouts" -> {
                config.set(base + ".worlds", new ArrayList<String>());
                config.set(base + ".header", List.of("<aqua>" + name));
                config.set(base + ".footer", List.of("<gray>%online% online"));
            }
            case "groups" -> {
                config.set(base + ".weight", 10);
                config.set(base + ".prefix", "<gray>[" + name + "] ");
                config.set(base + ".suffix", "");
            }
            case "animations" -> {
                config.set(base + ".type", type);
                config.set(base + ".interval", 10);
                config.set(base + ".speed", 0.05);
                config.set(base + ".width", 24);
                config.set(base + ".text", "WinZen");
                config.set(base + ".frames", List.of("<aqua>WinZen"));
                config.set(base + ".colors", List.of("#00f5ff", "#b14eff", "#00f5ff"));
            }
            default -> throw new IllegalArgumentException("unknown kind");
        }
        save();
    }

    public void delete(String kind, String name) {
        requireName(name);
        if (name.equals("default") && !kind.equals("animations")) {
            throw new IllegalArgumentException("default cannot be deleted");
        }
        if (!config.contains(kind + "." + name)) throw new IllegalArgumentException(name + " not found");
        config.set(kind + "." + name, null);
        save();
    }

    private static void check(List<String> list, int index) {
        if (index < 0 || index >= list.size()) throw new IllegalArgumentException("no such line");
    }

    private static void requireName(String name) {
        if (!NAME.matcher(name).matches()) throw new IllegalArgumentException("use letters, digits, _ or -");
    }

    private void save() {
        data.write(new File(plugin.getDataFolder(), "config.yml").toPath(), config.saveToString());
    }
}
