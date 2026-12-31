package com.winzen.winzentab.managers;

import com.winzen.winzentab.hooks.SoftHookManager;
import com.winzen.winzentab.storage.ConfigManager;
import com.winzen.winzentab.storage.DataRepository;
import com.winzen.winzentab.utils.SchedulerUtil;
import com.winzen.winzentab.utils.TextUtil;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

public final class FeatureManager {
    private static final Pattern TOKEN = Pattern.compile("%([A-Za-z0-9_:.\\-]+)%");

    private record Group(String name, int weight, String permission, String prefix, String suffix) {
    }

    private record Layout(List<String> worlds, String header, String footer) {
    }

    private final Plugin plugin;
    private final ConfigManager config;
    private final DataRepository data;
    private final SoftHookManager hooks;
    private final SchedulerUtil scheduler;
    private final Map<String, Animation> animations = new HashMap<>();
    private final Map<String, Layout> layouts = new java.util.LinkedHashMap<>();
    private final List<Group> groups = new ArrayList<>();
    private final Map<UUID, String> sentHeader = new ConcurrentHashMap<>();
    private final Map<UUID, String> sentName = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
    private BukkitTask task;
    private long tick;
    private int period = 2;
    private DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm");
    private DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy");
    private boolean errorLogged;

    public FeatureManager(Plugin plugin, ConfigManager config, DataRepository data,
                          SoftHookManager hooks, SchedulerUtil scheduler) {
        this.plugin = plugin;
        this.config = config;
        this.data = data;
        this.hooks = hooks;
        this.scheduler = scheduler;
    }

    /** (Re)reads the settings and restarts the redraw task. Safe to call repeatedly. */
    public void start() {
        if (task != null) task.cancel();
        loadAnimations();
        loadLayouts();
        loadGroups();
        timeFormat = formatter("settings.time-format", "HH:mm");
        dateFormat = formatter("settings.date-format", "dd MMM yyyy");
        period = Math.max(1, Math.min(200, config.get().getInt("settings.update-interval", 2)));
        errorLogged = false;
        sentHeader.clear();
        sentName.clear();
        Bukkit.getOnlinePlayers().forEach(this::reset);
        task = scheduler.repeat(this::tick, period);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        task = null;
        Bukkit.getOnlinePlayers().forEach(this::reset);
        sentHeader.clear();
        sentName.clear();
        cooldowns.clear();
    }

    private DateTimeFormatter formatter(String path, String fallback) {
        try {
            return DateTimeFormatter.ofPattern(config.get().getString(path, fallback));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Bad pattern at " + path + ", using " + fallback);
            return DateTimeFormatter.ofPattern(fallback);
        }
    }

    private void loadAnimations() {
        animations.clear();
        for (String name : config.keys("animations")) {
            ConfigurationSection s = config.get().getConfigurationSection("animations." + name);
            if (s == null) continue;
            animations.put(name, new Animation(s.getString("type", "frames"), s.getInt("interval", 10),
                    s.getDouble("speed", 0.05), s.getInt("width", 24), s.getString("text", ""),
                    s.getStringList("frames"), s.getStringList("colors")));
        }
    }

    private void loadLayouts() {
        layouts.clear();
        for (String name : config.keys("layouts")) {
            String base = "layouts." + name + ".";
            layouts.put(name, new Layout(config.get().getStringList(base + "worlds"),
                    String.join("\n", config.get().getStringList(base + "header")),
                    String.join("\n", config.get().getStringList(base + "footer"))));
        }
    }

    private void loadGroups() {
        groups.clear();
        for (String name : config.keys("groups")) {
            String base = "groups." + name + ".";
            groups.add(new Group(name, config.get().getInt(base + "weight", 0),
                    config.get().getString(base + "permission", "winzentab.group." + name),
                    config.get().getString(base + "prefix", ""), config.get().getString(base + "suffix", "")));
        }
        groups.sort((a, b) -> Integer.compare(b.weight(), a.weight()));
    }

