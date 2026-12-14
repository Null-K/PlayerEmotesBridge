package com.puddingkc.playeremotesbridge.emote;

import java.util.UUID;

public record PlayerPose(String name, UUID world, double x, double y, double z, float yaw, boolean spectator) {
    double distanceSquared(PlayerPose other) {
        double dx = x - other.x, dy = y - other.y, dz = z - other.z;
        return dx * dx + dy * dy + dz * dz;
    }

    boolean moved(PlayerPose now) {
        return now == null || !world.equals(now.world) || distanceSquared(now) > 0.35 * 0.35;
    }

    boolean facing(PlayerPose other) {
        if (other == null || spectator || other.spectator || !world.equals(other.world)
                || Math.abs(y - other.y) > 0.6) return false;
        double dx = other.x - x, dz = other.z - z;
        double distance = Math.hypot(dx, dz);
        if (distance < 0.001) return true;
        return distance <= 2 && forward(dx, dz) >= distance * 0.5
                && other.forward(-dx, -dz) >= distance * 0.5;
    }

    // Minecraft yaw zero points south (+Z). A 60-degree cone has cosine 0.5.
    private double forward(double dx, double dz) {
        double angle = Math.toRadians(yaw);
        return dz * Math.cos(angle) - dx * Math.sin(angle);
    }
}
