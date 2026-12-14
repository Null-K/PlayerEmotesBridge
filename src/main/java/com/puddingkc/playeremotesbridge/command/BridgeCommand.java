package com.puddingkc.playeremotesbridge.command;

import com.puddingkc.playeremotesbridge.config.SettingsLoader;
import com.puddingkc.playeremotesbridge.emote.EmoteService;
import com.puddingkc.playeremotesbridge.protocol.Protocol;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.stream.Stream;

public record BridgeCommand(JavaPlugin plugin, EmoteService emotes) implements TabExecutor {

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            emotes.reload(SettingsLoader.read(plugin.getConfig()));
            sender.sendMessage("Reloaded the PlayerEmotesBridge configuration and sent updated rules to connected clients.");
            return true;
        }
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("status"))) {
            long active = emotes.clients().stream().filter(emotes::active).count();
            sender.sendMessage("PlayerEmotes protocol " + Protocol.VERSION + " | Connected clients: " + emotes.clients().size()
                    + " | Players emoting: " + active);
            return true;
        }
        return false;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        if (args.length != 1) return List.of();
        return Stream.of("status", "reload")
                .filter(arg -> arg.regionMatches(true, 0, args[0], 0, args[0].length())).toList();
    }
}
