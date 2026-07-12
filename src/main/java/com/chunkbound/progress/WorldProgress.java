package com.chunkbound.progress;

import java.util.HashMap;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class WorldProgress {
    public int currentQuestIndex;
    public int unlockedChunks;
    public int pendingChunks;
    public int currentQuestProgress;
    public double centerX;
    public double centerZ;
    public int centerChunkX;
    public int centerChunkZ;
    public int minChunkX;
    public int maxChunkX;
    public int minChunkZ;
    public int maxChunkZ;
    public boolean initialized;
    public boolean chunkBoundsInitialized;
    public boolean welcomeShown;
    public boolean advancementBaselineInitialized;
    public boolean questlineRewardClaimed;
    public boolean challengeCompleted;
    public long dailyDay = -1L;
    public Map<String, Integer> questProgress = new HashMap<>();
    public Map<String, Integer> dailyQuestProgress = new HashMap<>();
    public Set<String> completedQuests = new HashSet<>();
    public Set<String> completedDailyQuests = new HashSet<>();
    public Set<String> rewardedAdvancements = new HashSet<>();
    public Set<String> openChunks = new HashSet<>();
    public Set<String> hiddenChunks = new HashSet<>();
    public List<String> dailyQuestIds = new ArrayList<>();

    public void reset(int startingRadiusChunks, double centerX, double centerZ) {
        int centerChunkX = (int) Math.floor(centerX / 16.0D);
        int centerChunkZ = (int) Math.floor(centerZ / 16.0D);
        this.currentQuestIndex = 0;
        this.unlockedChunks = squareChunkCount(startingRadiusChunks);
        this.pendingChunks = 0;
        this.currentQuestProgress = 0;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.centerChunkX = centerChunkX;
        this.centerChunkZ = centerChunkZ;
        this.minChunkX = centerChunkX - Math.max(0, startingRadiusChunks);
        this.maxChunkX = centerChunkX + Math.max(0, startingRadiusChunks);
        this.minChunkZ = centerChunkZ - Math.max(0, startingRadiusChunks);
        this.maxChunkZ = centerChunkZ + Math.max(0, startingRadiusChunks);
        this.openChunks = new HashSet<>();
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                this.openChunks.add(chunkKey(chunkX, chunkZ));
            }
        }
        this.initialized = true;
        this.chunkBoundsInitialized = true;
        this.welcomeShown = false;
        this.advancementBaselineInitialized = false;
        this.questlineRewardClaimed = false;
        this.challengeCompleted = false;
        this.dailyDay = -1L;
        this.questProgress = new HashMap<>();
        this.dailyQuestProgress = new HashMap<>();
        this.completedQuests = new HashSet<>();
        this.completedDailyQuests = new HashSet<>();
        this.rewardedAdvancements = new HashSet<>();
        this.hiddenChunks = new HashSet<>();
        this.dailyQuestIds = new ArrayList<>();
        this.unlockedChunks = openChunkCount();
    }

    public void normalize() {
        if (questProgress == null) {
            questProgress = new HashMap<>();
        }
        if (dailyQuestProgress == null) {
            dailyQuestProgress = new HashMap<>();
        }
        if (completedQuests == null) {
            completedQuests = new HashSet<>();
        }
        if (completedDailyQuests == null) {
            completedDailyQuests = new HashSet<>();
        }
        if (rewardedAdvancements == null) {
            rewardedAdvancements = new HashSet<>();
        }
        if (openChunks == null) {
            openChunks = new HashSet<>();
        }
        if (hiddenChunks == null) {
            hiddenChunks = new HashSet<>();
        }
        if (dailyQuestIds == null) {
            dailyQuestIds = new ArrayList<>();
        }
        if (!openChunks.isEmpty()) {
            updateBoundsFromOpenChunks();
        }
        pendingChunks = Math.max(0, pendingChunks);
    }

    public void initializeChunkBoundsFromCenter() {
        if (chunkBoundsInitialized) {
            return;
        }

        centerChunkX = (int) Math.floor(centerX / 16.0D);
        centerChunkZ = (int) Math.floor(centerZ / 16.0D);
        int legacyRadius = Math.max(0, unlockedChunks);
        minChunkX = centerChunkX - legacyRadius;
        maxChunkX = centerChunkX + legacyRadius;
        minChunkZ = centerChunkZ - legacyRadius;
        maxChunkZ = centerChunkZ + legacyRadius;
        if (openChunks.isEmpty()) {
            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                    openChunks.add(chunkKey(chunkX, chunkZ));
                }
            }
        }
        chunkBoundsInitialized = true;
        updateBoundsFromOpenChunks();
    }

    public int openChunkCount() {
        return openChunks.size();
    }

    public boolean isChunkOpen(int chunkX, int chunkZ) {
        return openChunks.contains(chunkKey(chunkX, chunkZ));
    }

    public void openChunk(int chunkX, int chunkZ) {
        openChunks.add(chunkKey(chunkX, chunkZ));
        updateBoundsFromOpenChunks();
    }

    public void updateBoundsFromOpenChunks() {
        if (openChunks.isEmpty()) {
            openChunks.add(chunkKey(centerChunkX, centerChunkZ));
        }

        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (String key : openChunks) {
            int[] chunk = parseChunkKey(key);
            minX = Math.min(minX, chunk[0]);
            maxX = Math.max(maxX, chunk[0]);
            minZ = Math.min(minZ, chunk[1]);
            maxZ = Math.max(maxZ, chunk[1]);
        }

        minChunkX = minX;
        maxChunkX = maxX;
        minChunkZ = minZ;
        maxChunkZ = maxZ;
        unlockedChunks = openChunkCount();
        chunkBoundsInitialized = true;
    }

    public static String chunkKey(int chunkX, int chunkZ) {
        return chunkX + "," + chunkZ;
    }

    public static int[] parseChunkKey(String key) {
        String[] parts = key.split(",", 2);
        return new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
    }

    private int squareChunkCount(int radius) {
        int diameter = Math.max(0, radius) * 2 + 1;
        return diameter * diameter;
    }
}
