package com.onechunk.config;

import com.google.gson.annotations.SerializedName;
import com.onechunk.quest.Chapter;
import com.onechunk.quest.DefaultContent;
import com.onechunk.quest.Quest;

import java.util.List;
import java.util.Map;

public class OnechunkConfig {
    public boolean enabled = true;

    @SerializedName("starting-radius-chunks")
    public int startingRadiusChunks = 0;

    @SerializedName("chunks-per-quest")
    public int chunksPerQuest = 1;

    @SerializedName("use-world-border")
    public boolean useWorldBorder = false;

    @SerializedName("void-chunk-mode")
    public boolean voidChunkMode = true;

    @SerializedName("scout-enabled")
    public boolean scoutEnabled = true;

    @SerializedName("world-core-admin-only")
    public boolean worldCoreAdminOnly = false;

    @SerializedName("enforce-chunk-boundary")
    public boolean enforceChunkBoundary = false;

    // Warning: setting this to false lets players build inside closed void chunks, which may be wiped on rejoin/respawn.
    @SerializedName("block-build-in-closed-chunks")
    public boolean blockBuildInClosedChunks = true;

    public AdvancementConfig advancements = new AdvancementConfig();
    public DailyConfig daily = new DailyConfig();
    public MessageConfig messages = new MessageConfig();
    public SoundConfig sounds = new SoundConfig();
    public List<Chapter> chapters = DefaultContent.defaultChapters();
    public List<Quest> quests = DefaultContent.defaultQuests();

    public static class DailyConfig {
        public boolean enabled = true;

        @SerializedName("quests-per-day")
        public int questsPerDay = 5;

        @SerializedName("reward-chunks")
        public int rewardChunks = 1;

        @SerializedName("sweep-bonus-chunks")
        public int sweepBonusChunks = 2;

        public List<Quest> quests = DefaultContent.defaultDailyQuests();
    }

    // Empty string = use localized lang/*.json translation (Text.translatable).
    // Set any field to a custom "&"-formatted string to override it server-side.
    public static class MessageConfig {
        @SerializedName("quest-completed")
        public String questCompleted = "";

        @SerializedName("chapter-completed")
        public String chapterCompleted = "";

        @SerializedName("all-quests-completed")
        public String allQuestsCompleted = "";

        @SerializedName("quest-progress")
        public String questProgress = "";

        @SerializedName("welcome-title")
        public String welcomeTitle = "";

        @SerializedName("welcome-subtitle")
        public String welcomeSubtitle = "";

        @SerializedName("welcome-chat")
        public String welcomeChat = "";

        @SerializedName("advancement-reward")
        public String advancementReward = "";

        @SerializedName("questline-completed")
        public String questlineCompleted = "";

        @SerializedName("dragon-defeated")
        public String dragonDefeated = "";

        @SerializedName("chunks-added")
        public String chunksAdded = "";

        @SerializedName("expanded")
        public String expanded = "";

        @SerializedName("chunk-opened")
        public String chunkOpened = "";

        @SerializedName("chunk-open-failed")
        public String chunkOpenFailed = "";

        @SerializedName("no-pending-chunks")
        public String noPendingChunks = "";

        @SerializedName("daily-started")
        public String dailyStarted = "";

        @SerializedName("daily-completed")
        public String dailyCompleted = "";

        @SerializedName("daily-sweep")
        public String dailySweep = "";
    }

    public static class SoundConfig {
        public boolean enabled = true;
        public String welcome = "minecraft:block.beacon.activate";

        @SerializedName("quest-progress")
        public String questProgress = "minecraft:block.note_block.hat";

        @SerializedName("quest-completed")
        public String questCompleted = "minecraft:entity.player.levelup";

        @SerializedName("chapter-completed")
        public String chapterCompleted = "minecraft:ui.toast.challenge_complete";

        @SerializedName("daily-started")
        public String dailyStarted = "minecraft:block.note_block.pling";

        @SerializedName("admin-action")
        public String adminAction = "minecraft:block.note_block.chime";

        @SerializedName("reload")
        public String reload = "minecraft:block.amethyst_block.chime";

        @SerializedName("advancement-reward")
        public String advancementReward = "minecraft:entity.player.levelup";

        @SerializedName("questline-completed")
        public String questlineCompleted = "minecraft:ui.toast.challenge_complete";

        public float volume = 0.8F;
        public float pitch = 1.0F;
    }

    public static class AdvancementConfig {
        public boolean enabled = true;

        @SerializedName("special-rewards")
        public Map<String, Integer> specialRewards = DefaultContent.defaultAdvancementRewards();
    }
}
