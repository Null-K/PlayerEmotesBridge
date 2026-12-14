package com.puddingkc.playeremotesbridge.emote;

import com.puddingkc.playeremotesbridge.config.Settings;
import com.puddingkc.playeremotesbridge.protocol.Protocol;
import com.puddingkc.playeremotesbridge.protocol.Protocol.Denial;
import com.puddingkc.playeremotesbridge.protocol.Protocol.Options;

import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** All connection and playback state belongs to the server thread. */
public final class EmoteService implements PartnerEmotes.Host {
    private record Running(String emote, String animation, Options options, int since, Set<UUID> viewers) {
        byte[] play(UUID id, int tick, long gameTime) {
            return Protocol.remotePlay(id, animation, options, tick - since, gameTime);
        }
    }

    private final EmotePlatform platform;
    private final PartnerEmotes partners = new PartnerEmotes(this);
    // A HELLO may precede the client's minecraft:register, or arrive after it.
    private final Map<UUID, Boolean> pending = new HashMap<>();
    private final Map<UUID, Boolean> ready = new HashMap<>();
    private final Map<UUID, Running> running = new HashMap<>();
    private final Map<UUID, Integer> lastPlay = new HashMap<>();
    private Settings settings;

    public EmoteService(EmotePlatform platform, Settings settings) {
        this.platform = platform;
        this.settings = settings;
    }

    public void receive(UUID id, byte[] payload) throws IOException {
        Protocol.Request message = Protocol.decode(payload);
        if (message == null) return;
        if (!ready.containsKey(id) && !(message instanceof Protocol.Hello)) return;
        switch (message) {
            case Protocol.Hello hello -> {
                pending.put(id, hello.acceptRequests());
                registered(id);
            }
            case Protocol.Stop ignored -> stop(id);
            case Protocol.Play play -> play(id, play.sequence(), play.emote(), play.animation(), play.options(), null);
            case Protocol.Sync sync -> sync(id, sync);
            case Protocol.PartnerStart start -> play(id, start.sequence(), start.emote(), start.spec().intro(),
                    start.options().withoutSound(), start);
            case Protocol.Accept ignored -> {
                if (canPartner(id)) partners.accept(id);
                else send(id, Protocol.status(Protocol.StatusCode.NOT_ALLOWED, ""));
            }
        }
    }

    public void registered(UUID id) {
        if (!pending.containsKey(id) || !platform.listening(id)) return;
        boolean first = ready.put(id, pending.remove(id)) == null;
        sendRules(id);
        if (first) {
            for (UUID other : clients()) {
                if (!id.equals(other)) track(id, other);
            }
        }
    }

    public void reload(Settings settings) {
        this.settings = settings;
        for (UUID id : clients()) {
            Running current = running.get(id);
            if ((partners.busy(id) && !canPartner(id))
                    || (current != null && check(id, current.emote, current.animation) != null)) {
                stop(id);
            }
            sendRules(id);
        }
    }

    private void sendRules(UUID id) {
        send(id, Protocol.rules(settings.cooldownTicks(), canSync(id), canPartner(id)));
    }

    private boolean canSync(UUID id) {
        return settings.enabled() && settings.syncEmotes() && platform.permission(id, "playeremotes.use")
                && platform.permission(id, "playeremotes.sync");
    }

    private boolean canPartner(UUID id) {
        return settings.enabled() && settings.partnerEmotes() && platform.permission(id, "playeremotes.use")
                && platform.permission(id, "playeremotes.partner");
    }

    private Denial check(UUID id, String... resources) {
        if (!settings.enabled()) return Denial.DISABLED;
        if (!platform.permission(id, "playeremotes.use") || pose(id) == null) return Denial.NOT_ALLOWED;
        boolean restricted = platform.permission(id, "playeremotes.restricted");
        for (String resource : resources) {
            if (!settings.allows(resource, restricted)) return Denial.NOT_ALLOWED;
        }
        return null;
    }

    private void play(UUID id, int sequence, String emote, String animation, Options options, Protocol.PartnerStart partner) {
        Denial reason;
        if (partner == null) reason = check(id, emote, animation);
        else if (!canPartner(id)) reason = Denial.NOT_ALLOWED;
        else reason = check(id, emote, animation, partner.spec().action(), partner.spec().partnerAction());

        if (!authorize(id, sequence, reason)) return;
        start(id, emote, animation, options, tick());
        if (partner != null) partners.start(id, partner);
    }

