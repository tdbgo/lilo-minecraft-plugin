package com.playcity.lilo.commands;

import com.playcity.lilo.LILOPlugin;
import com.playcity.lilo.api.APIClient.APIDiagnostics;
import com.playcity.lilo.api.APIClient.RequestResult;
import com.playcity.lilo.world.WorldIdentityPolicy;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class LILOCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUB_COMMANDS = Collections.unmodifiableList(
        Arrays.asList("reload", "status", "pause", "resume", "test")
    );

    private final LILOPlugin plugin;

    public LILOCommand(LILOPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("lilo.admin")) {
            sender.sendMessage(plugin.getConfigManager().formatMessage("no-permission"));
            return true;
        }

        if (args.length == 0) {
            showHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload":
                handleReload(sender);
                break;
            case "status":
                handleStatus(sender);
                break;
            case "pause":
                handlePause(sender);
                break;
            case "resume":
                handleResume(sender);
                break;
            case "test":
                handleTest(sender);
                break;
            default:
                showHelp(sender);
                break;
        }

        return true;
    }

    private void handleReload(CommandSender sender) {
        try {
            plugin.reloadPlugin();
            sender.sendMessage(plugin.getConfigManager().formatMessage("reload-success"));
        } catch (Exception e) {
            sender.sendMessage(plugin.getConfigManager().formatMessage("reload-error", "error", e.getMessage()));
        }
    }

    private void handleStatus(CommandSender sender) {
        if (plugin.isTrackingActive()) {
            sender.sendMessage(plugin.getConfigManager().formatMessage("status-enabled"));
            sender.sendMessage(plugin.getConfigManager().formatMessage("status-players",
                "count", plugin.getTrackedPlayerCount()));
        } else {
            sender.sendMessage(plugin.getConfigManager().formatMessage("status-disabled"));
        }

        sender.sendMessage(statusLine("bStats: ", plugin.getMetricsStatus(), NamedTextColor.AQUA));
        sender.sendMessage(statusLine("API URL: ", plugin.getConfigManager().getApiUrl(), NamedTextColor.AQUA));
        sender.sendMessage(statusLine("Server Name: ", plugin.getConfigManager().getServerName(), NamedTextColor.AQUA));
        sender.sendMessage(statusLine(
            "Update Interval: ",
            plugin.getConfigManager().getUpdateIntervalTicks() + " ticks",
            NamedTextColor.AQUA
        ));
        sender.sendMessage(statusLine(
            "Configuration: ",
            plugin.getConfigManager().isOperationallyValid() ? "valid" : "invalid",
            plugin.getConfigManager().isOperationallyValid() ? NamedTextColor.GREEN : NamedTextColor.RED
        ));
        if (!plugin.getConfigManager().isOperationallyValid()) {
            for (String error : plugin.getConfigManager().getValidationErrors()) {
                sender.sendMessage(Component.text("- " + error, NamedTextColor.RED));
            }
        }

        if (plugin.getLocationTracker() != null) {
            sender.sendMessage(Component.text("Eligible Players: ", NamedTextColor.GRAY)
                .append(Component.text(plugin.getTrackedPlayerCount(), NamedTextColor.AQUA))
                .append(Component.text(" / Active Tracked: ", NamedTextColor.GRAY))
                .append(Component.text(plugin.getLocationTracker().getActiveTrackedPlayerCount(), NamedTextColor.AQUA)));
        }

        WorldIdentityPolicy worldPolicy = plugin.getConfigManager().getWorldIdentityPolicy();
        String selectorStatus = worldPolicy.isAllWorlds()
            ? "all worlds"
            : worldPolicy.getCanonicalSelectorCount() + " canonical / "
                + worldPolicy.getLegacySelectorCount() + " legacy selectors";
        sender.sendMessage(Component.text("World IDs: ", NamedTextColor.GRAY)
            .append(Component.text(selectorStatus, NamedTextColor.AQUA))
            .append(Component.text(" / aliases: ", NamedTextColor.GRAY))
            .append(Component.text(worldPolicy.getConfiguredAliasCount(), NamedTextColor.AQUA))
            .append(Component.text(" / worldKey payload: ", NamedTextColor.GRAY))
            .append(Component.text(
                plugin.getConfigManager().shouldIncludeWorldKey() ? "enabled" : "disabled",
                plugin.getConfigManager().shouldIncludeWorldKey() ? NamedTextColor.GREEN : NamedTextColor.YELLOW
            )));

        if (plugin.getAPIClient() != null) {
            APIDiagnostics diagnostics = plugin.getAPIClient().getDiagnostics();
            sender.sendMessage(Component.text("HTTP Queue: ", NamedTextColor.GRAY)
                .append(Component.text(diagnostics.getQueuedTasks() + " queued", NamedTextColor.AQUA))
                .append(Component.text(", ", NamedTextColor.GRAY))
                .append(Component.text(diagnostics.getActiveThreads() + " active", NamedTextColor.AQUA))
                .append(Component.text(", ", NamedTextColor.GRAY))
                .append(Component.text(diagnostics.getRemainingQueueCapacity() + " free", NamedTextColor.AQUA)));
            sender.sendMessage(statusLine(
                "Pending Locations: ",
                diagnostics.getPendingLocationUpdates(),
                NamedTextColor.AQUA
            ));
            sender.sendMessage(Component.text("HTTP Stats: ", NamedTextColor.GRAY)
                .append(Component.text(diagnostics.getSentRequests() + " sent", NamedTextColor.GREEN))
                .append(Component.text(" / ", NamedTextColor.GRAY))
                .append(Component.text(diagnostics.getFailedRequests() + " failed", NamedTextColor.RED))
                .append(Component.text(" / ", NamedTextColor.GRAY))
                .append(Component.text(diagnostics.getDroppedRequests() + " dropped", NamedTextColor.YELLOW))
                .append(Component.text(" / ", NamedTextColor.GRAY))
                .append(Component.text(
                    diagnostics.getSkippedRealtimeFlushes() + " realtime skipped",
                    NamedTextColor.GOLD
                )));
            sender.sendMessage(Component.text("Circuit Breaker: ", NamedTextColor.GRAY)
                .append(formatCircuitStatus(diagnostics)));
            sender.sendMessage(Component.text("Last Success: ", NamedTextColor.GRAY)
                .append(Component.text(formatAge(diagnostics.getLastSuccessMs()), NamedTextColor.AQUA))
                .append(Component.text(" / Last Failure: ", NamedTextColor.GRAY))
                .append(Component.text(formatAge(diagnostics.getLastFailureMs()), NamedTextColor.AQUA)));
            if (diagnostics.getLastResponseCode() >= 0 || !diagnostics.getLastFailureMessage().isEmpty()) {
                sender.sendMessage(Component.text("Last Response: ", NamedTextColor.GRAY)
                    .append(Component.text(diagnostics.getLastResponseCode(), NamedTextColor.AQUA))
                    .append(Component.text(" / Last Error: ", NamedTextColor.GRAY))
                    .append(Component.text(emptyToDash(diagnostics.getLastFailureMessage()), NamedTextColor.RED)));
            }
        }
    }

    private void handlePause(CommandSender sender) {
        plugin.pauseTracking();
        sender.sendMessage(plugin.getConfigManager().formatMessage("pause-success"));
    }

    private void handleResume(CommandSender sender) {
        if (plugin.resumeTracking()) {
            sender.sendMessage(plugin.getConfigManager().formatMessage("resume-success"));
        } else {
            sender.sendMessage(plugin.getConfigManager().formatMessage("resume-error"));
        }
    }

    private void handleTest(CommandSender sender) {
        if (plugin.getAPIClient() == null) {
            sender.sendMessage(Component.text(
                "LILO API test unavailable: configuration is invalid",
                NamedTextColor.RED
            ));
            return;
        }
        sender.sendMessage(Component.text("Testing LILO API connection...", NamedTextColor.GRAY));
        plugin.getAPIClient().testConnection().whenComplete((result, throwable) ->
            {
                if (plugin.isEnabled()) {
                    plugin.getServer().getScheduler().runTask(plugin, () -> sendTestResult(sender, result, throwable));
                }
            }
        );
    }

    private void showHelp(CommandSender sender) {
        sender.sendMessage(Component.text("=== LILO Plugin Commands ===", NamedTextColor.AQUA));
        sender.sendMessage(helpLine("/lilo reload", "Reload configuration"));
        sender.sendMessage(helpLine("/lilo status", "Show tracking status"));
        sender.sendMessage(helpLine("/lilo pause", "Pause location tracking"));
        sender.sendMessage(helpLine("/lilo resume", "Resume location tracking"));
        sender.sendMessage(helpLine("/lilo test", "Test API connection"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("lilo.admin")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return SUB_COMMANDS.stream()
                .filter(s -> s.startsWith(prefix))
                .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    private void sendTestResult(CommandSender sender, RequestResult result, Throwable throwable) {
        if (throwable != null) {
            sender.sendMessage(Component.text("LILO API test failed: " + throwable.getMessage(), NamedTextColor.RED));
            return;
        }
        if (result == null) {
            sender.sendMessage(Component.text("LILO API test failed: no result returned", NamedTextColor.RED));
            return;
        }
        if (result.isSuccess()) {
            sender.sendMessage(Component.text(
                "LILO API test succeeded (" + result.getResponseCode() + ")",
                NamedTextColor.GREEN
            ));
            return;
        }
        if (result.isSkipped()) {
            sender.sendMessage(Component.text("LILO API test skipped: " + result.getMessage(), NamedTextColor.YELLOW));
            return;
        }

        String status = result.getResponseCode() >= 0 ? "HTTP " + result.getResponseCode() : "no response";
        sender.sendMessage(Component.text(
            "LILO API test failed (" + status + "): " + result.getMessage(),
            NamedTextColor.RED
        ));
    }

    private static Component formatCircuitStatus(APIDiagnostics diagnostics) {
        if (diagnostics.isCircuitOpen()) {
            return Component.text("OPEN ", NamedTextColor.RED)
                .append(Component.text(
                    "(" + diagnostics.getCircuitOpenRemainingMillis() + " ms remaining, "
                        + diagnostics.getConsecutiveFailures() + " consecutive failures)",
                    NamedTextColor.GRAY
                ));
        }
        return Component.text("closed ", NamedTextColor.GREEN)
            .append(Component.text(
                "(" + diagnostics.getConsecutiveFailures() + " consecutive failures)",
                NamedTextColor.GRAY
            ));
    }

    private static Component statusLine(String label, Object value, NamedTextColor valueColor) {
        return Component.text(label, NamedTextColor.GRAY)
            .append(Component.text(String.valueOf(value), valueColor));
    }

    private static Component helpLine(String command, String description) {
        return Component.text(command + " ", NamedTextColor.GRAY)
            .append(Component.text("- " + description, NamedTextColor.WHITE));
    }

    private static String formatAge(long epochMs) {
        if (epochMs <= 0L) {
            return "never";
        }
        long ageMs = Math.max(0L, System.currentTimeMillis() - epochMs);
        if (ageMs < 1000L) {
            return "now";
        }
        long seconds = ageMs / 1000L;
        if (seconds < 60L) {
            return seconds + "s ago";
        }
        long minutes = seconds / 60L;
        if (minutes < 60L) {
            return minutes + "m ago";
        }
        long hours = minutes / 60L;
        return hours + "h ago";
    }

    private static String emptyToDash(String value) {
        return value == null || value.isEmpty() ? "-" : value;
    }
}
