package com.onechunk.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.onechunk.OnechunkMod;
import com.onechunk.quest.Chapter;
import com.onechunk.quest.DefaultContent;
import com.onechunk.quest.Quest;
import com.onechunk.util.AtomicFileUtil;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path configPath = FabricLoader.getInstance().getConfigDir().resolve("onechunk.json");
    private final Path legacyConfigPath = FabricLoader.getInstance().getConfigDir().resolve("chunkbound.json");
    private OnechunkConfig config = new OnechunkConfig();

    public void load() {
        try {
            if (Files.notExists(configPath)) {
                if (Files.exists(legacyConfigPath)) {
                    OnechunkMod.LOGGER.info("Legacy chunkbound.json detected; creating fresh onechunk.json (old 1.x format is not auto-copied).");
                }
                saveDefault();
                return;
            }
            try (Reader reader = Files.newBufferedReader(configPath)) {
                OnechunkConfig loaded = GSON.fromJson(reader, OnechunkConfig.class);
                if (loaded == null) {
                    config = new OnechunkConfig();
                    saveCurrent();
                    return;
                }
                config = loaded;
                boolean changed = normalize(config);
                if (changed) {
                    saveCurrent();
                }
            }
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to load Onechunk config. Using defaults in memory (existing file left untouched).", exception);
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
        AtomicFileUtil.writeStringAtomic(configPath, GSON.toJson(config), true);
    }

    /**
     * Normalizes a loaded config without resurrecting admin-deleted default quests
     * or rewriting untouched files on every startup.
     */
    public static boolean normalize(OnechunkConfig cfg) {
        boolean changed = false;
        if (cfg.messages == null) {
            cfg.messages = new OnechunkConfig.MessageConfig();
            changed = true;
        }
        if (cfg.sounds == null) {
            cfg.sounds = new OnechunkConfig.SoundConfig();
            changed = true;
        }
        if (cfg.advancements == null) {
            cfg.advancements = new OnechunkConfig.AdvancementConfig();
            changed = true;
        }
        if (cfg.advancements.specialRewards == null) {
            cfg.advancements.specialRewards = DefaultContent.defaultAdvancementRewards();
            changed = true;
        } else {
            changed |= cfg.advancements.specialRewards.entrySet().removeIf(
                    e -> e.getKey() == null || e.getKey().isBlank() || e.getValue() == null || e.getValue() <= 0
            );
        }

        if (cfg.daily == null) {
            cfg.daily = new OnechunkConfig.DailyConfig();
            changed = true;
        }
        if (cfg.daily.questsPerDay < 1) {
            cfg.daily.questsPerDay = 1;
            changed = true;
        }
        if (cfg.daily.rewardChunks < 1) {
            cfg.daily.rewardChunks = 1;
            changed = true;
        }
        if (cfg.daily.sweepBonusChunks < 0) {
            cfg.daily.sweepBonusChunks = 0;
            changed = true;
        }
        if (cfg.daily.quests == null || cfg.daily.quests.isEmpty()) {
            cfg.daily.quests = DefaultContent.defaultDailyQuests();
            changed = true;
        } else {
            changed |= sanitizeQuests(cfg.daily.quests, null, null);
        }

        if (cfg.chapters == null || cfg.chapters.isEmpty()) {
            cfg.chapters = DefaultContent.defaultChapters();
            changed = true;
        } else {
            changed |= cfg.chapters.removeIf(ch -> ch == null || ch.id == null || ch.id.isBlank());
            if (cfg.chapters.isEmpty()) {
                cfg.chapters = DefaultContent.defaultChapters();
                changed = true;
            }
        }

        if (cfg.quests == null || cfg.quests.isEmpty()) {
            cfg.quests = DefaultContent.defaultQuests();
            changed = true;
        }

        Map<String, Chapter> chapterMap = new HashMap<>();
        for (Chapter ch : cfg.chapters) {
            chapterMap.put(ch.id, ch);
        }
        String fallbackChapterId = cfg.chapters.get(0).id;
        changed |= sanitizeQuests(cfg.quests, chapterMap, fallbackChapterId);

        if (cfg.startingRadiusChunks < 0) {
            cfg.startingRadiusChunks = 0;
            changed = true;
        }
        if (cfg.chunksPerQuest < 1) {
            cfg.chunksPerQuest = 1;
            changed = true;
        }
        return changed;
    }

    private static boolean sanitizeQuests(List<Quest> quests, Map<String, Chapter> chapterMap, String fallbackChapterId) {
        boolean changed = quests.removeIf(q -> q == null || q.id == null || q.id.isBlank());
        for (Quest q : quests) {
            if (q.amount <= 0) {
                q.amount = 1;
                changed = true;
            }
            if (chapterMap != null && fallbackChapterId != null
                    && (q.chapterId == null || q.chapterId.isBlank() || !chapterMap.containsKey(q.chapterId))) {
                q.chapterId = fallbackChapterId;
                changed = true;
            }
        }
        return changed;
    }

    public OnechunkConfig getConfig() {
        return config;
    }

    public Path getConfigPath() {
        return configPath;
    }
}
