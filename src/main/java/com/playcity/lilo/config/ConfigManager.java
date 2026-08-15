package com.playcity.lilo.config;

import com.playcity.lilo.LILOPlugin;
import com.playcity.lilo.world.WorldIdentityPolicy;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IllegalFormatException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ConfigManager {

    private static final LegacyComponentSerializer MESSAGE_SERIALIZER = LegacyComponentSerializer.legacyAmpersand();

    private static final boolean DEFAULT_TRACKING_ENABLED = true;
    private static final String DEFAULT_API_URL = "http://localhost:3000/api/lilo";
    private static final String DEFAULT_SECRET_KEY = "your-secret-key-here";
    private static final String DEFAULT_SECRET_ENV = "LILO_SECRET_KEY";
    private static final boolean DEFAULT_INCLUDE_SECRET_IN_BODY = false;
    private static final boolean DEFAULT_ALLOW_INSECURE_HTTP = false;
    private static final int DEFAULT_TIMEOUT_MILLIS = 5000;
    private static final long DEFAULT_UPDATE_INTERVAL_TICKS = 20L;
    private static final int DEFAULT_BATCH_SIZE = 100;
    private static final boolean DEFAULT_SEND_STATIONARY = true;
    private static final double DEFAULT_MIN_MOVEMENT = 1.0;
    private static final int DEFAULT_POSITION_DECIMALS = 2;
    private static final int DEFAULT_ROTATION_DECIMALS = 1;
    private static final boolean DEFAULT_INCLUDE_ROTATION = true;
    private static final boolean DEFAULT_INCLUDE_DIMENSION = false;
    private static final boolean DEFAULT_INCLUDE_GAMEMODE = true;
    private static final boolean DEFAULT_INCLUDE_HEALTH = false;
    private static final boolean DEFAULT_INCLUDE_METADATA = false;
    private static final boolean DEFAULT_INCLUDE_SERVER_NAME = false;
    private static final boolean DEFAULT_INCLUDE_WORLD_KEY = false;
    private static final String DEFAULT_SERVER_NAME = "survival";
    private static final boolean DEFAULT_REQUIRE_TRACK_PERMISSION = true;
    private static final String DEFAULT_TRACK_PERMISSION = "lilo.track";
    private static final String DEFAULT_BYPASS_PERMISSION = "lilo.bypass";
    private static final int DEFAULT_THREAD_POOL_SIZE = 2;
    private static final int DEFAULT_MAX_QUEUED_REQUESTS = 256;
    private static final int DEFAULT_MAX_RETRIES = 3;
    private static final long DEFAULT_RETRY_DELAY_MILLIS = 1000L;
    private static final long DEFAULT_RETRY_MAX_DELAY_MILLIS = 30_000L;
    private static final double DEFAULT_RETRY_JITTER = 0.25;
    private static final int DEFAULT_CIRCUIT_BREAKER_FAILURES = 5;
    private static final long DEFAULT_CIRCUIT_BREAKER_OPEN_MILLIS = 10_000L;
    private static final boolean DEFAULT_DEBUG = false;
    private static final boolean DEFAULT_LOG_SUCCESS = false;
    private static final boolean DEFAULT_LOG_FAILURES = true;

    private static final Map<String, Object> MIGRATABLE_DEFAULTS = createMigratableDefaults();

    private static final String[] EXPECTED_CONFIG_KEYS = new String[] {
        "api.url",
        "api.secret-key",
        "api.secret-env",
        "api.include-secret-in-body",
        "api.allow-insecure-http",
        "api.timeout",
        "tracking.enabled",
        "tracking.update-interval",
        "tracking.batch-size",
        "tracking.send-stationary",
        "tracking.min-movement",
        "payload.position-decimals",
        "payload.rotation-decimals",
        "payload.include-rotation",
        "payload.include-dimension",
        "payload.include-gamemode",
        "payload.include-health",
        "payload.include-metadata",
        "payload.include-server-name",
        "payload.include-world-key",
        "server.name",
        "players.tracked-worlds",
        "players.world-aliases",
        "players.require-track-permission",
        "players.track-permission",
        "players.bypass-permission",
        "players.exclude-permissions",
        "players.hidden-gamemodes",
        "performance.thread-pool-size",
        "performance.max-queued-requests",
        "performance.max-retries",
        "performance.retry-delay",
        "performance.retry-max-delay",
        "performance.retry-jitter",
        "performance.circuit-breaker-failures",
        "performance.circuit-breaker-open-ms",
        "logging.debug",
        "logging.log-success",
        "logging.log-failures"
    };

    private static Map<String, Object> createMigratableDefaults() {
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("api.secret-env", DEFAULT_SECRET_ENV);
        defaults.put("api.include-secret-in-body", DEFAULT_INCLUDE_SECRET_IN_BODY);
        defaults.put("api.allow-insecure-http", DEFAULT_ALLOW_INSECURE_HTTP);
        defaults.put("payload.position-decimals", DEFAULT_POSITION_DECIMALS);
        defaults.put("payload.rotation-decimals", DEFAULT_ROTATION_DECIMALS);
        defaults.put("payload.include-rotation", DEFAULT_INCLUDE_ROTATION);
        defaults.put("payload.include-dimension", DEFAULT_INCLUDE_DIMENSION);
        defaults.put("payload.include-gamemode", DEFAULT_INCLUDE_GAMEMODE);
        defaults.put("payload.include-health", DEFAULT_INCLUDE_HEALTH);
        defaults.put("payload.include-metadata", DEFAULT_INCLUDE_METADATA);
        defaults.put("payload.include-server-name", DEFAULT_INCLUDE_SERVER_NAME);
        defaults.put("payload.include-world-key", DEFAULT_INCLUDE_WORLD_KEY);
        defaults.put("players.require-track-permission", DEFAULT_REQUIRE_TRACK_PERMISSION);
        defaults.put("players.track-permission", DEFAULT_TRACK_PERMISSION);
        defaults.put("players.bypass-permission", DEFAULT_BYPASS_PERMISSION);
        defaults.put("performance.max-queued-requests", DEFAULT_MAX_QUEUED_REQUESTS);
        defaults.put("performance.retry-max-delay", DEFAULT_RETRY_MAX_DELAY_MILLIS);
        defaults.put("performance.retry-jitter", DEFAULT_RETRY_JITTER);
        defaults.put("performance.circuit-breaker-failures", DEFAULT_CIRCUIT_BREAKER_FAILURES);
        defaults.put("performance.circuit-breaker-open-ms", DEFAULT_CIRCUIT_BREAKER_OPEN_MILLIS);
        return Collections.unmodifiableMap(defaults);
    }

    static Map<String, Object> getMigratableDefaults() {
        return MIGRATABLE_DEFAULTS;
    }

    private final LILOPlugin plugin;

    private boolean trackingEnabled;
    private String apiUrl;
    private String secretKey;
    private String secretEnv;
    private boolean includeSecretInBody;
    private boolean allowInsecureHttp;
    private int timeoutMillis;
    private long updateIntervalTicks;
    private int batchSize;
    private boolean sendStationary;
    private double minMovement;
    private double minMovementSquared;
    private int positionDecimals;
    private int rotationDecimals;
    private double positionScale;
    private double rotationScale;
    private boolean includeRotation;
    private boolean includeDimension;
    private boolean includeGamemode;
    private boolean includeHealth;
    private boolean includeMetadata;
    private boolean includeServerName;
    private boolean includeWorldKey;
    private String serverName;
    private WorldIdentityPolicy worldIdentityPolicy;
    private boolean requireTrackPermission;
    private String trackPermission;
    private String bypassPermission;
    private Set<String> excludePermissions;
    private Set<GameMode> hiddenGamemodes;
    private int threadPoolSize;
    private int maxQueuedRequests;
    private int maxRetries;
    private long retryDelayMillis;
    private long retryMaxDelayMillis;
    private double retryJitter;
    private int circuitBreakerFailures;
    private long circuitBreakerOpenMillis;
    private boolean debug;
    private boolean logSuccess;
    private boolean logFailures;
    private List<String> validationErrors = Collections.emptyList();

    public ConfigManager(LILOPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration config = plugin.getConfig();
        warnMissingConfigKeys(config);

        trackingEnabled = config.getBoolean("tracking.enabled", DEFAULT_TRACKING_ENABLED);

        String rawUrl = config.getString("api.url", DEFAULT_API_URL);
        apiUrl = normalizeBaseUrl(rawUrl);

        secretEnv = config.getString("api.secret-env", DEFAULT_SECRET_ENV);
        String configuredSecret = config.getString("api.secret-key", DEFAULT_SECRET_KEY);
        String environmentSecret = readEnvironmentSecret(secretEnv);
        secretKey = environmentSecret == null ? configuredSecret : environmentSecret;
        includeSecretInBody = config.getBoolean("api.include-secret-in-body", DEFAULT_INCLUDE_SECRET_IN_BODY);
        allowInsecureHttp = config.getBoolean("api.allow-insecure-http", DEFAULT_ALLOW_INSECURE_HTTP);
        timeoutMillis = clampInt(config.getInt("api.timeout", DEFAULT_TIMEOUT_MILLIS), 100, 120_000);

        updateIntervalTicks = Math.max(1L, config.getLong("tracking.update-interval", DEFAULT_UPDATE_INTERVAL_TICKS));
        batchSize = Math.max(1, config.getInt("tracking.batch-size", DEFAULT_BATCH_SIZE));
        sendStationary = config.getBoolean("tracking.send-stationary", DEFAULT_SEND_STATIONARY);
        minMovement = Math.max(0.0, config.getDouble("tracking.min-movement", DEFAULT_MIN_MOVEMENT));
        minMovementSquared = minMovement * minMovement;

        positionDecimals = clampInt(config.getInt("payload.position-decimals", DEFAULT_POSITION_DECIMALS), -1, 6);
        rotationDecimals = clampInt(config.getInt("payload.rotation-decimals", DEFAULT_ROTATION_DECIMALS), -1, 6);
        positionScale = positionDecimals < 0 ? 0.0 : Math.pow(10.0, positionDecimals);
        rotationScale = rotationDecimals < 0 ? 0.0 : Math.pow(10.0, rotationDecimals);

        includeRotation = config.getBoolean("payload.include-rotation", DEFAULT_INCLUDE_ROTATION);
        includeDimension = config.getBoolean("payload.include-dimension", DEFAULT_INCLUDE_DIMENSION);
        includeGamemode = config.getBoolean("payload.include-gamemode", DEFAULT_INCLUDE_GAMEMODE);
        includeHealth = config.getBoolean("payload.include-health", DEFAULT_INCLUDE_HEALTH);
        includeMetadata = config.getBoolean("payload.include-metadata", DEFAULT_INCLUDE_METADATA);
        includeServerName = config.getBoolean("payload.include-server-name", DEFAULT_INCLUDE_SERVER_NAME);
        includeWorldKey = config.getBoolean("payload.include-world-key", DEFAULT_INCLUDE_WORLD_KEY);

        serverName = config.getString("server.name", DEFAULT_SERVER_NAME);

        List<String> worlds = readTrackedWorlds(config);
        Map<String, String> worldAliases = readWorldAliases(config);
        worldIdentityPolicy = WorldIdentityPolicy.create(
            worlds,
            worldAliases,
            message -> plugin.getLogger().warning("World configuration: " + message)
        );

        requireTrackPermission = config.getBoolean("players.require-track-permission", DEFAULT_REQUIRE_TRACK_PERMISSION);
        trackPermission = config.getString("players.track-permission", DEFAULT_TRACK_PERMISSION);
        bypassPermission = config.getString("players.bypass-permission", DEFAULT_BYPASS_PERMISSION);

        List<String> excludes = config.getStringList("players.exclude-permissions");
        if (excludes == null || excludes.isEmpty()) {
            excludePermissions = Collections.emptySet();
        } else {
            excludePermissions = new HashSet<>(excludes);
        }

        hiddenGamemodes = new HashSet<>();
        for (String gm : config.getStringList("players.hidden-gamemodes")) {
            if (gm == null || gm.trim().isEmpty()) {
                continue;
            }
            try {
                hiddenGamemodes.add(GameMode.valueOf(gm.trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Invalid gamemode in config: " + gm);
            }
        }

        threadPoolSize = Math.max(1, config.getInt("performance.thread-pool-size", DEFAULT_THREAD_POOL_SIZE));
        maxQueuedRequests = Math.max(1, config.getInt("performance.max-queued-requests", DEFAULT_MAX_QUEUED_REQUESTS));
        maxRetries = Math.max(0, config.getInt("performance.max-retries", DEFAULT_MAX_RETRIES));
        retryDelayMillis = Math.max(0L, config.getLong("performance.retry-delay", DEFAULT_RETRY_DELAY_MILLIS));
        retryMaxDelayMillis = clampLong(
            config.getLong("performance.retry-max-delay", DEFAULT_RETRY_MAX_DELAY_MILLIS),
            retryDelayMillis,
            300_000L
        );
        retryJitter = clampDouble(config.getDouble("performance.retry-jitter", DEFAULT_RETRY_JITTER), 0.0, 1.0);
        circuitBreakerFailures = Math.max(1, config.getInt("performance.circuit-breaker-failures", DEFAULT_CIRCUIT_BREAKER_FAILURES));
        circuitBreakerOpenMillis = clampLong(
            config.getLong("performance.circuit-breaker-open-ms", DEFAULT_CIRCUIT_BREAKER_OPEN_MILLIS),
            1000L,
            300_000L
        );

        debug = config.getBoolean("logging.debug", DEFAULT_DEBUG);
        logSuccess = config.getBoolean("logging.log-success", DEFAULT_LOG_SUCCESS);
        logFailures = config.getBoolean("logging.log-failures", DEFAULT_LOG_FAILURES);

        validationErrors = Collections.unmodifiableList(validateOperationalConfig());
        if (includeSecretInBody) {
            plugin.getLogger().warning("api.include-secret-in-body is enabled for legacy compatibility; prefer header-only authentication");
        }
    }

    private static String readEnvironmentSecret(String variableName) {
        if (variableName == null || variableName.trim().isEmpty()) {
            return null;
        }
        String value = System.getenv(variableName.trim());
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private List<String> validateOperationalConfig() {
        List<String> errors = new ArrayList<>();
        URI uri = null;
        try {
            uri = new URI(apiUrl);
        } catch (URISyntaxException e) {
            errors.add("api.url is not a valid URI");
        }

        if (uri != null) {
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                errors.add("api.url must use http or https");
            }
            if (host == null || host.trim().isEmpty()) {
                errors.add("api.url must include a host");
            } else if ("http".equalsIgnoreCase(scheme) && !allowInsecureHttp && !isLoopbackHost(host)) {
                errors.add("api.url must use https for non-loopback hosts, or api.allow-insecure-http must be enabled");
            }
        }

        if (secretKey == null || secretKey.trim().isEmpty() || DEFAULT_SECRET_KEY.equals(secretKey)) {
            errors.add("api secret is missing or still uses the placeholder value");
        } else if (secretKey.length() < 32) {
            errors.add("api secret must contain at least 32 characters");
        }
        if (serverName == null || serverName.trim().isEmpty()) {
            errors.add("server.name must not be blank");
        }
        return errors;
    }

    private static boolean isLoopbackHost(String host) {
        String normalized = host.trim().toLowerCase();
        return "localhost".equals(normalized)
            || "::1".equals(normalized)
            || "[::1]".equals(normalized)
            || normalized.startsWith("127.");
    }

    private void warnMissingConfigKeys(FileConfiguration config) {
        List<String> missing = new ArrayList<>();
        for (String key : EXPECTED_CONFIG_KEYS) {
            if (!config.isSet(key)) {
                missing.add(key);
            }
        }

        if (!missing.isEmpty()) {
            plugin.getLogger().warning("config.yml is missing " + missing.size()
                + " key(s); built-in defaults will be used: " + String.join(", ", missing));
        }
    }

    private Map<String, String> readWorldAliases(FileConfiguration config) {
        if (!config.isSet("players.world-aliases")) {
            return Collections.emptyMap();
        }

        ConfigurationSection section = config.getConfigurationSection("players.world-aliases");
        if (section == null) {
            plugin.getLogger().warning("players.world-aliases must be a key-value map; built-in aliases will be used");
            return Collections.emptyMap();
        }

        Map<String, String> aliases = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            Object value = section.get(key);
            if (!(value instanceof String)) {
                plugin.getLogger().warning("players.world-aliases value must be text for key: " + key);
                continue;
            }
            aliases.put(key, (String) value);
        }
        return aliases;
    }

    private List<String> readTrackedWorlds(FileConfiguration config) {
        if (!config.isSet("players.tracked-worlds")) {
            return Collections.emptyList();
        }

        Object rawValue = config.get("players.tracked-worlds");
        if (!(rawValue instanceof List<?>)) {
            plugin.getLogger().warning("players.tracked-worlds must be a list; tracking will match no worlds");
            return Collections.singletonList("");
        }

        List<String> worlds = new ArrayList<>();
        for (Object entry : (List<?>) rawValue) {
            if (entry instanceof String) {
                worlds.add((String) entry);
            } else {
                plugin.getLogger().warning("players.tracked-worlds entries must be text; invalid entries will not match");
                worlds.add("");
            }
        }
        return worlds;
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long clampLong(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String normalizeBaseUrl(String url) {
        if (url == null) {
            return "";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    public boolean isTrackingEnabled() {
        return trackingEnabled;
    }

    public void setTrackingEnabled(boolean enabled) {
        this.trackingEnabled = enabled;
    }

    public String getApiUrl() {
        return apiUrl;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public String getSecretEnv() {
        return secretEnv;
    }

    public boolean shouldIncludeSecretInBody() {
        return includeSecretInBody;
    }

    public boolean isAllowInsecureHttp() {
        return allowInsecureHttp;
    }

    public int getTimeoutMillis() {
        return timeoutMillis;
    }

    public long getUpdateIntervalTicks() {
        return updateIntervalTicks;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public boolean shouldSendStationary() {
        return sendStationary;
    }

    public double getMinMovement() {
        return minMovement;
    }

    public double getMinMovementSquared() {
        return minMovementSquared;
    }

    public int getPositionDecimals() {
        return positionDecimals;
    }

    public int getRotationDecimals() {
        return rotationDecimals;
    }

    public double getPositionScale() {
        return positionScale;
    }

    public double getRotationScale() {
        return rotationScale;
    }

    public boolean shouldIncludeRotation() {
        return includeRotation;
    }

    public boolean shouldIncludeDimension() {
        return includeDimension;
    }

    public boolean shouldIncludeGamemode() {
        return includeGamemode;
    }

    public boolean shouldIncludeHealth() {
        return includeHealth;
    }

    public boolean shouldIncludeMetadata() {
        return includeMetadata;
    }

    public boolean shouldIncludeServerName() {
        return includeServerName;
    }

    public boolean shouldIncludeWorldKey() {
        return includeWorldKey;
    }

    public String getServerName() {
        return serverName;
    }

    public boolean isWorldTracked(NamespacedKey worldKey) {
        return worldIdentityPolicy.isTracked(worldKey);
    }

    public WorldIdentityPolicy.ResolvedWorld resolveWorld(NamespacedKey worldKey) {
        return worldIdentityPolicy.resolve(worldKey);
    }

    public WorldIdentityPolicy getWorldIdentityPolicy() {
        return worldIdentityPolicy;
    }

    public boolean isRequireTrackPermission() {
        return requireTrackPermission;
    }

    public String getTrackPermission() {
        return trackPermission;
    }

    public String getBypassPermission() {
        return bypassPermission;
    }

    public Set<String> getExcludePermissions() {
        return excludePermissions;
    }

    public boolean isGamemodeHidden(GameMode gamemode) {
        return hiddenGamemodes.contains(gamemode);
    }

    public int getThreadPoolSize() {
        return threadPoolSize;
    }

    public int getMaxQueuedRequests() {
        return maxQueuedRequests;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public long getRetryDelayMillis() {
        return retryDelayMillis;
    }

    public long getRetryMaxDelayMillis() {
        return retryMaxDelayMillis;
    }

    public double getRetryJitter() {
        return retryJitter;
    }

    public int getCircuitBreakerFailures() {
        return circuitBreakerFailures;
    }

    public long getCircuitBreakerOpenMillis() {
        return circuitBreakerOpenMillis;
    }

    public boolean isDebug() {
        return debug;
    }

    public boolean shouldLogSuccess() {
        return logSuccess;
    }

    public boolean shouldLogFailures() {
        return logFailures;
    }

    public boolean isOperationallyValid() {
        return validationErrors.isEmpty();
    }

    public List<String> getValidationErrors() {
        return validationErrors;
    }

    public Component formatMessage(String key, Object... args) {
        return MESSAGE_SERIALIZER.deserialize(renderMessage(key, args));
    }

    public Component formatPositionMessage(double x, double y, double z, String worldName) {
        String template = renderMessage("position-info", "world", worldName);
        try {
            return MESSAGE_SERIALIZER.deserialize(String.format(Locale.ROOT, template, x, y, z));
        } catch (IllegalFormatException e) {
            plugin.getLogger().warning("Invalid messages.position-info format; using the built-in fallback");
            String prefix = plugin.getConfig().getString("messages.prefix", "&7[&bLILO&7] ");
            return MESSAGE_SERIALIZER.deserialize(String.format(
                Locale.ROOT,
                prefix + "&7Your position: &bX:%.1f Y:%.1f Z:%.1f &7in &b%s",
                x,
                y,
                z,
                worldName
            ));
        }
    }

    private String renderMessage(String key, Object... args) {
        String message = plugin.getConfig().getString("messages." + key, "&cMessage not found: " + key);
        String prefix = plugin.getConfig().getString("messages.prefix", "&7[&bLILO&7] ");

        for (int i = 0; i + 1 < args.length; i += 2) {
            message = message.replace("%" + args[i] + "%", String.valueOf(args[i + 1]));
        }

        return prefix + message;
    }
}
