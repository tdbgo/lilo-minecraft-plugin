package com.playcity.lilo.config;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ConfigMigration {

    private ConfigMigration() {
    }

    public static List<String> addMissingNonSecretDefaults(FileConfiguration config) {
        Objects.requireNonNull(config, "config");

        List<String> added = new ArrayList<>();
        for (Map.Entry<String, Object> entry : ConfigManager.getMigratableDefaults().entrySet()) {
            if (config.isSet(entry.getKey())) {
                continue;
            }
            config.set(entry.getKey(), entry.getValue());
            added.add(entry.getKey());
        }
        return Collections.unmodifiableList(added);
    }

    public static List<String> findMissingNonSecretDefaults(FileConfiguration config) {
        Objects.requireNonNull(config, "config");

        List<String> missing = new ArrayList<>();
        for (String key : ConfigManager.getMigratableDefaults().keySet()) {
            if (!config.isSet(key)) {
                missing.add(key);
            }
        }
        return Collections.unmodifiableList(missing);
    }
}
