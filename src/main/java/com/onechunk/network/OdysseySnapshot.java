package com.onechunk.network;

import java.util.ArrayList;
import java.util.List;

public class OdysseySnapshot {
    public static final int FLAG_OPEN = 1 << 0;
    public static final int FLAG_SURFACE_WATER = 1 << 1;
    public static final int FLAG_DEEP_WATER = 1 << 2;
    public static final int FLAG_SURFACE_LAVA = 1 << 3;
    public static final int FLAG_DEEP_LAVA = 1 << 4;
    public static final int FLAG_CONTAINER = 1 << 5;
    public static final int FLAG_LOOT_CONTAINER = 1 << 6;
    public static final int FLAG_LEGACY_SCOUT = 1 << 7;
    public static final int FLAG_UNSCOUTED = 1 << 8;

    public boolean enabled = true;
    public boolean challengeCompleted;
    public int unlockedChunks;
    public int pendingChunks;
    public int centerChunkX;
    public int centerChunkZ;
    public int playerChunkX;
    public int playerChunkZ;
    public float playerYaw;
    public String playerDimension = "overworld";
    public int netherBaseChunkX;
    public int netherBaseChunkZ;
    public boolean mapTruncated;

    public long dailyDay;
    public long ticksUntilNextDay;
    public int dailyStreak;
    public boolean dailySweepClaimed;
    public int dailySweepBonus;
    public boolean dailyEnabled = true;

    public List<ChapterEntry> chapters = new ArrayList<>();
    public List<QuestEntry> mainQuests = new ArrayList<>();
    public List<QuestEntry> dailyQuests = new ArrayList<>();
    public List<AdvancementEntryDto> advancements = new ArrayList<>();
    public List<String> pinnedQuestIds = new ArrayList<>();

    // Compact wire format: biomePalette + [x, z, biomeIdx, surfaceY, flags, lavaY, packedPos]
    // packedPos: (waterXZ << 16) | (lavaXZ << 8) | lootXZ, each XZ = (localX << 4) | localZ
    public List<String> biomePalette = new ArrayList<>();
    public List<int[]> chunks = new ArrayList<>();
    public List<PlayerMarker> players = new ArrayList<>();

    public void normalize() {
        if (playerDimension == null) playerDimension = "overworld";
        if (chapters == null) chapters = new ArrayList<>();
        if (mainQuests == null) mainQuests = new ArrayList<>();
        if (dailyQuests == null) dailyQuests = new ArrayList<>();
        if (advancements == null) advancements = new ArrayList<>();
        if (pinnedQuestIds == null) pinnedQuestIds = new ArrayList<>();
        if (biomePalette == null) biomePalette = new ArrayList<>();
        if (chunks == null) chunks = new ArrayList<>();
        if (players == null) players = new ArrayList<>();
    }

    public static int packChunkFlags(
            boolean open,
            boolean surfaceWater,
            boolean deepWater,
            boolean surfaceLava,
            boolean deepLava,
            boolean container,
            boolean lootContainer,
            boolean legacyScout,
            boolean unscouted
    ) {
        int flags = 0;
        if (open) flags |= FLAG_OPEN;
        if (surfaceWater) flags |= FLAG_SURFACE_WATER;
        if (deepWater) flags |= FLAG_DEEP_WATER;
        if (surfaceLava) flags |= FLAG_SURFACE_LAVA;
        if (deepLava) flags |= FLAG_DEEP_LAVA;
        if (container) flags |= FLAG_CONTAINER;
        if (lootContainer) flags |= FLAG_LOOT_CONTAINER;
        if (legacyScout) flags |= FLAG_LEGACY_SCOUT;
        if (unscouted) flags |= FLAG_UNSCOUTED;
        return flags;
    }

    public static class ChapterEntry {
        public String id;
        public String title;
        public String titleKey;
        public String iconItem;
        public int order;
        public int bonusChunks;
        public int accentColor;
        public int doneCount;
        public int totalCount;
        public boolean completed;
    }

    public static class QuestEntry {
        public String id;
        public String chapterId;
        public String type;
        public String title;
        public String titleKey;
        public String iconItem;
        public int progress;
        public int amount;
        public int rewardChunks;
        public boolean completed;
        public boolean daily;
    }

    public static class AdvancementEntryDto {
        public String id;
        public String title;
        public String titleKey;
        public int rewardChunks;
        public boolean rewarded;
    }

    public static class PlayerMarker {
        public String name;
        public double x;
        public double z;
        public float yaw;
        public String dim = "overworld";
        public boolean self;
    }

    public static class ChunkEntry {
        public int x;
        public int z;
        public String biomeId = "";
        public int surfaceY = 64;
        public int lavaY = Integer.MIN_VALUE;
        public int waterPos = -1;
        public int lavaPos = -1;
        public int lootPos = -1;
        public boolean open;
        public boolean hasSurfaceWater;
        public boolean hasDeepWater;
        public boolean hasSurfaceLava;
        public boolean hasDeepLava;
        public boolean hasBlockEntity;
        public boolean hasLootContainer;
        public boolean legacyScout;
        public boolean unscouted;
    }
}
