package com.playcity.lilo;

import com.playcity.lilo.api.APIClient;
import com.playcity.lilo.commands.LILOCommand;
import com.playcity.lilo.commands.PositionCommand;
import com.playcity.lilo.config.ConfigMigration;
import com.playcity.lilo.config.ConfigManager;
import com.playcity.lilo.listeners.PlayerListener;
import com.playcity.lilo.stats.PluginMetrics;
import com.playcity.lilo.tracking.LocationTracker;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

public class LILOPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private APIClient apiClient;
    private LocationTracker locationTracker;
    private BukkitTask trackingTask;
    private PluginMetrics metrics;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migrateConfiguration();

        configManager = new ConfigManager(this);
        apiClient = createApiClient();
        locationTracker = new LocationTracker(this, configManager, apiClient);

        LILOCommand command = new LILOCommand(this);
        if (getCommand("lilo") != null) {
            getCommand("lilo").setExecutor(command);
            getCommand("lilo").setTabCompleter(command);
        }
        if (getCommand("lilopos") != null) {
            getCommand("lilopos").setExecutor(new PositionCommand(this));
        }

        getServer().getPluginManager().registerEvents(
            new PlayerListener(locationTracker, configManager),
            this
        );

        metrics = PluginMetrics.start(this);
        startTracking();

        // Initial sync (e.g., /reload with players online)
        if (isOperational()) {
            locationTracker.forceResyncAllOnlinePlayers();
            locationTracker.trackAllPlayers();
        }

        getLogger().info("LILO v" + getPluginMeta().getVersion() + " enabled");
    }

    @Override
    public void onDisable() {
        if (metrics != null) {
            metrics.shutdown();
        }
        stopTracking();

        if (locationTracker != null) {
            locationTracker.sendAllPlayersOffline();
        }
        if (apiClient != null) {
            apiClient.shutdownGracefully(5000L);
        }
        if (locationTracker != null) {
            locationTracker.setPublisher(null);
        }

        getLogger().info("LILO disabled");
    }

    public synchronized void reloadPlugin() {
        stopTracking();
        APIClient previousClient = apiClient;

        migrateConfiguration();
        if (configManager != null) {
            configManager.reload();
        }

        APIClient replacementClient = createApiClient();
        boolean receiverChanged = previousClient != null && !previousClient.hasSameReceiver(replacementClient);

        if (locationTracker != null) {
            if (previousClient != null && (!configManager.isTrackingEnabled() || replacementClient == null || receiverChanged)) {
                String reason = receiverChanged ? "receiver_changed" : "tracking_disabled";
                locationTracker.sendTrackedPlayersOffline(reason, previousClient);
            }
            locationTracker.setPublisher(replacementClient);
            if (replacementClient != null && configManager.isTrackingEnabled()) {
                locationTracker.forceResyncAllOnlinePlayers();
            }
        }

        apiClient = replacementClient;
        if (previousClient != null) {
            previousClient.shutdownAsync();
        }

        startTracking();

        if (locationTracker != null && isOperational() && configManager.isTrackingEnabled()) {
            locationTracker.trackAllPlayers();
        }
    }

    private APIClient createApiClient() {
        if (!configManager.isOperationallyValid()) {
            for (String error : configManager.getValidationErrors()) {
                getLogger().severe("LILO configuration error: " + error);
            }
            getLogger().severe("LILO HTTP client was not started; fix config.yml and run /lilo reload");
            return null;
        }
        return new APIClient(this, configManager);
    }

    private void migrateConfiguration() {
        reloadConfig();
        List<String> added = ConfigMigration.addMissingNonSecretDefaults(getConfig());
        if (added.isEmpty()) {
            return;
        }

        saveConfig();
        reloadConfig();
        if (ConfigMigration.findMissingNonSecretDefaults(getConfig()).isEmpty()) {
            getLogger().info("Migrated config.yml by adding " + added.size() + " non-secret default key(s)");
        }
    }

    private void startTracking() {
        stopTracking();

        if (!configManager.isTrackingEnabled()) {
            getLogger().info("Tracking is disabled in config.yml");
            return;
        }
        if (!isOperational()) {
            getLogger().warning("Tracking was not started because the LILO API configuration is invalid");
            return;
        }

        long interval = configManager.getUpdateIntervalTicks();
        trackingTask = getServer().getScheduler().runTaskTimer(
            this,
            () -> {
                try {
                    locationTracker.trackAllPlayers();
                } catch (Exception e) {
                    getLogger().warning("Location tracking failed: " + e.getMessage());
                }
            },
            interval,
            interval
        );

        getLogger().info("Location tracking started (interval: " + interval + " ticks)");
    }

    private void stopTracking() {
        if (trackingTask != null) {
            trackingTask.cancel();
            trackingTask = null;
        }
    }

    public void pauseTracking() {
        stopTracking();
        if (locationTracker != null) {
            locationTracker.sendTrackedPlayersOffline("tracking_paused");
        }
        configManager.setTrackingEnabled(false);
    }

    public boolean resumeTracking() {
        if (!isOperational()) {
            return false;
        }
        configManager.setTrackingEnabled(true);
        startTracking();
        if (locationTracker != null) {
            locationTracker.forceResyncAllOnlinePlayers();
            locationTracker.trackAllPlayers();
        }
        return isTrackingActive();
    }

    public boolean isTrackingActive() {
        return trackingTask != null && !trackingTask.isCancelled();
    }

    public boolean isOperational() {
        return configManager != null && configManager.isOperationallyValid() && apiClient != null;
    }

    public int getTrackedPlayerCount() {
        if (locationTracker == null) {
            return 0;
        }
        return locationTracker.getTrackedPlayerCount();
    }

    public String getMetricsStatus() {
        return metrics.status();
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public APIClient getAPIClient() {
        return apiClient;
    }

    public LocationTracker getLocationTracker() {
        return locationTracker;
    }
}
