package com.puddingkc.playeremotesbridge.paper;

import com.puddingkc.playeremotesbridge.emote.EmotePlatform;
import com.puddingkc.playeremotesbridge.emote.EmoteService;
import com.puddingkc.playeremotesbridge.emote.PlayerPose;
import com.puddingkc.playeremotesbridge.protocol.Protocol;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.Messenger;

import java.io.IOException;
import java.util.UUID;

public final class PaperPlatform implements EmotePlatform {
    private static final String INCOMING = "playeremotes:c2s";
    static final String OUTGOING = "playeremotes:s2c";

    private final Plugin plugin;
    private final Server server;

    public PaperPlatform(Plugin plugin) {
        this.plugin = plugin;
        this.server = plugin.getServer();
    }

    public void registerChannels(EmoteService emotes) {
        Messenger messenger = server.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, OUTGOING);
        messenger.registerIncomingPluginChannel(plugin, INCOMING, (channel, sender, bytes) -> {
            try {
                emotes.receive(sender.getUniqueId(), bytes);
            } catch (IOException malformed) {
                plugin.getLogger().fine(() -> "Invalid payload from " + sender.getName() + ": " + malformed.getMessage());
            }
        });
        plugin.getLogger().info("Listening for PlayerEmotes protocol " + Protocol.VERSION + " on " + INCOMING);
    }

    @Override public int tick() { return server.getCurrentTick(); }
    @Override public long gameTime() { return server.getWorlds().getFirst().getGameTime(); }

    @Override
    public boolean listening(UUID id) {
        Player player = server.getPlayer(id);
        return player != null && player.getListeningPluginChannels().contains(OUTGOING);
    }

    @Override
    public boolean permission(UUID id, String node) {
        Player player = server.getPlayer(id);
        return player != null && player.hasPermission(node);
    }

    @Override
    public boolean visible(UUID viewer, UUID subject) {
        if (viewer.equals(subject)) return true;
        Player observer = server.getPlayer(viewer);
        Player actor = server.getPlayer(subject);
        return observer != null && actor != null && actor.getWorld() == observer.getWorld()
                && observer.canSee(actor) && actor.isTrackedBy(observer);
    }

    @Override
    public PlayerPose pose(UUID id) {
        Player player = server.getPlayer(id);
        if (player == null || player.isDead()) return null;
        Location location = player.getLocation();
        return new PlayerPose(player.getName(), player.getWorld().getUID(), location.getX(), location.getY(),
                location.getZ(), location.getYaw(), player.getGameMode() == GameMode.SPECTATOR);
    }

    @Override
    public void send(UUID viewer, byte[] data) {
        Player player = server.getPlayer(viewer);
        if (player != null) player.sendPluginMessage(plugin, OUTGOING, data);
    }
}
