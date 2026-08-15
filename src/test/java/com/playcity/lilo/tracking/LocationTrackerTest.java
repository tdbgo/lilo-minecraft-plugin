package com.playcity.lilo.tracking;

import com.playcity.lilo.LILOPlugin;
import com.playcity.lilo.api.LocationPublisher;
import com.playcity.lilo.config.ConfigManager;
import com.playcity.lilo.models.PlayerLocation;
import com.playcity.lilo.world.WorldIdentityPolicy;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LocationTrackerTest {

    private final AtomicBoolean bypass = new AtomicBoolean(false);
    private final AtomicBoolean includeWorldKey = new AtomicBoolean(false);
    private final AtomicReference<Location> currentLocation = new AtomicReference<>();

    private RecordingPublisher publisher;
    private LocationTracker tracker;
    private Player player;
    private World world;

    @BeforeEach
    void setUp() {
        LILOPlugin plugin = mock(LILOPlugin.class);
        ConfigManager config = mock(ConfigManager.class);
        publisher = new RecordingPublisher();
        world = mock(World.class);
        player = mock(Player.class);

        NamespacedKey worldKey = NamespacedKey.minecraft("overworld");
        WorldIdentityPolicy worldPolicy = WorldIdentityPolicy.create(
            List.of("world"),
            Collections.emptyMap(),
            null
        );
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        currentLocation.set(new Location(world, 0.0, 64.0, 0.0));

        when(world.getKey()).thenReturn(worldKey);
        when(world.getEnvironment()).thenReturn(World.Environment.NORMAL);
        when(player.getUniqueId()).thenReturn(playerId);
        when(player.getName()).thenReturn("Alice");
        when(player.getWorld()).thenReturn(world);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.isOnline()).thenReturn(true);
        when(player.isInvisible()).thenReturn(false);
        when(player.hasMetadata("vanished")).thenReturn(false);
        when(player.hasPermission(anyString())).thenAnswer(invocation ->
            "lilo.bypass".equals(invocation.getArgument(0)) && bypass.get()
        );
        when(player.getLocation(any(Location.class))).thenAnswer(invocation -> {
            Location source = currentLocation.get();
            Location target = invocation.getArgument(0);
            target.setWorld(source.getWorld());
            target.setX(source.getX());
            target.setY(source.getY());
            target.setZ(source.getZ());
            target.setYaw(source.getYaw());
            target.setPitch(source.getPitch());
            return target;
        });

        when(config.isTrackingEnabled()).thenReturn(true);
        when(config.getBatchSize()).thenReturn(100);
        when(config.shouldSendStationary()).thenReturn(false);
        when(config.getMinMovementSquared()).thenReturn(1.0);
        when(config.isWorldTracked(any(NamespacedKey.class))).thenReturn(true);
        when(config.isRequireTrackPermission()).thenReturn(false);
        when(config.getBypassPermission()).thenReturn("lilo.bypass");
        when(config.getExcludePermissions()).thenReturn(Collections.emptySet());
        when(config.isGamemodeHidden(any(GameMode.class))).thenReturn(false);
        when(config.resolveWorld(any(NamespacedKey.class))).thenAnswer(invocation ->
            worldPolicy.resolve(invocation.getArgument(0))
        );
        when(config.shouldIncludeWorldKey()).thenAnswer(ignored -> includeWorldKey.get());
        when(config.getPositionDecimals()).thenReturn(2);
        when(config.getPositionScale()).thenReturn(100.0);
        when(config.shouldIncludeRotation()).thenReturn(false);
        when(config.shouldIncludeServerName()).thenReturn(false);
        when(config.shouldIncludeDimension()).thenReturn(false);
        when(config.shouldIncludeGamemode()).thenReturn(false);
        when(config.shouldIncludeHealth()).thenReturn(false);
        when(config.shouldIncludeMetadata()).thenReturn(false);

        tracker = new LocationTracker(
            plugin,
            config,
            publisher,
            () -> List.of(player),
            () -> true,
            Runnable::run
        );
    }

    @Test
    void unacknowledgedLocationRemainsEligibleForResend() {
        tracker.trackAllPlayers();
        tracker.trackAllPlayers();
        assertEquals(2, publisher.locationBatches.size());
        PlayerLocation first = publisher.locationBatches.get(0).get(0);
        assertEquals("world", first.getWorld());
        assertEquals(world.getKey().toString(), first.getCanonicalWorldKey());
        assertNull(first.getWorldKey());

        publisher.acknowledgeLatestBatch();
        tracker.trackAllPlayers();
        assertEquals(2, publisher.locationBatches.size());

        currentLocation.set(new Location(world, 2.0, 64.0, 0.0));
        tracker.trackAllPlayers();
        assertEquals(3, publisher.locationBatches.size());
    }

    @Test
    void trackingExclusionCancelsPendingLocationBeforeOffline() {
        tracker.trackAllPlayers();
        publisher.acknowledgeLatestBatch();

        bypass.set(true);
        tracker.trackAllPlayers();

        int cancelIndex = publisher.operations.lastIndexOf("cancel:" + player.getUniqueId());
        int offlineIndex = publisher.operations.lastIndexOf("offline:tracking_excluded");
        assertTrue(cancelIndex >= 0);
        assertTrue(offlineIndex > cancelIndex);
        assertTrue(publisher.lastOfflineSequence > publisher.lastDeliveredSequence);
    }

    @Test
    void optionalWorldKeyIsAddedAlongsideLegacyWorld() {
        includeWorldKey.set(true);

        tracker.trackAllPlayers();

        PlayerLocation location = publisher.locationBatches.get(0).get(0);
        assertEquals("world", location.getWorld());
        assertEquals(world.getKey().toString(), location.getWorldKey());
    }

    private static final class RecordingPublisher implements LocationPublisher {
        private final List<List<PlayerLocation>> locationBatches = new ArrayList<>();
        private final List<String> operations = new ArrayList<>();
        private LocationDeliveryListener listener;
        private long lastDeliveredSequence;
        private long lastOfflineSequence;

        @Override
        public void sendLocationUpdate(List<PlayerLocation> locations) {
            List<PlayerLocation> copy = new ArrayList<>(locations);
            locationBatches.add(copy);
            operations.add("location");
        }

        @Override
        public void sendLocationEvent(PlayerLocation location) {
            sendLocationUpdate(Collections.singletonList(location));
        }

        @Override
        public void sendPlayerOffline(UUID playerId, String reason, long timestamp, long sequence) {
            lastOfflineSequence = sequence;
            operations.add("offline:" + reason);
        }

        @Override
        public void cancelPendingLocation(UUID playerId) {
            operations.add("cancel:" + playerId);
        }

        @Override
        public void setLocationDeliveryListener(LocationDeliveryListener listener) {
            this.listener = listener;
        }

        private void acknowledgeLatestBatch() {
            List<PlayerLocation> latest = locationBatches.get(locationBatches.size() - 1);
            lastDeliveredSequence = latest.stream().mapToLong(PlayerLocation::getSequence).max().orElseThrow();
            listener.onDelivered(latest);
        }
    }
}
