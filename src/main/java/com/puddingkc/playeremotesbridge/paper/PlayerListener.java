package com.puddingkc.playeremotesbridge.paper;

import com.puddingkc.playeremotesbridge.emote.EmoteService;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

public record PlayerListener(Plugin plugin, EmoteService emotes) implements Listener {

    @EventHandler
    public void onRegister(PlayerRegisterChannelEvent event) {
        if (PaperPlatform.OUTGOING.equals(event.getChannel())) emotes.registered(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onUnregister(PlayerUnregisterChannelEvent event) {
        if (PaperPlatform.OUTGOING.equals(event.getChannel())) emotes.disconnect(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrack(PlayerTrackEntityEvent event) {
        if (!(event.getEntity() instanceof Player target) || !emotes.active(target.getUniqueId())) return;
        UUID viewer = event.getPlayer().getUniqueId();
        UUID actor = target.getUniqueId();
        // Paper fires this event before the entity has been added to the tracking set.
        plugin.getServer().getScheduler().runTask(plugin, () -> emotes.track(viewer, actor));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUntrack(PlayerUntrackEntityEvent event) {
        if (event.getEntity() instanceof Player target) {
            emotes.untrack(event.getPlayer().getUniqueId(), target.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        emotes.disconnect(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        emotes.stop(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        emotes.stop(event.getPlayer().getUniqueId());
    }
}
