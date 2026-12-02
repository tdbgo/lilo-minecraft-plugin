package com.playcity.lilo.stats;

import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PluginMetricsTest {
    @TempDir Path plugins;

    @Test
    void pendingIdSkipsAllSdkAndFileAccess() {
        Plugin plugin = mock(Plugin.class);
        try (var clients = mockConstruction(Metrics.class)) {
            for (int id : new int[]{0, -1}) {
                var metrics = PluginMetrics.start(plugin, id);
                assertTrue(metrics.status().contains("pending"));
                metrics.shutdown();
            }
            assertTrue(clients.constructed().isEmpty());
            verifyNoInteractions(plugin);
        }
    }

    @Test
    void respectsGlobalOptOutAndFailsClosedOnBrokenYaml() throws Exception {
        Path config = Files.createDirectories(plugins.resolve("bStats")).resolve("config.yml");
        Plugin plugin = serverPlugin();
        try (var clients = mockConstruction(Metrics.class)) {
            for (String content : new String[]{"enabled: false\n", "enabled: [\n"}) {
                Files.writeString(config, content);
                PluginMetrics.start(plugin).shutdown();
                assertEquals(content, Files.readString(config));
                assertTrue(clients.constructed().isEmpty());
            }
        }
    }

    @Test
    void delegatesToOfficialClientAndStopsItOnDisable() throws Exception {
        Plugin plugin = serverPlugin();
        // Mock the constructor so the test never sends a report.
        try (var clients = mockConstruction(Metrics.class, (client, context) ->
            assertEquals(java.util.List.of(plugin, 35855), context.arguments()))) {
            var firstInstall = PluginMetrics.start(plugin);
            firstInstall.shutdown();
            Path config = Files.createDirectories(plugins.resolve("bStats")).resolve("config.yml");
            Files.writeString(config, "enabled: true\n");
            var installed = PluginMetrics.start(plugin);
            installed.shutdown();
            assertEquals(2, clients.constructed().size());
            clients.constructed().forEach(client -> {
                verify(client).shutdown();
                verifyNoMoreInteractions(client);
            });
        }
    }

    private Plugin serverPlugin() {
        Plugin plugin = mock(Plugin.class);
        when(plugin.getDataFolder()).thenReturn(plugins.resolve("LILO").toFile());
        return plugin;
    }
}
