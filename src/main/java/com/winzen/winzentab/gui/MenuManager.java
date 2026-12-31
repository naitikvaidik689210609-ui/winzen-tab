package com.winzen.winzentab.gui;

import com.winzen.winzentab.managers.Animation;
import com.winzen.winzentab.managers.FeatureManager;
import com.winzen.winzentab.storage.ConfigManager;
import com.winzen.winzentab.utils.SchedulerUtil;
import com.winzen.winzentab.utils.TextUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** In-game editor. Every item carries its own click action. */
public final class MenuManager {
    private static final int SIZE = 54;

    public static final class Menu implements InventoryHolder {
        private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        public Consumer<ClickType> action(int slot) {
            return actions.get(slot);
        }
    }

    private record Prompt(Consumer<String> handler, long expires) {
    }

    private final ConfigManager config;
    private final FeatureManager features;
    private final SchedulerUtil scheduler;
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();

    public MenuManager(ConfigManager config, FeatureManager features, SchedulerUtil scheduler) {
        this.config = config;
        this.features = features;
        this.scheduler = scheduler;
    }

    public void openMain(Player player) {
        Menu menu = create("WinZen Tab Editor");
        button(menu, 10, Material.BOOK, "<aqua>Layouts", List.of("Header and footer lines"),
                c -> openEntries(player, "layouts"));
        button(menu, 12, Material.NAME_TAG, "<gold>Groups", List.of("Prefix, suffix, weight"),
                c -> openEntries(player, "groups"));
        button(menu, 14, Material.CLOCK, "<light_purple>Animations", List.of("Frames, text, speed"),
                c -> openEntries(player, "animations"));
        button(menu, 16, Material.PAPER, "<white>Name format",
                List.of(config.get().getString("name-format", "")),
                c -> ask(player, text -> config.set("name-format", text), () -> openMain(player)));
        toggle(menu, player, 28, "header-footer", "Header and footer");
        toggle(menu, player, 30, "player-names", "Player names");
        toggle(menu, player, 32, "sorting", "Sorting");
        button(menu, 34, Material.REPEATER, "<yellow>Refresh interval",
                List.of(config.get().getInt("settings.update-interval", 2) + " ticks", "Left +1, right -1"), c -> {
                    int value = config.get().getInt("settings.update-interval", 2) + (c.isRightClick() ? -1 : 1);
                    config.set("settings.update-interval", Integer.toString(Math.max(1, Math.min(200, value))));
                    features.start();
                    openMain(player);
                });
        button(menu, 49, Material.BARRIER, "<red>Close", List.of(), c -> player.closeInventory());
        player.openInventory(menu.inventory);
    }

    private void toggle(Menu menu, Player player, int slot, String key, String label) {
        boolean on = config.get().getBoolean("settings." + key, true);
        button(menu, slot, on ? Material.LIME_DYE : Material.GRAY_DYE, (on ? "<green>" : "<red>") + label,
                List.of("Click to toggle"), c -> {
                    config.set("settings." + key, Boolean.toString(!on));
                    features.start();
                    openMain(player);
                });
    }

    private void openEntries(Player player, String kind) {
        Menu menu = create("Edit " + kind);
        int slot = 0;
        for (String name : config.keys(kind)) {
            if (slot >= ConfigManager.MAX_ENTRIES) break;
            button(menu, slot++, Material.PAPER, "<yellow>" + name,
                    List.of("Click to edit", "Shift-click to delete"), c -> {
                        if (c.isShiftClick()) {
                            guard(player, () -> config.delete(kind, name));
                            features.start();
                            openEntries(player, kind);
                        } else {
                            openEntry(player, kind, name);
                        }
                    });
        }
        button(menu, 45, Material.ARROW, "<gray>Back", List.of(), c -> openMain(player));
        button(menu, 53, Material.EMERALD, "<green>Create", List.of("Type a name in chat"),
                c -> ask(player, name -> config.create(kind, name, "frames"), () -> openEntries(player, kind)));
        player.openInventory(menu.inventory);
    }

    private void openEntry(Player player, String kind, String name) {
        Menu menu = create(name);
        String base = kind + "." + name + ".";
        Runnable here = () -> openEntry(player, kind, name);
        switch (kind) {
            case "layouts" -> {
                button(menu, 11, Material.OAK_SIGN, "<aqua>Header", List.of("Edit lines"),
                        c -> openLines(player, kind, name, "header"));
                button(menu, 15, Material.OAK_HANGING_SIGN, "<aqua>Footer", List.of("Edit lines"),
                        c -> openLines(player, kind, name, "footer"));
                field(menu, player, 13, base + "worlds", "Worlds (comma separated)", here);
            }
            case "groups" -> {
                field(menu, player, 11, base + "prefix", "Prefix", here);
                field(menu, player, 13, base + "suffix", "Suffix", here);
                field(menu, player, 15, base + "weight", "Weight", here);
            }
            default -> {
                String type = config.get().getString(base + "type", "frames");
                button(menu, 10, Material.COMPARATOR, "<gold>Type: " + type, List.of("Click to cycle"), c -> {
                    int next = (Animation.TYPES.indexOf(type) + 1) % Animation.TYPES.size();
                    config.set(base + "type", Animation.TYPES.get(next));
                    features.start();
                    here.run();
                });
                field(menu, player, 11, base + "text", "Text", here);
                field(menu, player, 12, base + "interval", "Interval (ticks)", here);
                field(menu, player, 13, base + "speed", "Gradient speed", here);
                field(menu, player, 14, base + "width", "Scroll width", here);
                field(menu, player, 15, base + "colors", "Colors (comma separated)", here);
                button(menu, 16, Material.FILLED_MAP, "<aqua>Frames", List.of("Edit frames"),
                        c -> openLines(player, kind, name, "frames"));
            }
        }
        button(menu, 45, Material.ARROW, "<gray>Back", List.of(), c -> openEntries(player, kind));
        player.openInventory(menu.inventory);
    }

