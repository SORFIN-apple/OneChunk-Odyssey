package com.onechunk.progress;

import com.onechunk.util.ChunkMath;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class WorldProgress {
    public int unlockedChunks;
    public int pendingChunks;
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
    public boolean dragonDefeated;
    public boolean challengeCompleted;
    public long dailyDay = -1L;
    public int dailyStreak;
    public long lastSweepDay = -1L;
    public boolean dailySweepClaimed;

    public Map<String, Integer> questProgress = new HashMap<>();
    public Map<String, Integer> dailyQuestProgress = new HashMap<>();
    public Set<String> completedQuests = new HashSet<>();
    public Set<String> completedChapters = new HashSet<>();
    public Set<String> completedDailyQuests = new HashSet<>();
    public Set<String> rewardedAdvancements = new HashSet<>();
    public Set<String> openChunks = new HashSet<>();
    public Set<String> hiddenChunks = new HashSet<>();
    public List<String> dailyQuestIds = new ArrayList<>();
    public Map<String, ChunkScout> scoutCache = new HashMap<>();
    public Map<String, List<String>> pinnedQuests = new HashMap<>();

    // Legacy 1.0 fields retained solely for JSON migration
    public int currentQuestIndex;
    public int currentQuestProgress;

    public void reset(int startingRadiusChunks, double centerX, double centerZ) {
        int cX = (int) Math.floor(centerX / 16.0D);
        int cZ = (int) Math.floor(centerZ / 16.0D);
        int radius = Math.max(0, startingRadiusChunks);
        this.currentQuestIndex = 0;
        this.currentQuestProgress = 0;
        this.pendingChunks = 0;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.centerChunkX = cX;
        this.centerChunkZ = cZ;
        this.minChunkX = cX - radius;
        this.maxChunkX = cX + radius;
        this.minChunkZ = cZ - radius;
        this.maxChunkZ = cZ + radius;
        this.openChunks = new HashSet<>();
        for (int x = minChunkX; x <= maxChunkX; x++) {
            for (int z = minChunkZ; z <= maxChunkZ; z++) {
                this.openChunks.add(chunkKey(x, z));
            }
        }
        this.initialized = true;
        this.chunkBoundsInitialized = true;
        this.welcomeShown = false;
        this.advancementBaselineInitialized = false;
        this.questlineRewardClaimed = false;
        this.dragonDefeated = false;
        this.challengeCompleted = false;
        this.dailyDay = -1L;
        this.dailyStreak = 0;
        this.lastSweepDay = -1L;
        this.dailySweepClaimed = false;
        this.questProgress = new HashMap<>();
        this.dailyQuestProgress = new HashMap<>();
        this.completedQuests = new HashSet<>();
        this.completedChapters = new HashSet<>();
        this.completedDailyQuests = new HashSet<>();
        this.rewardedAdvancements = new HashSet<>();
        this.hiddenChunks = new HashSet<>();
        this.dailyQuestIds = new ArrayList<>();
        this.scoutCache = new HashMap<>();
        this.pinnedQuests = new HashMap<>();
        this.unlockedChunks = openChunkCount();
    }

    public void normalize() {
        if (questProgress == null) questProgress = new HashMap<>();
        if (dailyQuestProgress == null) dailyQuestProgress = new HashMap<>();
        if (completedQuests == null) completedQuests = new HashSet<>();
        if (completedChapters == null) completedChapters = new HashSet<>();
        if (completedDailyQuests == null) completedDailyQuests = new HashSet<>();
        if (rewardedAdvancements == null) rewardedAdvancements = new HashSet<>();
        if (openChunks == null) openChunks = new HashSet<>();
        if (hiddenChunks == null) hiddenChunks = new HashSet<>();
        if (dailyQuestIds == null) dailyQuestIds = new ArrayList<>();
        if (scoutCache == null) scoutCache = new HashMap<>();
        if (pinnedQuests == null) pinnedQuests = new HashMap<>();
        openChunks.removeIf(k -> parseChunkKeyOrNull(k) == null);
        if (!openChunks.isEmpty()) {
            updateBoundsFromOpenChunks();
        }
        pendingChunks = Math.max(0, pendingChunks);
        dailyStreak = Math.max(0, dailyStreak);
    }

    public void initializeChunkBoundsFromCenter() {
        if (chunkBoundsInitialized && !openChunks.isEmpty()) {
            return;
        }
        centerChunkX = ChunkMath.floorChunk(centerX);
        centerChunkZ = ChunkMath.floorChunk(centerZ);
        if (openChunks.isEmpty()) {
            // Preserve legacy 1.0 rectangular bounds when migrating chunkbound_progress.json
            boolean hasLegacyBounds = (minChunkX != 0 || maxChunkX != 0 || minChunkZ != 0 || maxChunkZ != 0)
                    && maxChunkX >= minChunkX && maxChunkZ >= minChunkZ
                    && (long) (maxChunkX - minChunkX + 1) * (maxChunkZ - minChunkZ + 1) <= 10_000L;
            if (hasLegacyBounds) {
                for (int x = minChunkX; x <= maxChunkX; x++) {
                    for (int z = minChunkZ; z <= maxChunkZ; z++) {
                        openChunks.add(chunkKey(x, z));
                    }
                }
            } else {
                openChunks.add(chunkKey(centerChunkX, centerChunkZ));
            }
        }
        updateBoundsFromOpenChunks();
    }

    public int openChunkCount() {
        return openChunks.size();
    }

    public boolean isChunkOpen(int chunkX, int chunkZ) {
        return openChunks.contains(chunkKey(chunkX, chunkZ));
    }

    public boolean isAdjacentToOpenChunk(int chunkX, int chunkZ) {
        return isChunkOpen(chunkX + 1, chunkZ)
                || isChunkOpen(chunkX - 1, chunkZ)
                || isChunkOpen(chunkX, chunkZ + 1)
                || isChunkOpen(chunkX, chunkZ - 1);
    }

    public boolean canOpenChunk(int chunkX, int chunkZ) {
        return !isChunkOpen(chunkX, chunkZ) && isAdjacentToOpenChunk(chunkX, chunkZ);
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
            int[] c = parseChunkKeyOrNull(key);
            if (c == null) continue;
            if (c[0] < minX) minX = c[0];
            if (c[0] > maxX) maxX = c[0];
            if (c[1] < minZ) minZ = c[1];
            if (c[1] > maxZ) maxZ = c[1];
        }
        if (minX == Integer.MAX_VALUE) {
            minX = maxX = centerChunkX;
            minZ = maxZ = centerChunkZ;
        }
        minChunkX = minX;
        maxChunkX = maxX;
        minChunkZ = minZ;
        maxChunkZ = maxZ;
        unlockedChunks = openChunkCount();
        chunkBoundsInitialized = true;
    }

    // 1 Overworld chunk maps to a 2x2 chunk footprint in the Nether anchored to spawn/8
    public int netherBaseChunkX() {
        return ChunkMath.netherBaseChunk(centerX);
    }

    public int netherBaseChunkZ() {
        return ChunkMath.netherBaseChunk(centerZ);
    }

    public int[] overworldChunkForNetherChunk(int netherChunkX, int netherChunkZ) {
        return ChunkMath.overworldChunkForNether(netherChunkX, netherChunkZ, centerChunkX, centerChunkZ, netherBaseChunkX(), netherBaseChunkZ());
    }

    public List<int[]> netherChunksForOverworldChunk(int owChunkX, int owChunkZ) {
        int[] start = ChunkMath.netherStartForOverworld(owChunkX, owChunkZ, centerChunkX, centerChunkZ, netherBaseChunkX(), netherBaseChunkZ());
        List<int[]> list = new ArrayList<>(4);
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                list.add(new int[]{start[0] + dx, start[1] + dz});
            }
        }
        return list;
    }

    public boolean isNetherChunkOpen(int netherChunkX, int netherChunkZ) {
        int[] ow = overworldChunkForNetherChunk(netherChunkX, netherChunkZ);
        return isChunkOpen(ow[0], ow[1]);
    }

    public static String chunkKey(int chunkX, int chunkZ) {
        return ChunkMath.chunkKey(chunkX, chunkZ);
    }

    public static int[] parseChunkKey(String key) {
        int[] parsed = ChunkMath.parseChunkKeyOrNull(key);
        if (parsed == null) {
            throw new IllegalArgumentException("Invalid chunk key: " + key);
        }
        return parsed;
    }

    public static int[] parseChunkKeyOrNull(String key) {
        return ChunkMath.parseChunkKeyOrNull(key);
    }
}
