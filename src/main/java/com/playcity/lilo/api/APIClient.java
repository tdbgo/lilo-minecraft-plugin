package com.playcity.lilo.api;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.playcity.lilo.LILOPlugin;
import com.playcity.lilo.config.ConfigManager;
import com.playcity.lilo.models.PlayerLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public class APIClient implements LocationPublisher {

    static final int SCHEMA_VERSION = 2;

    private static final String PUSH_ENDPOINT = "/players/push";
    private static final String OFFLINE_ENDPOINT = "/players/%s/offline";
    private static final String TEST_ENDPOINT = "/players/current";
    private static final long LOG_THROTTLE_MILLIS = 10_000L;

    private final LILOPlugin plugin;
    private final Gson gson;
    private final ThreadPoolExecutor executor;
    private final ScheduledExecutorService scheduler;

    // Immutable configuration snapshot. Reload creates a new client instead of mutating in-flight requests.
    private final String apiUrl;
    private final String secretKey;
    private final String serverName;
    private final boolean includeSecretInBody;
    private final int timeoutMillis;
    private final int batchSize;
    private final int maxQueuedRequests;
    private final int maxRetries;
    private final long retryDelayMillis;
    private final long retryMaxDelayMillis;
    private final double retryJitter;
    private final int circuitBreakerFailures;
    private final long circuitBreakerOpenMillis;
    private final boolean debug;
    private final boolean logSuccess;
    private final boolean logFailures;

    private final Object locationLock = new Object();
    private final Map<String, PlayerLocation> pendingLocationUpdates = new LinkedHashMap<>();
    private final AtomicBoolean locationFlushScheduled = new AtomicBoolean(false);
    private final AtomicBoolean shutdownStarted = new AtomicBoolean(false);

    private final AtomicLong sentRequestCount = new AtomicLong(0);
    private final AtomicLong failedRequestCount = new AtomicLong(0);
    private final AtomicLong droppedRequestCount = new AtomicLong(0);
    private final AtomicLong skippedRealtimeFlushCount = new AtomicLong(0);
    private final AtomicLong consecutiveFailureCount = new AtomicLong(0);
    private final AtomicLong circuitOpenUntilMs = new AtomicLong(0);
    private final AtomicLong lastSuccessMs = new AtomicLong(0);
    private final AtomicLong lastFailureMs = new AtomicLong(0);
    private final AtomicLong lastQueueFullLogMs = new AtomicLong(0);
    private final AtomicLong lastFailureLogMs = new AtomicLong(0);

    private volatile int lastResponseCode = -1;
    private volatile String lastFailureMessage = "";
    private volatile LocationDeliveryListener deliveryListener;

    public APIClient(LILOPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.gson = new GsonBuilder().create();
        this.apiUrl = config.getApiUrl();
        this.secretKey = config.getSecretKey();
        this.serverName = config.getServerName();
        this.includeSecretInBody = config.shouldIncludeSecretInBody();
        this.timeoutMillis = config.getTimeoutMillis();
        this.batchSize = config.getBatchSize();
        this.maxQueuedRequests = config.getMaxQueuedRequests();
        this.maxRetries = config.getMaxRetries();
        this.retryDelayMillis = config.getRetryDelayMillis();
        this.retryMaxDelayMillis = config.getRetryMaxDelayMillis();
        this.retryJitter = config.getRetryJitter();
        this.circuitBreakerFailures = config.getCircuitBreakerFailures();
        this.circuitBreakerOpenMillis = config.getCircuitBreakerOpenMillis();
        this.debug = config.isDebug();
        this.logSuccess = config.shouldLogSuccess();
        this.logFailures = config.shouldLogFailures();

        this.executor = new ThreadPoolExecutor(
            config.getThreadPoolSize(),
            config.getThreadPoolSize(),
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(maxQueuedRequests),
            new NamedThreadFactory("lilo-http"),
            new ThreadPoolExecutor.AbortPolicy()
        );
        this.scheduler = Executors.newSingleThreadScheduledExecutor(new NamedThreadFactory("lilo-retry"));
    }

    @Override
    public void setLocationDeliveryListener(LocationDeliveryListener listener) {
        this.deliveryListener = listener;
    }

    @Override
    public void sendLocationUpdate(List<PlayerLocation> locations) {
        if (locations == null || locations.isEmpty() || shutdownStarted.get()) {
            return;
        }

        int accepted = 0;
        synchronized (locationLock) {
            for (PlayerLocation location : locations) {
                if (location == null || location.getUuid() == null) {
                    continue;
                }
                PlayerLocation existing = pendingLocationUpdates.get(location.getUuid());
                if (existing == null || existing.getSequence() < location.getSequence()) {
                    pendingLocationUpdates.put(location.getUuid(), location);
                }
                accepted++;
            }
        }

        if (accepted > 0) {
            scheduleLocationFlush();
        }
    }

    @Override
    public void sendLocationEvent(PlayerLocation location) {
        if (location == null || shutdownStarted.get()) {
            return;
        }
        List<PlayerLocation> deliveredLocations = Collections.singletonList(location);
        LocationPushRequest request = new LocationPushRequest(bodySecret(), serverName, deliveredLocations);
        enqueueSerializedRequest(PUSH_ENDPOINT, "POST", gson.toJson(request), 0, true, true, deliveredLocations);
    }

    @Override
    public void sendPlayerOffline(UUID playerId, String reason, long timestamp, long sequence) {
        if (playerId == null || shutdownStarted.get()) {
            return;
        }
        cancelPendingLocation(playerId);
        OfflineRequest request = new OfflineRequest(
            bodySecret(),
            serverName,
            playerId.toString(),
            reason == null ? "disconnect" : reason,
            timestamp,
            sequence
        );
        String endpoint = String.format(OFFLINE_ENDPOINT, playerId);
        enqueueSerializedRequest(endpoint, "POST", gson.toJson(request), 0, true, true, null);
    }

    @Override
    public void cancelPendingLocation(UUID playerId) {
        if (playerId == null) {
            return;
        }
        synchronized (locationLock) {
            pendingLocationUpdates.remove(playerId.toString());
        }
    }

    public CompletableFuture<RequestResult> testConnection() {
        return enqueueSerializedRequest(TEST_ENDPOINT, "GET", null, 0, false, true, null);
    }

    public boolean hasSameReceiver(APIClient other) {
        return other != null
            && Objects.equals(apiUrl, other.apiUrl)
            && Objects.equals(serverName, other.serverName);
    }

    public String getApiUrl() {
        return apiUrl;
    }

    public String getServerName() {
        return serverName;
    }

    private String bodySecret() {
        return includeSecretInBody ? secretKey : null;
    }

    private void scheduleLocationFlush() {
        if (shutdownStarted.get() || !locationFlushScheduled.compareAndSet(false, true)) {
            return;
        }

        try {
            executor.execute(this::flushLocationUpdates);
        } catch (RejectedExecutionException e) {
            locationFlushScheduled.set(false);
            recordQueueRejected("realtime location flush");
        }
    }

    private void flushLocationUpdates() {
        boolean failed = false;
        try {
            if (isCircuitOpen()) {
                skippedRealtimeFlushCount.incrementAndGet();
                failed = true;
                return;
            }

            List<PlayerLocation> drained = drainPendingLocationUpdates();
            if (drained.isEmpty()) {
                return;
            }

            for (int i = 0; i < drained.size(); i += batchSize) {
                if (isCircuitOpen()) {
                    skippedRealtimeFlushCount.incrementAndGet();
                    failed = true;
                    break;
                }
                int end = Math.min(i + batchSize, drained.size());
                List<PlayerLocation> batch = new ArrayList<>(drained.subList(i, end));
                if (!sendPushBatch(batch)) {
                    failed = true;
                    break;
                }
            }
        } finally {
            locationFlushScheduled.set(false);
            if (!failed && !isCircuitOpen() && getPendingLocationUpdateCount() > 0) {
                scheduleLocationFlush();
            }
        }
    }

    private List<PlayerLocation> drainPendingLocationUpdates() {
        synchronized (locationLock) {
            if (pendingLocationUpdates.isEmpty()) {
                return Collections.emptyList();
            }
            List<PlayerLocation> drained = new ArrayList<>(pendingLocationUpdates.values());
            pendingLocationUpdates.clear();
            return drained;
        }
    }

    private boolean sendPushBatch(List<PlayerLocation> locations) {
        LocationPushRequest request = new LocationPushRequest(bodySecret(), serverName, locations);
        RequestResult result = sendRequest(PUSH_ENDPOINT, "POST", gson.toJson(request), 0, false, false, locations);
        return result.isSuccess();
    }

    private CompletableFuture<RequestResult> enqueueSerializedRequest(
        String endpoint,
        String method,
        String json,
        int retryCount,
        boolean retryable,
        boolean allowDuringCircuit,
        List<PlayerLocation> deliveredLocations
    ) {
        CompletableFuture<RequestResult> future = new CompletableFuture<>();
        if (shutdownStarted.get()) {
            future.complete(RequestResult.rejected(endpoint, "HTTP client is shutting down"));
            return future;
        }
        try {
            executor.execute(() -> future.complete(
                sendRequest(endpoint, method, json, retryCount, retryable, allowDuringCircuit, deliveredLocations)
            ));
        } catch (RejectedExecutionException e) {
            recordQueueRejected(endpoint);
            future.complete(RequestResult.rejected(endpoint, "HTTP queue is full"));
        }
        return future;
    }

    private RequestResult sendRequest(
        String endpoint,
        String method,
        String json,
        int retryCount,
        boolean retryable,
        boolean allowDuringCircuit,
        List<PlayerLocation> deliveredLocations
    ) {
        if (!allowDuringCircuit && isCircuitOpen()) {
            skippedRealtimeFlushCount.incrementAndGet();
            return RequestResult.skipped(endpoint, "circuit breaker is open");
        }

        HttpURLConnection connection = null;
        int responseCode = -1;
        long retryAfterMillis = 0L;

        try {
            URL url = URI.create(apiUrl + endpoint).toURL();
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(timeoutMillis);
            connection.setReadTimeout(timeoutMillis);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "LILO/" + plugin.getPluginMeta().getVersion());
            connection.setRequestProperty("X-Secret-Key", secretKey);

            if (json != null) {
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream os = connection.getOutputStream()) {
                    os.write(bytes);
                }
            }

            responseCode = connection.getResponseCode();
            retryAfterMillis = parseRetryAfterMillis(connection.getHeaderField("Retry-After"));
            drainResponse(connection, responseCode);

            if (responseCode >= 200 && responseCode < 300) {
                recordSuccess(responseCode);
                notifyDelivered(deliveredLocations);
                if (logSuccess) {
                    plugin.getLogger().info("Sent " + endpoint + " (" + responseCode + ")");
                }
                return RequestResult.success(endpoint, responseCode);
            }
            throw new HttpStatusException(responseCode, retryAfterMillis);

        } catch (Exception e) {
            boolean transientFailure = responseCode < 0 ? e instanceof IOException : isRetryableStatus(responseCode);
            recordFailure(endpoint, responseCode, e, transientFailure);

            if (retryable && transientFailure && retryCount < maxRetries) {
                long delay = retryDelayWithJitter(retryCount + 1, retryAfterMillis);
                scheduleRetry(endpoint, method, json, retryCount + 1, allowDuringCircuit, deliveredLocations, delay);
            }
            return RequestResult.failure(endpoint, responseCode, e.getMessage());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void scheduleRetry(
        String endpoint,
        String method,
        String json,
        int retryCount,
        boolean allowDuringCircuit,
        List<PlayerLocation> deliveredLocations,
        long delayMillis
    ) {
        try {
            scheduler.schedule(
                () -> enqueueSerializedRequest(endpoint, method, json, retryCount, true, allowDuringCircuit, deliveredLocations),
                delayMillis,
                TimeUnit.MILLISECONDS
            );
            if (debug) {
                plugin.getLogger().info("Retrying " + endpoint + " in " + delayMillis + " ms (attempt " + retryCount + ")");
            }
        } catch (RejectedExecutionException e) {
            recordQueueRejected(endpoint + " retry");
        }
    }

    static boolean isRetryableStatus(int responseCode) {
        return responseCode == 408
            || responseCode == 425
            || responseCode == 429
            || (responseCode >= 500 && responseCode <= 599);
    }

    static long exponentialDelayMillis(long baseDelayMillis, long maxDelayMillis, int retryAttempt) {
        if (baseDelayMillis <= 0L) {
            return 0L;
        }
        int shift = Math.max(0, Math.min(30, retryAttempt - 1));
        long multiplier = 1L << shift;
        if (baseDelayMillis > maxDelayMillis / multiplier) {
            return maxDelayMillis;
        }
        return Math.min(maxDelayMillis, baseDelayMillis * multiplier);
    }

    private long retryDelayWithJitter(int retryAttempt, long retryAfterMillis) {
        long delay = Math.max(
            exponentialDelayMillis(retryDelayMillis, retryMaxDelayMillis, retryAttempt),
            retryAfterMillis
        );
        if (retryJitter <= 0.0 || delay <= 0L) {
            return Math.min(retryMaxDelayMillis, delay);
        }
        double factor = 1.0 + ThreadLocalRandom.current().nextDouble() * retryJitter;
        return Math.min(retryMaxDelayMillis, (long) Math.ceil(delay * factor));
    }

    private static long parseRetryAfterMillis(String header) {
        if (header == null || header.trim().isEmpty()) {
            return 0L;
        }
        try {
            long seconds = Long.parseLong(header.trim());
            return Math.max(0L, Math.min(300_000L, seconds * 1000L));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private void notifyDelivered(List<PlayerLocation> locations) {
        if (locations == null || locations.isEmpty()) {
            return;
        }
        LocationDeliveryListener listener = deliveryListener;
        if (listener != null) {
            listener.onDelivered(Collections.unmodifiableList(new ArrayList<>(locations)));
        }
    }

    private void recordSuccess(int responseCode) {
        sentRequestCount.incrementAndGet();
        consecutiveFailureCount.set(0);
        circuitOpenUntilMs.set(0);
        lastResponseCode = responseCode;
        lastSuccessMs.set(System.currentTimeMillis());
    }

    private void recordFailure(String endpoint, int responseCode, Exception e, boolean transientFailure) {
        long now = System.currentTimeMillis();
        long failures = transientFailure ? consecutiveFailureCount.incrementAndGet() : consecutiveFailureCount.get();

        failedRequestCount.incrementAndGet();
        lastFailureMs.set(now);
        lastResponseCode = responseCode;
        lastFailureMessage = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();

        if (transientFailure && failures >= circuitBreakerFailures) {
            circuitOpenUntilMs.set(now + circuitBreakerOpenMillis);
        }
        if (!logFailures) {
            return;
        }

        long last = lastFailureLogMs.get();
        if (now - last < LOG_THROTTLE_MILLIS && !debug) {
            return;
        }
        if (lastFailureLogMs.compareAndSet(last, now)) {
            plugin.getLogger().warning("Failed to send " + endpoint + ": " + lastFailureMessage);
        }
    }

    private void recordQueueRejected(String endpoint) {
        droppedRequestCount.incrementAndGet();
        long now = System.currentTimeMillis();
        long last = lastQueueFullLogMs.get();
        if (now - last < LOG_THROTTLE_MILLIS && !debug) {
            return;
        }
        if (lastQueueFullLogMs.compareAndSet(last, now)) {
            plugin.getLogger().warning("HTTP queue is full; dropped request for " + endpoint
                + " (max-queued-requests=" + maxQueuedRequests + ")");
        }
    }

    private boolean isCircuitOpen() {
        return System.currentTimeMillis() < circuitOpenUntilMs.get();
    }

    private int getPendingLocationUpdateCount() {
        synchronized (locationLock) {
            return pendingLocationUpdates.size();
        }
    }

    private static void drainResponse(HttpURLConnection connection, int responseCode) {
        InputStream is = null;
        try {
            is = (responseCode >= 200 && responseCode < 400) ? connection.getInputStream() : connection.getErrorStream();
            if (is == null) {
                return;
            }
            byte[] buffer = new byte[256];
            while (is.read(buffer) != -1) {
                // Drain the connection for reuse.
            }
        } catch (IOException ignored) {
            // Response diagnostics are exposed through status code and exception text.
        } finally {
            if (is != null) {
                try {
                    is.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public APIDiagnostics getDiagnostics() {
        return new APIDiagnostics(
            executor.getActiveCount(),
            executor.getQueue().size(),
            executor.getQueue().remainingCapacity(),
            getPendingLocationUpdateCount(),
            sentRequestCount.get(),
            failedRequestCount.get(),
            droppedRequestCount.get(),
            skippedRealtimeFlushCount.get(),
            consecutiveFailureCount.get(),
            circuitOpenUntilMs.get(),
            lastSuccessMs.get(),
            lastFailureMs.get(),
            lastResponseCode,
            lastFailureMessage
        );
    }

    public void shutdownAsync() {
        if (!beginShutdown()) {
            return;
        }
        Thread waiter = new NamedThreadFactory("lilo-shutdown").newThread(() -> awaitTermination(3000L));
        waiter.start();
    }

    public void shutdownGracefully(long timeoutMillis) {
        if (beginShutdown()) {
            awaitTermination(timeoutMillis);
        }
    }

    private boolean beginShutdown() {
        if (!shutdownStarted.compareAndSet(false, true)) {
            return false;
        }
        scheduler.shutdownNow();
        executor.shutdown();
        return true;
    }

    private void awaitTermination(long timeoutMillis) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(0L, timeoutMillis));
        try {
            long remaining = Math.max(0L, deadline - System.nanoTime());
            if (!executor.awaitTermination(remaining, TimeUnit.NANOSECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        } finally {
            scheduler.shutdownNow();
        }
    }

    private static final class LocationPushRequest {
        @SuppressWarnings("unused")
        private final int schemaVersion = SCHEMA_VERSION;
        @SuppressWarnings("unused")
        private final String requestId = UUID.randomUUID().toString();
        @SuppressWarnings("unused")
        private final long sentAt = System.currentTimeMillis();
        @SuppressWarnings("unused")
        private final String secretKey;
        @SuppressWarnings("unused")
        private final String serverName;
        @SuppressWarnings("unused")
        private final List<PlayerLocation> players;

        private LocationPushRequest(String secretKey, String serverName, List<PlayerLocation> players) {
            this.secretKey = secretKey;
            this.serverName = serverName;
            this.players = players;
        }
    }

    private static final class OfflineRequest {
        @SuppressWarnings("unused")
        private final int schemaVersion = SCHEMA_VERSION;
        @SuppressWarnings("unused")
        private final String requestId = UUID.randomUUID().toString();
        @SuppressWarnings("unused")
        private final String secretKey;
        @SuppressWarnings("unused")
        private final String serverName;
        @SuppressWarnings("unused")
        private final String uuid;
        @SuppressWarnings("unused")
        private final String disconnectReason;
        @SuppressWarnings("unused")
        private final long timestamp;
        @SuppressWarnings("unused")
        private final long sequence;

        private OfflineRequest(
            String secretKey,
            String serverName,
            String uuid,
            String disconnectReason,
            long timestamp,
            long sequence
        ) {
            this.secretKey = secretKey;
            this.serverName = serverName;
            this.uuid = uuid;
            this.disconnectReason = disconnectReason;
            this.timestamp = timestamp;
            this.sequence = sequence;
        }
    }

    private static final class HttpStatusException extends IOException {
        private HttpStatusException(int responseCode, long retryAfterMillis) {
            super("HTTP " + responseCode + (retryAfterMillis > 0L ? " (Retry-After " + retryAfterMillis + " ms)" : ""));
        }
    }

    public static final class RequestResult {
        private final boolean success;
        private final boolean skipped;
        private final int responseCode;
        private final String endpoint;
        private final String message;

        private RequestResult(boolean success, boolean skipped, int responseCode, String endpoint, String message) {
            this.success = success;
            this.skipped = skipped;
            this.responseCode = responseCode;
            this.endpoint = endpoint;
            this.message = message;
        }

        private static RequestResult success(String endpoint, int responseCode) {
            return new RequestResult(true, false, responseCode, endpoint, "OK");
        }

        private static RequestResult failure(String endpoint, int responseCode, String message) {
            return new RequestResult(false, false, responseCode, endpoint, message);
        }

        private static RequestResult skipped(String endpoint, String message) {
            return new RequestResult(false, true, -1, endpoint, message);
        }

        private static RequestResult rejected(String endpoint, String message) {
            return new RequestResult(false, false, -1, endpoint, message);
        }

        public boolean isSuccess() {
            return success;
        }

        public boolean isSkipped() {
            return skipped;
        }

        public int getResponseCode() {
            return responseCode;
        }

        public String getEndpoint() {
            return endpoint;
        }

        public String getMessage() {
            return message;
        }
    }

    public static final class APIDiagnostics {
        private final int activeThreads;
        private final int queuedTasks;
        private final int remainingQueueCapacity;
        private final int pendingLocationUpdates;
        private final long sentRequests;
        private final long failedRequests;
        private final long droppedRequests;
        private final long skippedRealtimeFlushes;
        private final long consecutiveFailures;
        private final long circuitOpenUntilMs;
        private final long lastSuccessMs;
        private final long lastFailureMs;
        private final int lastResponseCode;
        private final String lastFailureMessage;

        private APIDiagnostics(
            int activeThreads,
            int queuedTasks,
            int remainingQueueCapacity,
            int pendingLocationUpdates,
            long sentRequests,
            long failedRequests,
            long droppedRequests,
            long skippedRealtimeFlushes,
            long consecutiveFailures,
            long circuitOpenUntilMs,
            long lastSuccessMs,
            long lastFailureMs,
            int lastResponseCode,
            String lastFailureMessage
        ) {
            this.activeThreads = activeThreads;
            this.queuedTasks = queuedTasks;
            this.remainingQueueCapacity = remainingQueueCapacity;
            this.pendingLocationUpdates = pendingLocationUpdates;
            this.sentRequests = sentRequests;
            this.failedRequests = failedRequests;
            this.droppedRequests = droppedRequests;
            this.skippedRealtimeFlushes = skippedRealtimeFlushes;
            this.consecutiveFailures = consecutiveFailures;
            this.circuitOpenUntilMs = circuitOpenUntilMs;
            this.lastSuccessMs = lastSuccessMs;
            this.lastFailureMs = lastFailureMs;
            this.lastResponseCode = lastResponseCode;
            this.lastFailureMessage = lastFailureMessage == null ? "" : lastFailureMessage;
        }

        public int getActiveThreads() { return activeThreads; }
        public int getQueuedTasks() { return queuedTasks; }
        public int getRemainingQueueCapacity() { return remainingQueueCapacity; }
        public int getPendingLocationUpdates() { return pendingLocationUpdates; }
        public long getSentRequests() { return sentRequests; }
        public long getFailedRequests() { return failedRequests; }
        public long getDroppedRequests() { return droppedRequests; }
        public long getSkippedRealtimeFlushes() { return skippedRealtimeFlushes; }
        public long getConsecutiveFailures() { return consecutiveFailures; }
        public boolean isCircuitOpen() { return getCircuitOpenRemainingMillis() > 0L; }
        public long getCircuitOpenRemainingMillis() {
            return Math.max(0L, circuitOpenUntilMs - System.currentTimeMillis());
        }
        public long getLastSuccessMs() { return lastSuccessMs; }
        public long getLastFailureMs() { return lastFailureMs; }
        public int getLastResponseCode() { return lastResponseCode; }
        public String getLastFailureMessage() { return lastFailureMessage; }
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        private final String prefix;
        private final ThreadFactory delegate = Executors.defaultThreadFactory();
        private final AtomicLong idx = new AtomicLong(1);

        private NamedThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable r) {
            Thread t = delegate.newThread(r);
            t.setName(prefix + "-" + idx.getAndIncrement());
            t.setDaemon(true);
            return t;
        }
    }
}
