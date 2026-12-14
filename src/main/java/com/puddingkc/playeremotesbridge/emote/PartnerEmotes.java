package com.puddingkc.playeremotesbridge.emote;

import com.puddingkc.playeremotesbridge.protocol.Protocol;
import com.puddingkc.playeremotesbridge.protocol.Protocol.PartnerStart;
import com.puddingkc.playeremotesbridge.protocol.Protocol.StatusCode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Main-thread state for partner invitations and simultaneous playback. */
final class PartnerEmotes {
    interface Host {
        Collection<UUID> clients();
        PlayerPose pose(UUID id);
        boolean accepts(UUID id);
        boolean visible(UUID viewer, UUID subject);
        boolean allowed(UUID id, String emote, String action);
        int requestSeconds();
        int tick();
        long gameTime();
        void send(UUID to, byte[] data);
        void stopIntro(UUID id);
        void paired(UUID a, UUID b);
    }

    private record Invitation(UUID to, String name, int sent, int expires) {}
    private record Intro(UUID starter, PlayerPose origin, PartnerStart request, Invitation invitation) {
        Intro open() { return new Intro(starter, origin, request, null); }
    }

    private record Pair(int id, UUID a, UUID b, PlayerPose first, PlayerPose second, PartnerStart request,
                        int since, Set<UUID> viewers) {
        byte[] play(int tick, long gameTime) {
            float yaw = (float) Math.toDegrees(Math.atan2(first.x() - second.x(), second.z() - first.z()));
            return Protocol.partnerPlay(id, a, b, first.x(), first.y(), first.z(), yaw, request.spec().distance(),
                    request.spec().action(), request.spec().partnerAction(), request.options(), tick - since, gameTime);
        }
    }

    private final Host host;
    private final Map<UUID, Intro> intros = new HashMap<>();
    private final Map<UUID, Invitation> recent = new HashMap<>();
    private final Map<UUID, Pair> pairs = new HashMap<>();
    private int nextId = 1;

    PartnerEmotes(Host host) {
        this.host = host;
    }

    boolean busy(UUID id) {
        return intros.containsKey(id) || pairs.containsKey(id);
    }

    // The host has already authorized and broadcast the ordinary intro animation.
    void start(UUID id, PartnerStart request) {
        PlayerPose from = host.pose(id);
        if (from == null) {
            host.stopIntro(id);
            return;
        }
        UUID target = null;
        double best = Double.POSITIVE_INFINITY;
        for (UUID candidate : host.clients()) {
            if (id.equals(candidate) || busy(candidate) || !host.accepts(candidate)) continue;
            PlayerPose to = host.pose(candidate);
            if (!from.facing(to) || !mutuallyVisible(id, candidate)) continue;
            double distance = from.distanceSquared(to);
            if (distance < best) {
                target = candidate;
                best = distance;
            }
        }

        Invitation invitation = null;
        if (target == null) {
            status(id, StatusCode.WAITING_OPEN, "");
        } else {
            int now = host.tick(), seconds = host.requestSeconds();
            invitation = new Invitation(target, host.pose(target).name(), now, now + seconds * 20);
            Invitation last = recent.get(id);
            if (last == null || !target.equals(last.to) || now - last.sent >= 100) {
                recent.put(id, invitation);
                host.send(target, Protocol.request(id, from.name(), request.emote(), request.name(), seconds));
            }
            status(id, StatusCode.REQUEST_SENT, invitation.name);
        }
        intros.put(id, new Intro(id, from, request, invitation));
    }

    private boolean mutuallyVisible(UUID a, UUID b) {
        return host.visible(a, b) && host.visible(b, a);
    }

