package com.winzen.winzentab.commands;

import com.winzen.winzentab.WinZenTabPlugin;
import com.winzen.winzentab.gui.MenuManager;
import com.winzen.winzentab.managers.Animation;
import com.winzen.winzentab.managers.FeatureManager;
import com.winzen.winzentab.storage.ConfigManager;
import com.winzen.winzentab.utils.TextUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

public final class MainCommand implements TabExecutor {
    private static final List<String> SUBS = List.of("help", "editor", "reload", "toggle", "preview", "fonts",
            "info", "set", "get", "line", "layout", "group", "anim");

    private final WinZenTabPlugin plugin;
    private final ConfigManager config;
    private final FeatureManager features;
    private final MenuManager menus;

    public MainCommand(WinZenTabPlugin plugin, ConfigManager config, FeatureManager features, MenuManager menus) {
        this.plugin = plugin;
        this.config = config;
        this.features = features;
        this.menus = menus;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (!SUBS.contains(sub)) sub = "help";
        if (!sender.hasPermission("winzentab.command." + sub)) {
            sender.sendMessage(config.message("no-permission"));
            return true;
        }
        try {
            run(sender, sub, args);
        } catch (IllegalArgumentException e) {
            sender.sendMessage(config.message("invalid", "error", String.valueOf(e.getMessage())));
        }
        return true;
    }