    private void sync(UUID id, Protocol.Sync request) {
        UUID target = request.target();
        Running other = running.get(target);
        Denial reason;
        if (!canSync(id)) reason = Denial.NOT_ALLOWED;
        else if (other == null || target.equals(id) || partners.busy(target) || !visible(id, target))
            reason = Denial.SYNC_FAILED;
        else reason = check(id, other.emote, other.animation);

        if (authorize(id, request.sequence(), reason)) {
            if (other != null) {
                start(id, other.emote, other.animation, other.options.withoutSound(), other.since);
            }
        }
    }

    private boolean authorize(UUID id, int sequence, Denial reason) {
        Integer previous = lastPlay.get(id);
        // The client enforces the full cooldown. Allow the same two ticks of jitter as the mod.
        if (reason == null && previous != null) {
            int elapsed = tick() - previous;
            if (elapsed >= 0 && elapsed < settings.cooldownTicks() - 2) reason = Denial.COOLDOWN;
        }
        if (reason == null) return true;
        send(id, Protocol.denied(sequence, reason));
        stop(id);
        return false;
    }

    private void start(UUID id, String emote, String animation, Options options, int since) {
        partners.leave(id);
        Running now = new Running(emote, animation, options, since, new HashSet<>());
        running.put(id, now);
        lastPlay.put(id, tick());
        byte[] data = now.play(id, tick(), gameTime());
        for (UUID viewer : clients()) {
            if (visible(viewer, id)) {
                send(viewer, data);
                now.viewers.add(viewer);
            }
        }
    }

    public boolean active(UUID id) {
        return running.containsKey(id) || partners.busy(id);
    }

    public void track(UUID viewer, UUID target) {
        if (!ready.containsKey(viewer) || !active(target) || !visible(viewer, target)) return;
        if (partners.replay(viewer, target)) return;
        Running current = running.get(target);
        if (current != null && current.viewers.add(viewer)) send(viewer, current.play(target, tick(), gameTime()));
    }

    public void untrack(UUID viewer, UUID target) {
        partners.untrack(viewer, target);
        Running current = running.get(target);
        if (current != null && current.viewers.remove(viewer)) send(viewer, Protocol.remoteStop(target, gameTime()));
    }

    public void stop(UUID id) {
        partners.leave(id);
        stopIntro(id);
    }

    public void disconnect(UUID id) {
        pending.remove(id);
        if (ready.remove(id) == null) return;
        partners.disconnect(id);
        stopIntro(id);
        lastPlay.remove(id);
        for (Running other : running.values()) other.viewers.remove(id);
    }

    public void update() {
        partners.tick();
    }

    @Override public int tick() { return platform.tick(); }
    @Override public long gameTime() { return platform.gameTime(); }
    @Override public int requestSeconds() { return settings.partnerRequestSeconds(); }
    @Override public Collection<UUID> clients() { return Collections.unmodifiableSet(ready.keySet()); }
    @Override public PlayerPose pose(UUID id) { return platform.pose(id); }
    @Override public boolean visible(UUID viewer, UUID subject) { return platform.visible(viewer, subject); }
    @Override public boolean accepts(UUID id) { return Boolean.TRUE.equals(ready.get(id)) && canPartner(id); }
    @Override public boolean allowed(UUID id, String emote, String action) {
        return canPartner(id) && check(id, emote, action) == null;
    }

    @Override
    public void send(UUID to, byte[] data) {
        if (ready.containsKey(to)) platform.send(to, data);
    }

    @Override
    public void stopIntro(UUID id) {
        Running previous = running.remove(id);
        if (previous == null) return;
        byte[] packet = Protocol.remoteStop(id, gameTime());
        previous.viewers.forEach(viewer -> send(viewer, packet));
    }

    @Override
    public void paired(UUID a, UUID b) {
        for (UUID id : new UUID[]{a, b}) {
            stopIntro(id);
            lastPlay.put(id, tick());
        }
    }
}
