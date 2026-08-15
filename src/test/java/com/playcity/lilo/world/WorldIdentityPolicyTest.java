package com.playcity.lilo.world;

import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldIdentityPolicyTest {

    @Test
    void legacySelectorsMatchCanonicalVanillaKeys() {
        WorldIdentityPolicy policy = WorldIdentityPolicy.create(
            List.of("world", "world_nether"),
            Map.of(),
            null
        );

        assertTrue(policy.isTracked(NamespacedKey.minecraft("overworld")));
        assertTrue(policy.isTracked(NamespacedKey.minecraft("the_nether")));
        assertFalse(policy.isTracked(NamespacedKey.minecraft("the_end")));
        assertEquals("world", policy.resolve(NamespacedKey.minecraft("overworld")).getLegacyName());
    }

    @Test
    void canonicalSelectorAndExplicitAliasPreserveLegacyPayloadName() {
        WorldIdentityPolicy policy = WorldIdentityPolicy.create(
            List.of("playcity:city"),
            Map.of("playcity:city", "city_legacy"),
            null
        );

        WorldIdentityPolicy.ResolvedWorld resolved = policy.resolve(NamespacedKey.fromString("playcity:city"));
        assertTrue(policy.isTracked(NamespacedKey.fromString("playcity:city")));
        assertEquals("playcity:city", resolved.getCanonicalKey());
        assertEquals("city_legacy", resolved.getLegacyName());
    }

    @Test
    void invalidNonEmptyConfigurationDoesNotExpandToAllWorlds() {
        List<String> warnings = new ArrayList<>();
        WorldIdentityPolicy policy = WorldIdentityPolicy.create(
            List.of(" "),
            Map.of("not a key", "legacy"),
            warnings::add
        );

        assertFalse(policy.isAllWorlds());
        assertFalse(policy.isTracked(NamespacedKey.minecraft("overworld")));
        assertEquals(2, warnings.size());
    }
}
