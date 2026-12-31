package com.winzen.winzentab.listeners;

import com.winzen.winzentab.gui.MenuManager;
import com.winzen.winzentab.managers.FeatureManager;
import com.winzen.winzentab.utils.SchedulerUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.function.Consumer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class GameplayListener implements Listener {
    private final FeatureManager features;
    private final MenuManager menus;
    private final SchedulerUtil scheduler;

    public GameplayListener(FeatureManager features, MenuManager menus, SchedulerUtil scheduler) {
        this.features = features;
        this.menus = menus;
        this.scheduler = scheduler;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        features.forget(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        features.forget(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        features.forget(event.getPlayer().getUniqueId());
        menus.forget(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        String text = PlainTextComponentSerializer.plainText().serialize(event.originalMessage());
        if (menus.consumeChat(event.getPlayer(), text)) event.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuManager.Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!player.hasPermission("winzentab.command.editor")) return;
        ClickType click = event.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT && !click.isShiftClick()) return;
        Consumer<ClickType> action = menu.action(event.getRawSlot());
        // Opening or closing inventories inside the click event is unsafe, so run next tick
        if (action != null) {
            scheduler.sync(() -> {
                if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == menu) {
                    action.accept(click);
                }
            });
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuManager.Menu) event.setCancelled(true);
    }
}
