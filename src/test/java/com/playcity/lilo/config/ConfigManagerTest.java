package com.playcity.lilo.config;

import com.playcity.lilo.LILOPlugin;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConfigManagerTest {

    private YamlConfiguration config;
    private ConfigManager manager;

    @BeforeEach
    void setUp() {
        config = new YamlConfiguration();
        config.set("api.secret-env", "");

        LILOPlugin plugin = mock(LILOPlugin.class);
        Logger logger = Logger.getLogger("LILO-ConfigManagerTest");
        logger.setLevel(Level.OFF);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.getLogger()).thenReturn(logger);
        manager = new ConfigManager(plugin);
    }

    @Test
    void placeholderSecretFailsClosed() {
        config.set("api.url", "http://localhost:3000/api/lilo");
        config.set("api.secret-key", "your-secret-key-here");
        manager.reload();
        assertFalse(manager.isOperationallyValid());
    }

    @Test
    void remotePlainHttpRequiresExplicitOptIn() {
        config.set("api.url", "http://lilo.example.test/api/lilo");
        config.set("api.secret-key", "test-secret-key-with-sufficient-entropy");
        config.set("api.allow-insecure-http", false);
        manager.reload();
        assertFalse(manager.isOperationallyValid());

        config.set("api.allow-insecure-http", true);
        manager.reload();
        assertTrue(manager.isOperationallyValid());
    }

    @Test
    void legacyWorldSelectorsAndAliasesMigrateInMemory() {
        NamespacedKey cityKey = Objects.requireNonNull(NamespacedKey.fromString("playcity:city"));
        config.set("players.tracked-worlds", List.of("world", "playcity:city"));
        config.set("players.world-aliases.playcity:city", "city_legacy");
        manager.reload();

        assertTrue(manager.isWorldTracked(NamespacedKey.minecraft("overworld")));
        assertTrue(manager.isWorldTracked(cityKey));
        assertFalse(manager.isWorldTracked(NamespacedKey.minecraft("the_end")));
        assertEquals(
            "city_legacy",
            manager.resolveWorld(cityKey).getLegacyName()
        );
    }

    @Test
    void invalidPositionMessageFallsBackWithoutBreakingCommandOutput() {
        config.set("messages.position-info", "&cBroken %q");

        String plainText = PlainTextComponentSerializer.plainText().serialize(
            manager.formatPositionMessage(1.0, 2.0, 3.0, "world")
        );

        assertTrue(plainText.contains("Your position"));
        assertTrue(plainText.contains("world"));
    }

    @Test
    void invalidTrackedWorldsTypeFailsClosed() {
        config.set("players.tracked-worlds", "world");

        manager.reload();

        assertFalse(manager.getWorldIdentityPolicy().isAllWorlds());
        assertFalse(manager.isWorldTracked(NamespacedKey.minecraft("overworld")));
    }
}
