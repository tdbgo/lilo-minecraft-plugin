package com.playcity.lilo.listeners;

import com.playcity.lilo.config.ConfigManager;
import com.playcity.lilo.tracking.LocationTracker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

public class PlayerListener implements Listener {

    private final LocationTracker tracker;
    private final ConfigManager config;

    public PlayerListener(LocationTracker tracker, ConfigManager config) {
        this.tracker = tracker;
        this.config = config;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        tracker.trackPlayerJoin(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        tracker.trackPlayerQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        tracker.forceResync(event.getPlayer().getUniqueId());
        if (config.isDebug()) {
            tracker.getPlugin().getLogger().info("World change: " + event.getPlayer().getName()
                + " -> " + event.getPlayer().getWorld().getKey());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        if (event.isCancelled()) {
            return;
        }
        if (event.getTo() == null || event.getFrom() == null) {
            return;
        }

        if (event.getFrom().getWorld() == null || event.getTo().getWorld() == null) {
            return;
        }

        if (!event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            tracker.resetPlayerPosition(event.getPlayer().getUniqueId());
            return;
        }

        double distanceSquared = event.getFrom().distanceSquared(event.getTo());
        if (distanceSquared > 100.0 * 100.0) {
            tracker.resetPlayerPosition(event.getPlayer().getUniqueId());
        }
    }
}