    private void run(CommandSender sender, String sub, String[] args) {
        switch (sub) {
            case "help" -> config.messageList("help").forEach(sender::sendMessage);
            case "editor" -> {
                if (sender instanceof Player player) menus.openMain(player);
                else sender.sendMessage(config.message("players-only"));
            }
            case "reload" -> {
                try {
                    menus.closeAll();
                    plugin.reload();
                    sender.sendMessage(config.message("reloaded"));
                } catch (Exception e) {
                    sender.sendMessage(config.message("reload-failed", "error", String.valueOf(e.getMessage())));
                }
            }
            case "toggle" -> toggle(sender, args);
            case "preview" -> {
                need(args, 2, "preview <text>");
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(config.message("players-only"));
                } else if (!onCooldown(player)) {
                    player.sendMessage(TextUtil.parse(features.preview(join(args, 1), player)));
                }
            }
            case "fonts" -> TextUtil.FONTS.forEach(font -> sender.sendMessage(TextUtil.parse(
                    "<gray>" + font + ": <white>" + TextUtil.applyFonts("{" + font + "}WinZen Tab 123{/" + font + "}"))));
            case "info" -> sender.sendMessage(config.message("info",
                    "version", plugin.getPluginMeta().getVersion(),
                    "layouts", Integer.toString(config.keys("layouts").size()),
                    "groups", Integer.toString(config.keys("groups").size()),
                    "animations", Integer.toString(config.keys("animations").size()),
                    "papi", Boolean.toString(features.hooks().hasPlaceholderApi()),
                    "vault", Boolean.toString(features.hooks().hasVault())));
            case "get" -> {
                need(args, 2, "get <path>");
                sender.sendMessage(config.message("value", "path", args[1],
                        "value", String.valueOf(config.get().get(args[1], "not set"))));
            }
            case "set" -> {
                need(args, 3, "set <path> <value>");
                config.set(args[1], join(args, 2));
                saved(sender);
            }
            case "line" -> line(sender, args);
            case "layout" -> layout(sender, args);
            case "group" -> {
                need(args, 3, "group <create|delete> <name>");
                if (args[1].equalsIgnoreCase("create")) config.create("groups", args[2], "");
                else if (args[1].equalsIgnoreCase("delete")) config.delete("groups", args[2]);
                else throw new IllegalArgumentException("use create or delete");
                saved(sender);
            }
            case "anim" -> animation(sender, args);
            default -> config.messageList("help").forEach(sender::sendMessage);
        }
    }

    private void toggle(CommandSender sender, String[] args) {
        Player target;
        if (args.length > 1) {
            if (!sender.hasPermission("winzentab.command.toggle.others")) {
                sender.sendMessage(config.message("no-permission"));
                return;
            }
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(config.message("player-not-found"));
                return;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(config.message("players-only"));
            return;
        }
        if (sender instanceof Player player && onCooldown(player)) return;
        boolean visible = features.toggle(target);
        sender.sendMessage(config.message(visible ? "toggled-on" : "toggled-off", "player", target.getName()));
    }

    private boolean onCooldown(Player player) {
        long wait = features.cooldown(player.getUniqueId());
        if (wait > 0) player.sendMessage(config.message("cooldown", "seconds", Long.toString(wait)));
        return wait > 0;
    }

    private void line(CommandSender sender, String[] args) {
        String usage = "line <layout> <header|footer> <add text|set number text|remove number>";
        need(args, 5, usage);
        if (!config.keys("layouts").contains(args[1])) throw new IllegalArgumentException("unknown layout");
        String part = args[2].toLowerCase(Locale.ROOT);
        if (!part.equals("header") && !part.equals("footer")) throw new IllegalArgumentException(usage);
        String path = "layouts." + args[1] + "." + part;
        switch (args[3].toLowerCase(Locale.ROOT)) {
            case "add" -> config.addLine(path, join(args, 4));
            case "set" -> {
                need(args, 6, usage);
                config.setLine(path, Integer.parseInt(args[4]) - 1, join(args, 5));
            }
            case "remove" -> config.removeLine(path, Integer.parseInt(args[4]) - 1);
            default -> throw new IllegalArgumentException(usage);
        }
        saved(sender);
    }

    private void layout(CommandSender sender, String[] args) {
        String usage = "layout <create|delete|addworld|removeworld> <name> [world]";
        need(args, 3, usage);
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("create")) {
            config.create("layouts", args[2], "");
        } else if (action.equals("delete")) {
            config.delete("layouts", args[2]);
        } else if (action.equals("addworld") || action.equals("removeworld")) {
            need(args, 4, usage);
            if (!config.keys("layouts").contains(args[2])) throw new IllegalArgumentException("unknown layout");
            String path = "layouts." + args[2] + ".worlds";
            if (action.equals("addworld")) config.addLine(path, args[3]);
            else config.removeLine(path, config.list(path).indexOf(args[3]));
        } else {
            throw new IllegalArgumentException(usage);
        }
        saved(sender);
    }

    private void animation(CommandSender sender, String[] args) {
        String usage = "anim <create name type|delete name|addframe name text>";
        need(args, 3, usage);
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                String type = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : "frames";
                if (!Animation.TYPES.contains(type)) throw new IllegalArgumentException("types: " + Animation.TYPES);
                config.create("animations", args[2], type);
            }
            case "delete" -> config.delete("animations", args[2]);
            case "addframe" -> {
                need(args, 4, usage);
                if (!config.keys("animations").contains(args[2])) throw new IllegalArgumentException("unknown");
                config.addLine("animations." + args[2] + ".frames", join(args, 3));
            }
            default -> throw new IllegalArgumentException(usage);
        }
        saved(sender);
    }

    private void saved(CommandSender sender) {
        features.start();
        sender.sendMessage(config.message("saved"));
    }

    private void need(String[] args, int length, String usage) {
        if (args.length < length) throw new IllegalArgumentException("/wzt " + usage);
    }

    private static String join(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            SUBS.stream().filter(s -> sender.hasPermission("winzentab.command." + s)).forEach(options::add);
        } else {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (!SUBS.contains(sub) || !sender.hasPermission("winzentab.command." + sub)) return List.of();
            if (args.length == 2) {
                switch (sub) {
                    case "toggle" -> {
                        if (sender.hasPermission("winzentab.command.toggle.others")) {
                            Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
                        }
                    }
                    case "set", "get" -> options.addAll(config.get().getKeys(true));
                    case "line" -> options.addAll(config.keys("layouts"));
                    case "layout" -> options.addAll(List.of("create", "delete", "addworld", "removeworld"));
                    case "group" -> options.addAll(List.of("create", "delete"));
                    case "anim" -> options.addAll(List.of("create", "delete", "addframe"));
                    default -> { }
                }
            } else if (args.length == 3) {
                switch (sub) {
                    case "line" -> options.addAll(List.of("header", "footer"));
                    case "layout" -> options.addAll(config.keys("layouts"));
                    case "group" -> options.addAll(config.keys("groups"));
                    case "anim" -> options.addAll(config.keys("animations"));
                    default -> { }
                }
            } else if (args.length == 4) {
                if (sub.equals("line")) options.addAll(List.of("add", "set", "remove"));
                else if (sub.equals("anim") && args[1].equalsIgnoreCase("create")) options.addAll(Animation.TYPES);
                else if (sub.equals("layout")) Bukkit.getWorlds().forEach(w -> options.add(w.getName()));
            }
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
