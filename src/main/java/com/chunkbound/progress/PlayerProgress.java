package com.chunkbound.progress;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PlayerProgress {
    private final UUID playerId;
    private final Map<String, Integer> questProgressSnapshots = new HashMap<>();

    public PlayerProgress(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID playerId() {
        return playerId;
    }

    public void remember(String questId, int value) {
        questProgressSnapshots.put(questId, value);
    }

    public int remembered(String questId) {
        return questProgressSnapshots.getOrDefault(questId, 0);
    }
}
