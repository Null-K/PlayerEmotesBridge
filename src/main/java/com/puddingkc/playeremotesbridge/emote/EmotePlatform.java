package com.puddingkc.playeremotesbridge.emote;

import java.util.UUID;

public interface EmotePlatform {
    int tick();
    long gameTime();
    boolean listening(UUID id);
    boolean permission(UUID id, String node);
    boolean visible(UUID viewer, UUID subject);
    PlayerPose pose(UUID id);
    void send(UUID viewer, byte[] data);
}
