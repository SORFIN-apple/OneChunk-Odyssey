package com.onechunk.network;

import java.util.ArrayList;
import java.util.List;

public class OdysseySnapshot {
    public boolean enabled = true;
    public boolean dragonDefeated;
    public boolean challengeCompleted;
    public int unlockedChunks;
    public int pendingChunks;
    public int centerChunkX;
    public int centerChunkZ;
    public int playerChunkX;
    public int playerChunkZ;
    public String playerDimension = "overworld";
    public double centerX;
    public double centerZ;
    public int netherBaseChunkX;
    public int netherBaseChunkZ;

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
    public List<ChunkEntry> openChunks = new ArrayList<>();
    public List<ChunkEntry> frontierChunks = new ArrayList<>();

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

    public static class ChunkEntry {
        public int x;
        public int z;
        public String biomeId = "minecraft:plains";
        public int surfaceY = 64;
        public boolean hasWater;
        public boolean hasLava;
        public boolean hasBlockEntity;
        public boolean open;
    }
}
