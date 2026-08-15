package com.playcity.lilo.tracking;

import com.playcity.lilo.LILOPlugin;
import com.playcity.lilo.api.LocationPublisher;
import com.playcity.lilo.config.ConfigManager;
import com.playcity.lilo.models.PlayerLocation;
import com.playcity.lilo.world.WorldIdentityPolicy.ResolvedWorld;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class LocationTracker {

    private final LILOPlugin plugin;
    private final ConfigManager config;
    private final Supplier<Collection<? extends Player>> onlinePlayers;
    private final BooleanSupplier primaryThread;
    private final Consumer<Runnable> mainThreadExecutor;
    private LocationPublisher publisher;

    private final Map<UUID, LastPosition> lastAcknowledgedPositions = new HashMap<>();
    private final Map<UUID, Long> lastTerminalSequences = new HashMap<>();
    private final Set<UUID> forceResync = new HashSet<>();
    private final Set<UUID> activeTrackedPlayers = new HashSet<>();
    private final AtomicLong sequence = new AtomicLong(System.currentTimeMillis() * 1000L);
    private final Location scratch = new Location(null, 0, 0, 0);

    public LocationTracker(LILOPlugin plugin, ConfigManager config, LocationPublisher publisher) {
        this(
            plugin,
            config,
            publisher,
            Bukkit::getOnlinePlayers,
            Bukkit::isPrimaryThread,
            task -> plugin.getServer().getScheduler().runTask(plugin, task)
        );
    }

    LocationTracker(
        LILOPlugin plugin,
        ConfigManager config,
        LocationPublisher publisher,
        Supplier<Collection<? extends Player>> onlinePlayers,
        BooleanSupplier primaryThread,
        Consumer<Runnable> mainThreadExecutor
    ) {
        this.plugin = plugin;
        this.config = config;
        this.onlinePlayers = onlinePlayers;
        this.primaryThread = primaryThread;
        this.mainThreadExecutor = mainThreadExecutor;
        setPublisher(publisher);
    }

    public LILOPlugin getPlugin() {
        return plugin;
    }

    public void setPublisher(LocationPublisher publisher) {
        if (this.publisher != null) {
            this.publisher.setLocationDeliveryListener(null);
        }
        this.publisher = publisher;
        if (publisher != null) {
            publisher.setLocationDeliveryListener(this::onLocationsDelivered);
        }
    }

    public void trackAllPlayers() {
        if (!config.isTrackingEnabled() || publisher == null) {
            return;
        }

        int batchSize = config.getBatchSize();
        List<PlayerLocation> batch = new ArrayList<>(batchSize);
        long now = System.currentTimeMillis();

        for (Player player : onlinePlayers.get()) {
            if (!shouldTrack(player)) {
                markUntracked(player.getUniqueId(), "tracking_excluded");
                continue;
            }

            PlayerLocation location = snapshot(player, now);
            if (location == null) {
                continue;
            }

            activeTrackedPlayers.add(player.getUniqueId());
            batch.add(location);
            if (batch.size() >= batchSize) {
                publisher.sendLocationUpdate(batch);
                batch = new ArrayList<>(batchSize);
            }
        }

        if (!batch.isEmpty()) {
            publisher.sendLocationUpdate(batch);
        }
    }

    public void forceResyncAllOnlinePlayers() {
        for (Player player : onlinePlayers.get()) {
            forceResync.add(player.getUniqueId());
        }
    }

    public void forceResync(UUID playerId) {
        forceResync.add(playerId);
    }

    public void trackPlayerJoin(Player player) {
        sendEventPush(player, "join", true);
    }

    public void trackPlayerQuit(Player player) {
        UUID playerId = player.getUniqueId();
        if (publisher != null && activeTrackedPlayers.contains(playerId)) {
            sendOffline(playerId, "disconnect", publisher);
        }
        clearPlayer(playerId);
    }

    public void clearPlayer(UUID playerId) {
        lastAcknowledgedPositions.remove(playerId);
        forceResync.remove(playerId);
        activeTrackedPlayers.remove(playerId);
    }

    public void resetPlayerPosition(UUID playerId) {
        lastAcknowledgedPositions.remove(playerId);
        forceResync.add(playerId);
    }

    public void clear() {
        lastAcknowledgedPositions.clear();
        forceResync.clear();
        activeTrackedPlayers.clear();
    }

    public void sendAllPlayersOffline() {
        sendTrackedPlayersOffline("server_shutdown");
    }

    public void sendTrackedPlayersOffline(String reason) {
        sendTrackedPlayersOffline(reason, publisher);
    }

    public void sendTrackedPlayersOffline(String reason, LocationPublisher targetPublisher) {
        if (targetPublisher == null) {
            clear();
            return;
        }
        for (UUID playerId : new HashSet<>(activeTrackedPlayers)) {
            sendOffline(playerId, reason, targetPublisher);
        }
        clear();
    }

    public int getTrackedPlayerCount() {
        return (int) onlinePlayers.get().stream().filter(this::shouldTrack).count();
    }

    public int getActiveTrackedPlayerCount() {
        return activeTrackedPlayers.size();
    }

    private PlayerLocation snapshot(Player player, long nowMs) {
        UUID uuid = player.getUniqueId();
        player.getLocation(scratch);
        World world = scratch.getWorld();
        if (world == null) {
            return null;
        }

        String worldKey = world.getKey().toString();
        double x = scratch.getX();
        double y = scratch.getY();
        double z = scratch.getZ();
        LastPosition acknowledged = lastAcknowledgedPositions.get(uuid);
        boolean forced = forceResync.remove(uuid);

        if (!forced && acknowledged != null && !config.shouldSendStationary()) {
            if (worldKey.equals(acknowledged.worldKey)) {
                double dx = x - acknowledged.x;
                double dy = y - acknowledged.y;
                double dz = z - acknowledged.z;
                if (dx * dx + dy * dy + dz * dz < config.getMinMovementSquared()) {
                    return null;
                }
            }
        }

        return buildLocation(player, scratch, nowMs);
    }

    private boolean sendEventPush(Player player, String event, boolean requireCurrentlyTrackable) {
        if (!config.isTrackingEnabled() || publisher == null) {
            return false;
        }
        if (requireCurrentlyTrackable && !shouldTrack(player)) {
            return false;
        }

        long now = System.currentTimeMillis();
        player.getLocation(scratch);
        if (scratch.getWorld() == null) {
            return false;
        }

        activeTrackedPlayers.add(player.getUniqueId());
        PlayerLocation location = buildLocation(player, scratch, now);
        location.setEvent(event);
        publisher.sendLocationEvent(location);
        return true;
    }

    private void markUntracked(UUID playerId, String reason) {
        boolean wasTracked = activeTrackedPlayers.remove(playerId);
        lastAcknowledgedPositions.remove(playerId);
        forceResync.remove(playerId);

        if (wasTracked && publisher != null) {
            sendOffline(playerId, reason, publisher);
        }
    }

    private void sendOffline(UUID playerId, String reason, LocationPublisher targetPublisher) {
        long now = System.currentTimeMillis();
        long terminalSequence = nextSequence();
        lastTerminalSequences.put(playerId, terminalSequence);
        targetPublisher.cancelPendingLocation(playerId);
        targetPublisher.sendPlayerOffline(playerId, reason, now, terminalSequence);
    }

    private void onLocationsDelivered(List<PlayerLocation> locations) {
        Runnable apply = () -> applyAcknowledgements(locations);
        if (primaryThread.getAsBoolean()) {
            apply.run();
            return;
        }
        if (!plugin.isEnabled()) {
            return;
        }
        mainThreadExecutor.accept(apply);
    }

    private void applyAcknowledgements(List<PlayerLocation> locations) {
        for (PlayerLocation location : locations) {
            UUID playerId;
            try {
                playerId = UUID.fromString(location.getUuid());
            } catch (IllegalArgumentException e) {
                continue;
            }

            long terminalSequence = lastTerminalSequences.getOrDefault(playerId, Long.MIN_VALUE);
            if (!activeTrackedPlayers.contains(playerId) || location.getSequence() <= terminalSequence) {
                continue;
            }

            LastPosition current = lastAcknowledgedPositions.get(playerId);
            if (current == null || current.sequence < location.getSequence()) {
                lastAcknowledgedPositions.put(playerId, new LastPosition(
                    location.getSequence(),
                    canonicalWorldKey(location),
                    location.getX(),
                    location.getY(),
                    location.getZ()
                ));
            }
        }
    }

    private boolean shouldTrack(Player player) {
        if (!config.isWorldTracked(player.getWorld().getKey())) {
            return false;
        }
        if (config.isRequireTrackPermission()) {
            String permission = config.getTrackPermission();
            if (permission != null && !permission.isEmpty() && !player.hasPermission(permission)) {
                return false;
            }
        }

        String bypass = config.getBypassPermission();
        if (bypass != null && !bypass.isEmpty() && player.hasPermission(bypass)) {
            return false;
        }
        for (String permission : config.getExcludePermissions()) {
            if (permission != null && !permission.isEmpty() && player.hasPermission(permission)) {
                return false;
            }
        }
        if (config.isGamemodeHidden(player.getGameMode())) {
            return false;
        }
        return !player.hasMetadata("vanished") && !player.isInvisible() && player.isOnline();
    }

    private PlayerLocation buildLocation(Player player, Location location, long nowMs) {
        World world = location.getWorld();
        if (world == null) {
            throw new IllegalArgumentException("location world must not be null");
        }
        ResolvedWorld worldIdentity = config.resolveWorld(world.getKey());

        PlayerLocation result = new PlayerLocation();
        result.setUuid(player.getUniqueId().toString());
        result.setUsername(player.getName());
        result.setWorld(worldIdentity.getLegacyName());
        result.setCanonicalWorldKey(worldIdentity.getCanonicalKey());
        if (config.shouldIncludeWorldKey()) {
            result.setWorldKey(worldIdentity.getCanonicalKey());
        }
        result.setX(roundPosition(location.getX()));
        result.setY(roundPosition(location.getY()));
        result.setZ(roundPosition(location.getZ()));
        result.setTimestamp(nowMs);
        result.setSequence(nextSequence());

        if (config.shouldIncludeRotation()) {
            result.setYaw(roundRotation(location.getYaw()));
            result.setPitch(roundRotation(location.getPitch()));
        }
        if (config.shouldIncludeServerName()) {
            result.setServerName(config.getServerName());
        }
        if (config.shouldIncludeDimension()) {
            result.setDimension(getDimension(world));
        }
        if (config.shouldIncludeGamemode()) {
            result.setGamemode(player.getGameMode().name().toLowerCase());
        }
        if (config.shouldIncludeHealth()) {
            result.setHealth((int) player.getHealth());
        }
        if (config.shouldIncludeMetadata()) {
            Map<String, Object> metadata = new HashMap<>(4);
            metadata.put("food", player.getFoodLevel());
            metadata.put("level", player.getLevel());
            metadata.put("flying", player.isFlying());
            result.setMetadata(metadata);
        }
        if (player.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
            result.setMode("spectator");
        }
        return result;
    }

    private long nextSequence() {
        return sequence.incrementAndGet();
    }

    private static String canonicalWorldKey(PlayerLocation location) {
        if (location.getCanonicalWorldKey() != null) {
            return location.getCanonicalWorldKey();
        }
        if (location.getWorldKey() != null) {
            return location.getWorldKey();
        }
        return location.getWorld();
    }

    private double roundPosition(double value) {
        int decimals = config.getPositionDecimals();
        if (decimals < 0) {
            return value;
        }
        double scale = config.getPositionScale();
        return Math.round(value * scale) / scale;
    }

    private float roundRotation(float value) {
        int decimals = config.getRotationDecimals();
        if (decimals < 0) {
            return value;
        }
        double scale = config.getRotationScale();
        return (float) (Math.round(value * scale) / scale);
    }

    private static String getDimension(World world) {
        World.Environment environment = world.getEnvironment();
        if (environment == World.Environment.NETHER) {
            return "nether";
        }
        if (environment == World.Environment.THE_END) {
            return "end";
        }
        return "overworld";
    }

    private static final class LastPosition {
        private final long sequence;
        private final String worldKey;
        private final double x;
        private final double y;
        private final double z;

        private LastPosition(long sequence, String worldKey, double x, double y, double z) {
            this.sequence = sequence;
            this.worldKey = worldKey;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