    void accept(UUID id) {
        PlayerPose player = host.pose(id);
        if (player == null) return;
        Intro selected = null;
        String tooFar = null;
        double best = Double.POSITIVE_INFINITY;
        for (Intro intro : intros.values()) {
            boolean direct = intro.invitation != null;
            if (id.equals(intro.starter) || (direct && !id.equals(intro.invitation.to))) continue;
            PlayerPose other = host.pose(intro.starter);
            if (intro.origin.moved(other)) continue;
            if (!player.facing(other) || !mutuallyVisible(id, intro.starter)) {
                if (direct) tooFar = other.name();
                continue;
            }
            double distance = player.distanceSquared(other) - (direct ? 0.01 : 0);
            if (distance < best) {
                selected = intro;
                best = distance;
            }
        }

        if (selected == null) {
            if (tooFar != null) status(id, StatusCode.GET_CLOSER, tooFar);
            else status(id, StatusCode.NO_PARTNER, "");
            return;
        }
        PartnerStart request = selected.request;
        UUID starter = selected.starter;
        if (!host.allowed(id, request.emote(), request.spec().partnerAction())
                || !host.allowed(starter, request.emote(), request.spec().action())
                || !host.allowed(starter, request.emote(), request.spec().partnerAction())) {
            status(id, StatusCode.NOT_ALLOWED, "");
            return;
        }

        intros.remove(starter);
        leave(id);
        Pair pair = new Pair(nextId++, starter, id, host.pose(starter), player, request, host.tick(), new HashSet<>());
        pairs.put(id, pair);
        pairs.put(starter, pair);
        host.paired(starter, id);
        byte[] message = pair.play(host.tick(), host.gameTime());
        for (UUID viewer : host.clients()) {
            if (canWatch(viewer, pair)) {
                host.send(viewer, message);
                pair.viewers.add(viewer);
            }
        }
    }

    // A single payload contains both UUIDs and the shared position.
    private boolean canWatch(UUID viewer, Pair pair) {
        return host.visible(viewer, pair.a) && host.visible(viewer, pair.b);
    }

    boolean replay(UUID viewer, UUID target) {
        Pair pair = pairs.get(target);
        if (pair == null || !canWatch(viewer, pair)) return false;
        if (pair.viewers.add(viewer)) host.send(viewer, pair.play(host.tick(), host.gameTime()));
        return true;
    }

    void untrack(UUID viewer, UUID target) {
        Pair pair = pairs.get(target);
        if (pair == null || viewer.equals(target)) return;
        if (viewer.equals(pair.a) || viewer.equals(pair.b)) {
            leave(target);
        } else if (pair.viewers.remove(viewer)) {
            host.send(viewer, Protocol.partnerEnd(pair.id, pair.a, pair.b, host.gameTime()));
        }
    }

    void leave(UUID id) {
        Intro intro = intros.remove(id);
        if (intro != null && intro.invitation != null) {
            host.send(intro.invitation.to, Protocol.requestCancel(id));
        }
        Pair pair = pairs.get(id);
        if (pair != null) {
            pairs.remove(pair.a);
            pairs.remove(pair.b);
            byte[] end = Protocol.partnerEnd(pair.id, pair.a, pair.b, host.gameTime());
            pair.viewers.forEach(viewer -> host.send(viewer, end));
        }
    }

    void disconnect(UUID id) {
        leave(id);
        recent.remove(id);
        for (Pair pair : pairs.values()) pair.viewers.remove(id);
        intros.replaceAll((starter, intro) -> {
            if (intro.invitation == null || !id.equals(intro.invitation.to)) return intro;
            status(starter, StatusCode.PARTNER_LEFT, intro.invitation.name);
            return intro.open();
        });
    }

    void tick() {
        if (intros.isEmpty() && pairs.isEmpty()) return;
        int now = host.tick();
        var cancelled = new ArrayList<UUID>();
        intros.replaceAll((starter, intro) -> {
            if (intro.origin.moved(host.pose(starter))) {
                cancelled.add(starter);
            } else if (intro.invitation != null && now - intro.invitation.expires >= 0) {
                host.send(intro.invitation.to, Protocol.requestCancel(starter));
                status(starter, StatusCode.REQUEST_EXPIRED, intro.invitation.name);
                return intro.open();
            }
            return intro;
        });
        pairs.forEach((id, pair) -> {
            if (id.equals(pair.a) && (pair.first.moved(host.pose(id)) || pair.second.moved(host.pose(pair.b)))) {
                cancelled.add(id);
            }
        });
        for (UUID id : cancelled) {
            boolean intro = intros.containsKey(id);
            leave(id);
            if (intro) host.stopIntro(id);
        }
    }

    private void status(UUID id, StatusCode code, String name) {
        host.send(id, Protocol.status(code, name));
    }
}
