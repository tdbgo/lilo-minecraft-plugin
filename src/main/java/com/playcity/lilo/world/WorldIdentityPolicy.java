package com.playcity.lilo.world;

import org.bukkit.NamespacedKey;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class WorldIdentityPolicy {

    private static final Map<String, String> DEFAULT_LEGACY_ALIASES = Map.of(
        "minecraft:overworld", "world",
        "minecraft:the_nether", "world_nether",
        "minecraft:the_end", "world_the_end"
    );

    private final boolean allWorlds;
    private final Set<String> trackedSelectors;
    private final Map<String, String> configuredAliases;
    private final int legacySelectorCount;
    private final int canonicalSelectorCount;

    private WorldIdentityPolicy(
        boolean allWorlds,
        Set<String> trackedSelectors,
        Map<String, String> configuredAliases,
        int legacySelectorCount,
        int canonicalSelectorCount
    ) {
        this.allWorlds = allWorlds;
        this.trackedSelectors = Collections.unmodifiableSet(trackedSelectors);
        this.configuredAliases = Collections.unmodifiableMap(configuredAliases);
        this.legacySelectorCount = legacySelectorCount;
        this.canonicalSelectorCount = canonicalSelectorCount;
    }

    public static WorldIdentityPolicy create(
        Collection<String> selectors,
        Map<String, String> aliases,
        Consumer<String> warningConsumer
    ) {
        Consumer<String> warnings = warningConsumer == null ? ignored -> { } : warningConsumer;
        boolean allWorlds = selectors == null || selectors.isEmpty();
        Set<String> normalizedSelectors = new LinkedHashSet<>();
        int legacyCount = 0;
        int canonicalCount = 0;

        if (selectors != null) {
            for (String rawSelector : selectors) {
                if (rawSelector == null || rawSelector.trim().isEmpty()) {
                    warnings.accept("players.tracked-worlds contains a blank entry; it will not match any world");
                    continue;
                }

                String selector = rawSelector.trim();
                normalizedSelectors.add(selector);
                if (selector.indexOf(':') >= 0) {
                    if (parseKey(selector) == null) {
                        warnings.accept("Invalid canonical world selector: " + selector);
                    } else {
                        canonicalCount++;
                    }
                } else {
                    legacyCount++;
                }
            }
        }

        Map<String, String> normalizedAliases = new LinkedHashMap<>();
        if (aliases != null) {
            for (Map.Entry<String, String> entry : aliases.entrySet()) {
                NamespacedKey key = parseKey(entry.getKey());
                if (key == null) {
                    warnings.accept("Invalid canonical key in players.world-aliases: " + entry.getKey());
                    continue;
                }

                String alias = entry.getValue();
                if (alias == null || alias.trim().isEmpty()) {
                    warnings.accept("Blank legacy name for players.world-aliases entry: " + key);
                    continue;
                }
                normalizedAliases.put(key.toString(), alias.trim());
            }
        }

        return new WorldIdentityPolicy(
            allWorlds,
            normalizedSelectors,
            normalizedAliases,
            legacyCount,
            canonicalCount
        );
    }

    public ResolvedWorld resolve(NamespacedKey worldKey) {
        if (worldKey == null) {
            throw new IllegalArgumentException("worldKey must not be null");
        }

        String canonicalKey = worldKey.toString();
        String legacyName = configuredAliases.get(canonicalKey);
        if (legacyName == null) {
            legacyName = DEFAULT_LEGACY_ALIASES.get(canonicalKey);
        }
        if (legacyName == null) {
            legacyName = matchingLegacySelector(worldKey.getKey());
        }
        if (legacyName == null) {
            legacyName = worldKey.getKey();
        }
        return new ResolvedWorld(canonicalKey, legacyName);
    }

    public boolean isTracked(NamespacedKey worldKey) {
        if (allWorlds) {
            return true;
        }

        ResolvedWorld resolved = resolve(worldKey);
        return trackedSelectors.contains(resolved.getCanonicalKey())
            || trackedSelectors.contains(resolved.getLegacyName())
            || trackedSelectors.contains(worldKey.getKey());
    }

    public boolean isAllWorlds() {
        return allWorlds;
    }

    public int getLegacySelectorCount() {
        return legacySelectorCount;
    }

    public int getCanonicalSelectorCount() {
        return canonicalSelectorCount;
    }

    public int getConfiguredAliasCount() {
        return configuredAliases.size();
    }

    private String matchingLegacySelector(String keyValue) {
        for (String selector : trackedSelectors) {
            if (selector.indexOf(':') < 0 && selector.equals(keyValue)) {
                return selector;
            }
        }
        return null;
    }

    private static NamespacedKey parseKey(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return NamespacedKey.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static final class ResolvedWorld {
        private final String canonicalKey;
        private final String legacyName;

        private ResolvedWorld(String canonicalKey, String legacyName) {
            this.canonicalKey = canonicalKey;
            this.legacyName = legacyName;
        }

        public String getCanonicalKey() {
            return canonicalKey;
        }

        public String getLegacyName() {
            return legacyName;
        }
    }
}
