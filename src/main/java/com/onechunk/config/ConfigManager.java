package com.onechunk.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.onechunk.OnechunkMod;
import com.onechunk.quest.Chapter;
import com.onechunk.quest.DefaultContent;
import com.onechunk.quest.Quest;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path configPath = FabricLoader.getInstance().getConfigDir().resolve("onechunk.json");
    private final Path legacyConfigPath = FabricLoader.getInstance().getConfigDir().resolve("chunkbound.json");
    private OnechunkConfig config = new OnechunkConfig();

    public void load() {
        try {
            if (Files.notExists(configPath)) {
                if (Files.exists(legacyConfigPath)) {
                    OnechunkMod.LOGGER.info("Legacy chunkbound.json found; generating fresh onechunk.json for 2.0.0.");
                }
                saveDefault();
                return;
            }
            try (Reader reader = Files.newBufferedReader(configPath)) {
                OnechunkConfig loaded = GSON.fromJson(reader, OnechunkConfig.class);
                config = loaded == null ? new OnechunkConfig() : loaded;
                normalize();
                saveCurrent();
            }
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to load Onechunk config. Using defaults.", exception);
            config = new OnechunkConfig();
        }
    }

    public void reload() {
        load();
    }

    private void saveDefault() throws IOException {
        config = new OnechunkConfig();
        saveCurrent();
    }

    private void saveCurrent() throws IOException {
        Files.createDirectories(configPath.getParent());
        try (Writer writer = Files.newBufferedWriter(configPath)) {
            GSON.toJson(config, writer);
        }
    }

    private void normalize() {
        if (config.messages == null) config.messages = new OnechunkConfig.MessageConfig();
        if (config.sounds == null) config.sounds = new OnechunkConfig.SoundConfig();
        if (config.advancements == null) config.advancements = new OnechunkConfig.AdvancementConfig();
        if (config.advancements.specialRewards == null || config.advancements.specialRewards.isEmpty()) {
            config.advancements.specialRewards = DefaultContent.defaultAdvancementRewards();
        }
        if (config.daily == null) config.daily = new OnechunkConfig.DailyConfig();
        config.daily.questsPerDay = Math.max(1, config.daily.questsPerDay);
        config.daily.rewardChunks = Math.max(1, config.daily.rewardChunks);
        config.daily.sweepBonusChunks = Math.max(0, config.daily.sweepBonusChunks);
        if (config.daily.quests == null || config.daily.quests.isEmpty()) {
            config.daily.quests = DefaultContent.defaultDailyQuests();
        }
        if (config.chapters == null || config.chapters.isEmpty()) {
            config.chapters = DefaultContent.defaultChapters();
        }
        if (config.quests == null || config.quests.isEmpty()) {
            config.quests = DefaultContent.defaultQuests();
        }

        // Fill missing metadata on custom/older quests without deleting user additions
        Map<String, Chapter> chapterMap = new HashMap<>();
        for (Chapter ch : config.chapters) {
            if (ch.id != null) chapterMap.put(ch.id, ch);
        }
        for (Chapter def : DefaultContent.defaultChapters()) {
            if (!chapterMap.containsKey(def.id)) {
                config.chapters.add(def);
                chapterMap.put(def.id, def);
            }
        }
        Set<String> seenIds = new HashSet<>();
        for (Quest q : config.quests) {
            if (q.id != null) seenIds.add(q.id);
            if (q.chapterId == null || q.chapterId.isBlank() || !chapterMap.containsKey(q.chapterId)) {
                q.chapterId = config.chapters.get(0).id;
            }
            if (q.amount <= 0) q.amount = 1;
        }
        for (Quest def : DefaultContent.defaultQuests()) {
            if (!seenIds.contains(def.id)) {
                config.quests.add(def);
            }
        }

        config.startingRadiusChunks = Math.max(0, config.startingRadiusChunks);
        config.chunksPerQuest = Math.max(1, config.chunksPerQuest);
        config.voidChunkMode = true;
    }

    public OnechunkConfig getConfig() {
        return config;
    }

    public Path getConfigPath() {
        return configPath;
    }
}