    private void tick() {
        tick += period;
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                render(player);
            } catch (RuntimeException e) {
                if (!errorLogged) {
                    errorLogged = true;
                    plugin.getLogger().warning("Tab render failed for " + player.getName() + ": " + e);
                }
            }
        }
    }

    private void render(Player player) {
        UUID id = player.getUniqueId();
        Group group = groupOf(player);
        if (config.get().getBoolean("settings.sorting", true)) {
            int order = Math.max(0, group.weight());
            if (player.getPlayerListOrder() != order) player.setPlayerListOrder(order);
        }
        if (config.get().getBoolean("settings.player-names", true)) {
            String name = format(config.get().getString("name-format", "%player%"), player, group);
            if (!name.equals(sentName.put(id, name))) player.playerListName(TextUtil.parse(name));
        }
        if (config.get().getBoolean("settings.header-footer", true) && !data.isHidden(id)) {
            Layout layout = layoutFor(player.getWorld().getName());
            if (layout == null) return;
            String header = format(layout.header(), player, group);
            String footer = format(layout.footer(), player, group);
            String key = header + '\u0000' + footer;
            if (!key.equals(sentHeader.put(id, key))) {
                player.sendPlayerListHeaderAndFooter(TextUtil.parse(header), TextUtil.parse(footer));
            }
        }
    }

    private void reset(Player player) {
        player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        player.playerListName(null);
        player.setPlayerListOrder(0);
    }

    private Layout layoutFor(String world) {
        for (Layout layout : layouts.values()) {
            for (String pattern : layout.worlds()) {
                if (matches(pattern, world)) return layout;
            }
        }
        return layouts.get("default");
    }

    static boolean matches(String pattern, String value) {
        StringBuilder regex = new StringBuilder();
        String[] parts = pattern.split("\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) regex.append(".*");
            regex.append(Pattern.quote(parts[i]));
        }
        return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE).matcher(value).matches();
    }

    private Group groupOf(Player player) {
        for (Group g : groups) {
            // isPermissionSet stops operators matching every undeclared group permission
            if (g.name().equals("default")) continue;
            if (player.isPermissionSet(g.permission()) && player.hasPermission(g.permission())) return g;
        }
        return groups.stream().filter(g -> g.name().equals("default")).findFirst()
                .orElse(new Group("default", 0, "", "", ""));
    }

    /** Full pipeline for one player: animations, placeholders, then fonts. */
    public String preview(String template, Player player) {
        return format(template, player, groupOf(player));
    }

    private String format(String template, Player player, Group group) {
        Matcher m = TOKEN.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String key = m.group(1);
            String value;
            if (key.startsWith("anim:")) {
                Animation animation = animations.get(key.substring(5));
                value = animation == null ? m.group() : animation.render(tick,
                        text -> resolve(text, player, group),
                        text -> TextUtil.strip(resolve(text, player, group)));
            } else {
                value = token(key, player, group);
                if (value == null) value = m.group();
            }
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return TextUtil.applyFonts(TextUtil.legacyToMini(out.toString()));
    }

    /** Placeholder replacement inside animation text (no nested animations, so no recursion). */
    private String resolve(String text, Player player, Group group) {
        Matcher m = TOKEN.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String value = token(m.group(1), player, group);
            m.appendReplacement(out, Matcher.quoteReplacement(value == null ? m.group() : value));
        }
        m.appendTail(out);
        return TextUtil.applyFonts(TextUtil.legacyToMini(out.toString()));
    }

    private String token(String key, Player player, Group group) {
        return switch (key) {
            case "player" -> player.getName();
            case "displayname" -> TextUtil.escape(
                    PlainTextComponentSerializer.plainText().serialize(player.displayName()));
            case "ping" -> Integer.toString(player.getPing());
            case "ping_color" -> player.getPing() < 80 ? "<green>" : player.getPing() < 180 ? "<yellow>" : "<red>";
            case "online" -> Integer.toString(Bukkit.getOnlinePlayers().size());
            case "max" -> Integer.toString(Bukkit.getMaxPlayers());
            case "world" -> TextUtil.escape(player.getWorld().getName());
            case "tps" -> String.format(Locale.ROOT, "%.1f", Math.min(20.0, Bukkit.getTPS()[0]));
            case "time" -> LocalDateTime.now().format(timeFormat);
            case "date" -> LocalDateTime.now().format(dateFormat);
            case "group" -> group.name();
            case "prefix" -> resolveAffix(group.prefix(), player);
            case "suffix" -> resolveAffix(group.suffix(), player);
            case "balance" -> hooks.balance(player);
            default -> hooks.placeholder(player, "%" + key + "%");
        };
    }

    private String resolveAffix(String text, Player player) {
        // Fonts are applied here so {sc} inside a prefix works on its own
        return TextUtil.applyFonts(TextUtil.legacyToMini(hooks.placeholders(player, text)));
    }

    /** Returns seconds left, or 0 if the action is allowed (and starts a new cooldown). */
    public long cooldown(UUID id) {
        long now = System.currentTimeMillis();
        long until = cooldowns.getOrDefault(id, 0L);
        if (until > now) return (until - now + 999) / 1000;
        cooldowns.put(id, now + 1000L * Math.max(0, config.get().getInt("settings.command-cooldown-seconds", 3)));
        return 0;
    }

    /** @return true if the custom header/footer is now visible */
    public boolean toggle(Player player) {
        boolean hidden = data.toggle(player.getUniqueId());
        sentHeader.remove(player.getUniqueId());
        if (hidden) player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        return !hidden;
    }

    public void forget(UUID id) {
        sentHeader.remove(id);
        sentName.remove(id);
    }

    public SoftHookManager hooks() {
        return hooks;
    }
}
