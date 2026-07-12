package com.chunkbound.config;

import com.chunkbound.ChunkboundMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

public class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> OLD_DEFAULT_QUEST_IDS = Set.of(
            "mine_stone",
            "mine_cobblestone",
            "craft_stone_pickaxe",
            "collect_iron_ingots",
            "craft_iron_pickaxe",
            "collect_coal",
            "kill_zombie",
            "collect_diamond",
            "collect_obsidian",
            "enter_nether",
            "collect_blaze_rod",
            "kill_enderman",
            "collect_ender_pearls",
            "collect_eyes_of_ender",
            "craft_enchanting_table",
            "enter_end",
            "kill_dragon"
    );
    private static final Set<String> END_ADVANCEMENT_REWARD_IDS = Set.of(
            "minecraft:story/follow_ender_eye",
            "minecraft:story/enter_the_end",
            "minecraft:end/kill_dragon"
    );
    private static final Set<String> PROMOTED_MAIN_QUEST_DAILY_IDS = Set.of(
            "daily_craft_item_frame",
            "daily_craft_barrel",
            "daily_craft_fishing_rod",
            "daily_craft_oak_boat",
            "daily_craft_smoker",
            "daily_craft_blast_furnace"
    );
    private final Path configPath = FabricLoader.getInstance().getConfigDir().resolve("chunkbound.json");
    private ChunkboundConfig config = new ChunkboundConfig();

    public void load() {
        try {
            if (Files.notExists(configPath)) {
                saveDefault();
                return;
            }

            try (Reader reader = Files.newBufferedReader(configPath)) {
                ChunkboundConfig loaded = GSON.fromJson(reader, ChunkboundConfig.class);
                config = loaded == null ? new ChunkboundConfig() : loaded;
                normalize();
                saveCurrent();
            }
        } catch (Exception exception) {
            ChunkboundMod.LOGGER.error("Failed to load Chunkbound config. Using defaults.", exception);
            config = new ChunkboundConfig();
        }
    }

    public void reload() {
        load();
    }

    private void saveDefault() throws IOException {
        Files.createDirectories(configPath.getParent());
        config = new ChunkboundConfig();
        try (Writer writer = Files.newBufferedWriter(configPath)) {
            GSON.toJson(config, writer);
        }
    }

    private void saveCurrent() throws IOException {
        Files.createDirectories(configPath.getParent());
        try (Writer writer = Files.newBufferedWriter(configPath)) {
            GSON.toJson(config, writer);
        }
    }

    private void normalize() {
        if (config.messages == null) {
            config.messages = new ChunkboundConfig.MessageConfig();
        } else {
            normalizeMessages();
        }
        if (config.advancements == null) {
            config.advancements = new ChunkboundConfig.AdvancementConfig();
        } else if (config.advancements.specialRewards == null) {
            config.advancements.specialRewards = new ChunkboundConfig.AdvancementConfig().specialRewards;
        } else {
            var existingRewards = config.advancements.specialRewards;
            var defaultRewards = new ChunkboundConfig.AdvancementConfig().specialRewards;
            defaultRewards.putAll(existingRewards);
            config.advancements.specialRewards = defaultRewards;
        }
        config.advancements.specialRewards.keySet().removeAll(END_ADVANCEMENT_REWARD_IDS);
        if (config.daily == null) {
            config.daily = new ChunkboundConfig.DailyConfig();
        }
        config.daily.questsPerDay = Math.max(1, config.daily.questsPerDay);
        config.daily.rewardChunks = Math.max(1, config.daily.rewardChunks);
        if (config.daily.quests == null || config.daily.quests.isEmpty()) {
            config.daily.quests = ChunkboundConfig.defaultDailyQuests();
        }
        config.daily.quests.removeIf(quest -> quest.id != null && PROMOTED_MAIN_QUEST_DAILY_IDS.contains(quest.id));
        Set<String> existingDailyQuestIds = new HashSet<>();
        for (var quest : config.daily.quests) {
            if (quest.id != null && !quest.id.isBlank()) {
                existingDailyQuestIds.add(quest.id);
            }
        }
        for (var defaultQuest : ChunkboundConfig.defaultDailyQuests()) {
            if (!existingDailyQuestIds.contains(defaultQuest.id)) {
                config.daily.quests.add(defaultQuest);
            }
        }
        if (config.sounds == null) {
            config.sounds = new ChunkboundConfig.SoundConfig();
        }
        if (config.quests == null || config.quests.isEmpty()) {
            config.quests = ChunkboundConfig.defaultQuests();
        }
        Set<String> currentDefaultIds = new HashSet<>();
        for (var defaultQuest : ChunkboundConfig.defaultQuests()) {
            currentDefaultIds.add(defaultQuest.id);
        }
        config.quests.removeIf(quest -> quest.id != null
                && OLD_DEFAULT_QUEST_IDS.contains(quest.id)
                && !currentDefaultIds.contains(quest.id));
        config.startingRadiusChunks = Math.max(0, config.startingRadiusChunks);
        config.chunksPerQuest = Math.max(1, config.chunksPerQuest);
        config.questlineCompletionRewardChunks = Math.max(0, config.questlineCompletionRewardChunks);
        config.useWorldBorder = false;
        config.voidChunkMode = true;
        config.voidWorkBlocksPerTick = Math.max(128, config.voidWorkBlocksPerTick);

        Set<String> existingQuestIds = new HashSet<>();
        for (var quest : config.quests) {
            if (quest.id != null && !quest.id.isBlank()) {
                existingQuestIds.add(quest.id);
            }
        }
        for (var defaultQuest : ChunkboundConfig.defaultQuests()) {
            if (!existingQuestIds.contains(defaultQuest.id)) {
                config.quests.add(defaultQuest);
            }
        }
        for (int i = 0; i < config.quests.size(); i++) {
            for (var defaultQuest : ChunkboundConfig.defaultQuests()) {
                if (defaultQuest.id.equals(config.quests.get(i).id)) {
                    config.quests.set(i, defaultQuest);
                    break;
                }
            }
        }
        config.quests.sort(Comparator.comparingInt(this::defaultQuestOrder));
        config.advancements.rewardChunks = 0;
    }

    private int defaultQuestOrder(com.chunkbound.quest.Quest quest) {
        var defaults = ChunkboundConfig.defaultQuests();
        for (int i = 0; i < defaults.size(); i++) {
            if (defaults.get(i).id.equals(quest.id)) {
                return i;
            }
        }
        return defaults.size() + 100;
    }

    private void normalizeMessages() {
        ChunkboundConfig.MessageConfig messages = config.messages;
        ChunkboundConfig.MessageConfig defaults = new ChunkboundConfig.MessageConfig();

        messages.questCompleted = replaceOldDefault(messages.questCompleted,
                "&a* Nice! &fQuest done &7>> &b+{chunks} expansion chunk",
                defaults.questCompleted);
        messages.questCompleted = replaceOldDefault(messages.questCompleted,
                "Quest completed! +{chunks} chunk unlocked",
                defaults.questCompleted);
        messages.questCompleted = replaceOldDefault(messages.questCompleted,
                "Quest completed! +1 chunk unlocked",
                defaults.questCompleted);
        messages.allQuestsCompleted = replaceOldDefault(messages.allQuestsCompleted,
                "&d* Full questline complete. Beautiful run!",
                defaults.allQuestsCompleted);
        messages.questProgress = replaceOldDefault(messages.questProgress,
                "&e> {quest} &7- &a{progress}&7/&a{amount}",
                defaults.questProgress);
        messages.questStarted = replaceOldDefault(messages.questStarted,
                "&b* New goal: &f{quest}",
                defaults.questStarted);
        messages.welcomeSubtitle = replaceOldDefault(messages.welcomeSubtitle,
                "&fTiny start, cozy goals, bigger world.",
                defaults.welcomeSubtitle);
        messages.welcomeSubtitle = replaceOldDefault(messages.welcomeSubtitle,
                "&fOne chunk. Small goals. Bigger world.",
                defaults.welcomeSubtitle);
        messages.welcomeChat = replaceOldDefault(messages.welcomeChat,
                "&b* Welcome to Chunkbound! &fDo quests, grow the world, have fun.",
                defaults.welcomeChat);
        messages.welcomeChat = replaceOldDefault(messages.welcomeChat,
                "&bChunkbound: &fcomplete goals, earn chunks, expand with &e/chunkbound expand&f.",
                defaults.welcomeChat);
        messages.welcomeChat = replaceOldDefault(messages.welcomeChat,
                "[Chunkbound] Welcome. Complete quests to unlock new chunks around spawn.",
                defaults.welcomeChat);
        messages.advancementReward = replaceOldDefault(messages.advancementReward,
                "&d* Advancement sparkle: &f{advancement} &7>> &b+{chunks} expansion chunk",
                defaults.advancementReward);
        messages.advancementReward = replaceOldDefault(messages.advancementReward,
                "[Chunkbound] Advancement completed: {advancement} +{chunks} chunk unlocked.",
                defaults.advancementReward);
        messages.advancementReward = replaceOldDefault(messages.advancementReward,
                "[Chunkbound] Advancement completed: [{advancement}] +{chunks} chunk unlocked.",
                defaults.advancementReward);
        messages.questlineCompleted = replaceOldDefault(messages.questlineCompleted,
                "&6* Questline finished! &fFinal world bonus &7>> &b+{chunks} chunks",
                defaults.questlineCompleted);
        messages.questlineCompleted = replaceOldDefault(messages.questlineCompleted,
                "&6Questline finished! &fFinal bonus: &b+{chunks} chunks",
                defaults.questlineCompleted);
        messages.chunksAdded = replaceOldDefault(messages.chunksAdded,
                "&b* {chunks} expansion chunk(s) are ready. Use &f/chunkbound expand <north|south|east|west> &bto place them.",
                defaults.chunksAdded);
        messages.chunksAdded = replaceOldDefault(messages.chunksAdded,
                "&b+{chunks} chunk ready. &7Expand: &f/chunkbound expand north/south/east/west",
                defaults.chunksAdded);
        messages.expanded = replaceOldDefault(messages.expanded,
                "&a* Expanded {direction} by {chunks} chunk(s). &7Pending: &b{pending}",
                defaults.expanded);
        messages.noPendingChunks = replaceOldDefault(messages.noPendingChunks,
                "&cNo expansion chunks ready yet. Complete quests or advancements first.",
                defaults.noPendingChunks);
    }

    private String replaceOldDefault(String current, String oldDefault, String newDefault) {
        if (current == null || current.isBlank() || current.equals(oldDefault)) {
            return newDefault;
        }
        return current;
    }

    public ChunkboundConfig getConfig() {
        return config;
    }

    public Path getConfigPath() {
        return configPath;
    }
}
