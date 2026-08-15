package com.playcity.lilo.models;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerLocationSerializationTest {

    @Test
    void omittedOptionalFieldsAreNotSerializedAsZero() {
        PlayerLocation location = new PlayerLocation();
        location.setUuid("00000000-0000-0000-0000-000000000001");
        location.setWorld("world");
        location.setCanonicalWorldKey("minecraft:overworld");
        location.setX(1.0);
        location.setY(64.0);
        location.setZ(2.0);
        location.setTimestamp(1000L);
        location.setSequence(1001L);

        String json = new Gson().toJson(location);

        assertFalse(json.contains("\"yaw\""));
        assertFalse(json.contains("\"pitch\""));
        assertFalse(json.contains("\"health\""));
        assertFalse(json.contains("\"worldKey\""));
        assertFalse(json.contains("canonicalWorldKey"));
        assertTrue(json.contains("\"sequence\":1001"));
    }

    @Test
    void canonicalWorldKeyCanBeAddedWithoutReplacingLegacyWorld() {
        PlayerLocation location = new PlayerLocation();
        location.setWorld("world");
        location.setWorldKey("minecraft:overworld");
        location.setCanonicalWorldKey("minecraft:overworld");

        String json = new Gson().toJson(location);

        assertTrue(json.contains("\"world\":\"world\""));
        assertTrue(json.contains("\"worldKey\":\"minecraft:overworld\""));
        assertFalse(json.contains("canonicalWorldKey"));
    }
}
