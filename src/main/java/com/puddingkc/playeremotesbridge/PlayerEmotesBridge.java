package com.puddingkc.playeremotesbridge;

import com.puddingkc.playeremotesbridge.command.BridgeCommand;
import com.puddingkc.playeremotesbridge.config.SettingsLoader;
import com.puddingkc.playeremotesbridge.emote.EmoteService;
import com.puddingkc.playeremotesbridge.paper.PaperPlatform;
import com.puddingkc.playeremotesbridge.paper.PlayerListener;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

public final class PlayerEmotesBridge extends JavaPlugin {
    @Override
    public void onEnable() {
        saveDefaultConfig();
        PaperPlatform platform = new PaperPlatform(this);
        EmoteService emotes = new EmoteService(platform, SettingsLoader.read(getConfig()));

        platform.registerChannels(emotes);
        getServer().getPluginManager().registerEvents(new PlayerListener(this, emotes), this);
        getServer().getScheduler().runTaskTimer(this, emotes::update, 1, 1);

        PluginCommand command = Objects.requireNonNull(getCommand("playeremotesbridge"));
        BridgeCommand handler = new BridgeCommand(this, emotes);
        command.setExecutor(handler);
        command.setTabCompleter(handler);
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
    }
}