    private void field(Menu menu, Player player, int slot, String path, String label, Runnable reopen) {
        String current = String.valueOf(config.get().get(path, ""));
        button(menu, slot, Material.WRITABLE_BOOK, "<yellow>" + label, List.of(current, "Click to change"),
                c -> ask(player, text -> config.set(path, text), reopen));
    }

    private void openLines(Player player, String kind, String name, String key) {
        Menu menu = create(name + " " + key);
        String path = kind + "." + name + "." + key;
        Runnable here = () -> openLines(player, kind, name, key);
        List<String> lines = config.list(path);
        for (int i = 0; i < Math.min(lines.size(), ConfigManager.MAX_ENTRIES); i++) {
            int index = i;
            String line = lines.get(i);
            List<Component> lore = new ArrayList<>();
            lore.add(plain(TextUtil.parse(features.preview(line, player))));
            lore.add(plain(Component.text(line)));
            lore.add(plain(Component.text("Left edit, right move up, shift delete")));
            item(menu, i, Material.PAPER, plain(Component.text("Line " + (i + 1))), lore, c -> {
                if (c.isShiftClick()) {
                    guard(player, () -> config.removeLine(path, index));
                } else if (c.isRightClick()) {
                    guard(player, () -> config.moveUp(path, index));
                } else {
                    ask(player, text -> config.setLine(path, index, text), here);
                    return;
                }
                features.start();
                here.run();
            });
        }
        button(menu, 45, Material.ARROW, "<gray>Back", List.of(), c -> openEntry(player, kind, name));
        button(menu, 53, Material.EMERALD, "<green>Add line", List.of(),
                c -> ask(player, text -> config.addLine(path, text), here));
        player.openInventory(menu.inventory);
    }

    private void ask(Player player, Consumer<String> handler, Runnable reopen) {
        player.closeInventory();
        player.sendMessage(config.message("prompt"));
        prompts.put(player.getUniqueId(), new Prompt(text -> {
            if (text.equalsIgnoreCase("cancel")) {
                player.sendMessage(config.message("prompt-cancelled"));
            } else if (guard(player, () -> handler.accept(text))) {
                features.start();
                player.sendMessage(config.message("saved"));
            }
            reopen.run();
        }, System.currentTimeMillis() + 60_000L));
    }

    private boolean guard(Player player, Runnable edit) {
        try {
            edit.run();
            return true;
        } catch (IllegalArgumentException e) {
            player.sendMessage(config.message("invalid", "error", String.valueOf(e.getMessage())));
            return false;
        }
    }

    /** Safe to call from the async chat thread. @return true if the message was consumed */
    public boolean consumeChat(Player player, String text) {
        Prompt prompt = prompts.remove(player.getUniqueId());
        if (prompt == null || prompt.expires() < System.currentTimeMillis()) return false;
        scheduler.sync(() -> {
            if (player.isOnline() && player.hasPermission("winzentab.command.editor")) prompt.handler().accept(text);
        });
        return true;
    }

    public void forget(UUID id) {
        prompts.remove(id);
    }

    public void closeAll() {
        prompts.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu) player.closeInventory();
        }
    }

    private Menu create(String title) {
        Menu menu = new Menu();
        menu.inventory = Bukkit.createInventory(menu, SIZE, Component.text(title));
        return menu;
    }

    private void button(Menu menu, int slot, Material icon, String name, List<String> lore,
                        Consumer<ClickType> action) {
        // Lore is shown literally so admins see the raw config text
        item(menu, slot, icon, plain(TextUtil.parse(name)),
                lore.stream().map(line -> plain(Component.text(line))).toList(), action);
    }

    private static Component plain(Component component) {
        return component.decoration(TextDecoration.ITALIC, false);
    }

    private void item(Menu menu, int slot, Material icon, Component name, List<Component> lore,
                      Consumer<ClickType> action) {
        ItemStack stack = new ItemStack(icon);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        stack.setItemMeta(meta);
        menu.inventory.setItem(slot, stack);
        menu.actions.put(slot, action);
    }
}
