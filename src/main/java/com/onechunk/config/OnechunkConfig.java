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

    public static class MessageConfig {
        @SerializedName("quest-completed")
        public String questCompleted = "&a{player} completed: &f{quest} &7-> &b+{chunks} chunk";

        @SerializedName("chapter-completed")
        public String chapterCompleted = "&6&lChapter Complete! &f{chapter} &7-> &b+{chunks} bonus chunk(s)";

        @SerializedName("all-quests-completed")
        public String allQuestsCompleted = "&dAll main quests complete! &7Daily quests stay active (&f/onechunk daily&7).";

        @SerializedName("quest-progress")
        public String questProgress = "&bOnechunk &7| &f{quest}: &a{progress}&7/&a{amount}";

        @SerializedName("welcome-title")
        public String welcomeTitle = "&b&lOnechunk Odyssey";

        @SerializedName("welcome-subtitle")
        public String welcomeSubtitle = "&fRebirth &7• &bOne chunk, infinite choice.";

        @SerializedName("welcome-chat")
        public String welcomeChat = "&b&lOnechunk &8>> &fPress &e[J] &fto open the Odyssey Journal, &e[H] &ffor HUD, or use &f/onechunk quest&7 / &f/onechunk daily&7.";

        @SerializedName("advancement-reward")
        public String advancementReward = "&dAdvancement: &f{advancement} &7-> &b+{chunks} chunk";

        @SerializedName("questline-completed")
        public String questlineCompleted = "&6&lFree the End! &fChallenge complete. &aThe whole world is open.";

        @SerializedName("dragon-defeated")
        public String dragonDefeated = "&d&l{player} slew the Ender Dragon! &fReward: &bWorld Core &7(Sneak + RMB to unbind the world, or keep expanding!).";

        @SerializedName("chunks-added")
        public String chunksAdded = "&b+{chunks} Chunk Expander &7for &f{reason}&7. Use it on a locked chunk or open the Map (&eJ&7).";

        @SerializedName("expanded")
        public String expanded = "&aExpanded {direction}: &f{chunks} chunk. &7Ready: &b{pending}";

        @SerializedName("chunk-opened")
        public String chunkOpened = "&aChunk opened: &f{x}, {z} &7Ready: &b{pending}";

        @SerializedName("chunk-open-failed")
        public String chunkOpenFailed = "&cAim at a locked neighboring chunk (or open Map with J).";

        @SerializedName("no-pending-chunks")
        public String noPendingChunks = "&cNo chunks ready yet. &7Press &eJ &7to check your quests.";

        @SerializedName("daily-started")
        public String dailyStarted = "&eDaily goals refreshed! &7Press &eJ &7or run &f/onechunk daily&7.";

        @SerializedName("daily-completed")
        public String dailyCompleted = "&e{player} finished daily: &f{quest} &7-> &b+{chunks} chunk";

        @SerializedName("daily-sweep")
        public String dailySweep = "&6&lDaily Sweep! &fStreak: &e{streak}d &7-> &b+{chunks} bonus chunk(s)";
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
