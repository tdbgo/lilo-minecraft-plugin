package com.playcity.lilo.commands;

import com.playcity.lilo.LILOPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class PositionCommand implements CommandExecutor {

    private final LILOPlugin plugin;

    public PositionCommand(LILOPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(Component.text("This command can only be used by players!", NamedTextColor.RED));
            return true;
        }

        Player player = (Player) sender;
        if (!player.hasPermission("lilo.pos")) {
            sender.sendMessage(plugin.getConfigManager().formatMessage("no-permission"));
            return true;
        }

        double x = player.getLocation().getX();
        double y = player.getLocation().getY();
        double z = player.getLocation().getZ();
        String world = plugin.getConfigManager()
            .resolveWorld(player.getWorld().getKey())
            .getLegacyName();

        player.sendMessage(plugin.getConfigManager().formatPositionMessage(x, y, z, world));
        return true;
    }
}
