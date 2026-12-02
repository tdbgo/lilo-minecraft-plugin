package com.playcity.lilo.stats;

import org.bstats.bukkit.Metrics;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public final class PluginMetrics {
    // https://bstats.org/plugin/bukkit/playcity-lilo/35855
    private static final int LILO_SERVICE_ID = 35855;

    private final Metrics client;
    private final String status;

    private PluginMetrics(Metrics client, String status) {
        this.client = client;
        this.status = status;
    }

    public static PluginMetrics start(Plugin plugin) {
        return start(plugin, LILO_SERVICE_ID);
    }

    static PluginMetrics start(Plugin plugin, int serviceId) {
        if (serviceId <= 0) {
            return new PluginMetrics(null, "inactive (LILO service ID pending)");
        }
        File shared = new File(plugin.getDataFolder().getParentFile(), "bStats/config.yml");
        if (!Files.notExists(shared.toPath())) {
            YamlConfiguration config = new YamlConfiguration();
            try {
                config.load(shared);
            } catch (IOException | InvalidConfigurationException e) {
                return new PluginMetrics(null, "inactive (unreadable bStats/config.yml)");
            }
            if (config.contains("enabled") && !config.getBoolean("enabled", false)) {
                return new PluginMetrics(null, "disabled in bStats/config.yml");
            }
        }
        return new PluginMetrics(new Metrics(plugin, serviceId), "initialized (standard charts)");
    }

    public String status() {
        return status;
    }

    public void shutdown() {
        if (client != null) {
            client.shutdown();
        }
    }
}
