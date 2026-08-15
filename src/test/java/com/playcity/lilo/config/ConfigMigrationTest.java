package com.playcity.lilo.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigMigrationTest {

    private static final List<String> EXPECTED_MIGRATED_KEYS = List.of(
        "api.secret-env",
        "api.include-secret-in-body",
        "api.allow-insecure-http",
        "payload.position-decimals",
        "payload.rotation-decimals",
        "payload.include-rotation",
        "payload.include-dimension",
        "payload.include-gamemode",
        "payload.include-health",
        "payload.include-metadata",
        "payload.include-server-name",
        "payload.include-world-key",
        "players.require-track-permission",
        "players.track-permission",
        "players.bypass-permission",
        "performance.max-queued-requests",
        "performance.retry-max-delay",
        "performance.retry-jitter",
        "performance.circuit-breaker-failures",
        "performance.circuit-breaker-open-ms"
    );

    @Test
    void addsExactlyTheTwentyMissingNonSecretDefaults() {
        YamlConfiguration config = new YamlConfiguration();

        List<String> added = ConfigMigration.addMissingNonSecretDefaults(config);

        assertEquals(EXPECTED_MIGRATED_KEYS, added);
        assertEquals("LILO_SECRET_KEY", config.getString("api.secret-env"));
        assertFalse(config.getBoolean("api.include-secret-in-body"));
        assertFalse(config.getBoolean("api.allow-insecure-http"));
        assertTrue(config.getBoolean("players.require-track-permission"));
        assertEquals(256, config.getInt("performance.max-queued-requests"));
        assertEquals(30_000L, config.getLong("performance.retry-max-delay"));
        assertEquals(0.25, config.getDouble("performance.retry-jitter"));
        assertFalse(config.isSet("api.secret-key"));
    }

    @Test
    void preservesOperatorValuesSecretsAndUnknownKeys() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("api.secret-key", "operator-secret-must-remain-unchanged");
        config.set("api.secret-env", "CUSTOM_LILO_SECRET");
        config.set("payload.include-world-key", true);
        config.set("performance.retry-jitter", 0.75);
        config.set("custom.operator-note", "preserve-me");

        ConfigMigration.addMissingNonSecretDefaults(config);

        assertEquals("operator-secret-must-remain-unchanged", config.getString("api.secret-key"));
        assertEquals("CUSTOM_LILO_SECRET", config.getString("api.secret-env"));
        assertTrue(config.getBoolean("payload.include-world-key"));
        assertEquals(0.75, config.getDouble("performance.retry-jitter"));
        assertEquals("preserve-me", config.getString("custom.operator-note"));
    }

    @Test
    void repeatedSaveAndReloadIsIdempotent() throws Exception {
        YamlConfiguration first = new YamlConfiguration();
        first.set("api.url", "https://maps.playcity.kr/api/lilo");
        first.set("api.secret-key", "operator-secret-must-remain-unchanged");
        first.set("custom.operator-note", "preserve-me");
        ConfigMigration.addMissingNonSecretDefaults(first);

        String firstSerialized = first.saveToString();
        YamlConfiguration restarted = new YamlConfiguration();
        restarted.loadFromString(firstSerialized);
        Map<String, Object> beforeSecondMigration = restarted.getValues(true);

        assertTrue(ConfigMigration.addMissingNonSecretDefaults(restarted).isEmpty());
        assertTrue(ConfigMigration.findMissingNonSecretDefaults(restarted).isEmpty());
        assertEquals(beforeSecondMigration, restarted.getValues(true));
        assertEquals("operator-secret-must-remain-unchanged", restarted.getString("api.secret-key"));
        assertEquals("preserve-me", restarted.getString("custom.operator-note"));
    }

    @Test
    void missingSecretRemainsMissingAfterRestart() throws Exception {
        YamlConfiguration first = new YamlConfiguration();
        ConfigMigration.addMissingNonSecretDefaults(first);

        YamlConfiguration restarted = new YamlConfiguration();
        restarted.loadFromString(first.saveToString());

        assertFalse(restarted.isSet("api.secret-key"));
    }

    @Test
    void bundledConfigurationMatchesMigrationDefaults() throws Exception {
        YamlConfiguration bundled = new YamlConfiguration();
        try (InputStream input = Objects.requireNonNull(
            getClass().getClassLoader().getResourceAsStream("config.yml"),
            "bundled config.yml"
        )) {
            bundled.loadFromString(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }

        for (Map.Entry<String, Object> entry : ConfigManager.getMigratableDefaults().entrySet()) {
            Object actual = bundled.get(entry.getKey());
            if (entry.getValue() instanceof Number expected && actual instanceof Number number) {
                assertEquals(expected.doubleValue(), number.doubleValue(), entry.getKey());
            } else {
                assertEquals(entry.getValue(), actual, entry.getKey());
            }
        }
    }
}
