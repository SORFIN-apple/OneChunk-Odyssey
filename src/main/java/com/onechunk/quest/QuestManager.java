package com.onechunk.quest;

import com.onechunk.border.BorderManager;
import com.onechunk.chunk.VoidChunkManager;
import com.onechunk.config.ConfigManager;
import com.onechunk.item.ModItems;
import com.onechunk.message.MessageManager;
import com.onechunk.network.OdysseyNetworking;
import com.onechunk.network.OdysseySnapshot;
import com.onechunk.progress.ChunkScout;
import com.onechunk.progress.WorldProgress;
import com.onechunk.storage.StorageManager;
import net.minecraft.advancement.Advancement;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.PlayerAdvancementTracker;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class QuestManager {
    private static final double EXPAND_RAY_DISTANCE = 96.0D;
    private static final double EXPAND_RAY_STEP = 0.5D;
    private static final long TICKS_PER_DAY = 24000L;
    private static final int MAX_PINS = 3;
    private static final String DRAGON_ADVANCEMENT_ID = "minecraft:end/kill_dragon";

    private final ConfigManager configManager;
    private final StorageManager storageManager;
    private final BorderManager borderManager;
    private final VoidChunkManager voidChunkManager;
    private final MessageManager messageManager;
    private final Map<UUID, Map<String, Integer>> inventorySnapshots = new HashMap<>();

    private MinecraftServer server;

    public QuestManager(ConfigManager configManager, StorageManager storageManager, BorderManager borderManager, VoidChunkManager voidChunkManager, MessageManager messageManager) {
        this.configManager = configManager;
        this.storageManager = storageManager;
        this.borderManager = borderManager;
        this.voidChunkManager = voidChunkManager;
        this.messageManager = messageManager;
    }

    public void initialize(MinecraftServer server) {
        this.server = server;
        inventorySnapshots.clear();
        migrateLinearProgress();
        voidChunkManager.ensureScoutForFrontier(server);
    }

    public void onBlockMined(ServerPlayerEntity player, BlockState state) {
        if (!configManager.getConfig().enabled) return;

        for (Quest q : incompleteQuestsOfType(QuestType.MINE_BLOCK)) {
            if (matchesBlock(q, state)) increment(player, q, 1);
        }
        for (Quest q : activeDailyQuestsOfType(QuestType.MINE_BLOCK)) {
            if (matchesBlock(q, state)) incrementDaily(player, q, 1);
        }
    }

    public void onMobKilled(ServerPlayerEntity player, EntityType<?> entityType) {
        if (!configManager.getConfig().enabled) return;

        for (Quest q : incompleteQuestsOfType(QuestType.KILL_MOB)) {
            if (matchesEntity(q, entityType)) increment(player, q, 1);
        }
        for (Quest q : activeDailyQuestsOfType(QuestType.KILL_MOB)) {
            if (matchesEntity(q, entityType)) incrementDaily(player, q, 1);
        }
    }

    public void scanInventory(ServerPlayerEntity player) {
        if (!configManager.getConfig().enabled) return;

        for (Quest q : incompleteQuestsOfType(QuestType.COLLECT_ITEM, QuestType.CRAFT_ITEM)) {
            trackInventoryGain(player, q);
        }
        for (Quest q : activeDailyQuestsOfType(QuestType.COLLECT_ITEM, QuestType.CRAFT_ITEM)) {
            trackDailyInventoryGain(player, q);
        }
    }

    public void scanBiomes(ServerPlayerEntity player) {
        if (!configManager.getConfig().enabled || player == null) return;
        List<Quest> biomeQuests = incompleteQuestsOfType(QuestType.VISIT_BIOME);
        if (biomeQuests.isEmpty()) return;

        RegistryEntry<Biome> entry = player.getServerWorld().getBiome(player.getBlockPos());
        String biomeId = entry.getKey().map(k -> k.getValue().toString()).orElse("");
        for (Quest q : biomeQuests) {
            if (matchesBiome(q, entry, biomeId)) {
                completeQuest(player, q);
            }
        }
    }

    public void scanAdvancements(ServerPlayerEntity player) {
        if (!configManager.getConfig().enabled || server == null) return;
        initializeAdvancementBaseline(player);

        PlayerAdvancementTracker tracker = player.getAdvancementTracker();
        WorldProgress progress = storageManager.getProgress();
        boolean changed = false;

        // Main quests of type ADVANCEMENT
        for (Quest q : incompleteQuestsOfType(QuestType.ADVANCEMENT)) {
            if (q.advancement == null || q.advancement.isBlank()) continue;
            AdvancementEntry adv = server.getAdvancementLoader().get(Identifier.tryParse(q.advancement));
            if (adv != null && tracker.getProgress(adv).isDone()) {
                progress.rewardedAdvancements.add(q.advancement);
                completeQuest(player, q);
                changed = true;
            }
        }

        if (!configManager.getConfig().advancements.enabled) {
            if (changed) syncAll();
            return;
        }

        int rewarded = 0;
        for (AdvancementEntry adv : server.getAdvancementLoader().getAdvancements()) {
            if (!shouldRewardAdvancement(adv, tracker)) continue;
            String id = adv.id().toString();
            if (progress.rewardedAdvancements.contains(id)) continue;

            progress.rewardedAdvancements.add(id);
            changed = true;
            if (DRAGON_ADVANCEMENT_ID.equals(id)) {
                onDragonDefeated(player);
                continue;
            }

            int reward = configManager.getConfig().advancements.specialRewards.getOrDefault(id, 0);
            if (reward > 0) {
                rewarded += reward;
                messageManager.advancementReward(player, adv, reward);
                grantExpansionItems(player, reward);
                messageManager.chunksAdded(player, reward, Advancement.getNameFromIdentity(adv).getString());
            }
        }

        if (rewarded > 0) {
            addPendingChunks(rewarded);
            storageManager.save(server);
        }
        if (changed) {
            syncAll();
        }
    }

    public void initializeAdvancementBaseline(ServerPlayerEntity player) {
        WorldProgress progress = storageManager.getProgress();
        if (progress.advancementBaselineInitialized || server == null) return;

        PlayerAdvancementTracker tracker = player.getAdvancementTracker();
        for (AdvancementEntry adv : server.getAdvancementLoader().getAdvancements()) {
            if (shouldRewardAdvancement(adv, tracker) && tracker.getProgress(adv).isDone()) {
                progress.rewardedAdvancements.add(adv.id().toString());
            }
        }
        progress.advancementBaselineInitialized = true;
        storageManager.save(server);
    }

    public void tickDaily(MinecraftServer server) {
        if (server == null || !configManager.getConfig().enabled || !configManager.getConfig().daily.enabled) return;
        WorldProgress progress = storageManager.getProgress();
        if (!progress.initialized || progress.challengeCompleted) return;

        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        if (overworld == null) return;

        long day = Math.max(0L, overworld.getTimeOfDay() / TICKS_PER_DAY);
        if (progress.dailyDay == day && !progress.dailyQuestIds.isEmpty()) return;

        boolean announce = progress.dailyDay >= 0L && !server.getPlayerManager().getPlayerList().isEmpty();
        rollDailyQuests(day);
        storageManager.save(server);
        if (announce) {
            messageManager.dailyStarted(server);
        }
        syncAll();
    }

    public void rerollDailyNow() {
        if (server == null) return;
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        long day = overworld == null ? 0L : Math.max(0L, overworld.getTimeOfDay() / TICKS_PER_DAY);
        WorldProgress progress = storageManager.getProgress();
        long seedOffset = System.currentTimeMillis() & 0xFFFFL;
        rollDailyQuests(day, day + seedOffset);
        storageManager.save(server);
        messageManager.dailyStarted(server);
        syncAll();
    }

    public void completeCurrentQuest() {
        completeCurrentQuest(null);
    }

    public void completeCurrentQuest(ServerPlayerEntity player) {
        incompleteQuests().stream().findFirst().ifPresent(q -> completeQuest(player, q));
    }

    public void addChunks(int amount) {
        addPendingChunks(amount);
        storageManager.save(server);
        syncAll();
    }

    public void addChunks(ServerPlayerEntity player, int amount) {
        addPendingChunks(amount);
        grantExpansionItems(player, amount);
        storageManager.save(server);
        syncAll();
    }

    public boolean expand(String direction, int amount) {
        WorldProgress progress = storageManager.getProgress();
        progress.initializeChunkBoundsFromCenter();
        int spend = Math.min(Math.max(1, amount), progress.pendingChunks);
        if (spend <= 0) return false;

        int opened = 0;
        for (int i = 0; i < spend; i++) {
            int[] next = nextChunkInDirection(progress, direction);
            if (next == null) break;
            progress.openChunk(next[0], next[1]);
            voidChunkManager.materialize(server, next[0], next[1]);
            opened++;
        }
        if (opened <= 0) return false;

        progress.pendingChunks -= opened;
        progress.unlockedChunks = progress.openChunkCount();
        voidChunkManager.ensureScoutForFrontier(server);
        borderManager.apply(server, progress);
        storageManager.save(server);
        syncAll();
        return true;
    }

    public boolean expandChunkFromMap(ServerPlayerEntity player, int owChunkX, int owChunkZ) {
        WorldProgress progress = storageManager.getProgress();
        if (!configManager.getConfig().enabled || server == null || !progress.initialized) return false;
        progress.initializeChunkBoundsFromCenter();
        if (progress.pendingChunks <= 0) {
            messageManager.noPendingChunks(player);
            return false;
        }
        if (!progress.canOpenChunk(owChunkX, owChunkZ)) {
            messageManager.chunkOpenFailed(player);
            return false;
        }

        openOverworldChunk(player, owChunkX, owChunkZ);
        if (!player.isCreative()) {
            consumeOneExpanderItem(player);
        }
        return true;
    }

    public boolean expandLookedChunk(ServerPlayerEntity player) {
        WorldProgress progress = storageManager.getProgress();
        if (!configManager.getConfig().enabled || server == null || !progress.initialized) return false;
        progress.initializeChunkBoundsFromCenter();
        if (progress.pendingChunks <= 0) {
            messageManager.noPendingChunks(player);
            return false;
        }

        int[] target = selectedClosedOverworldChunk(player, progress);
        if (target == null) {
            messageManager.chunkOpenFailed(player);
            return false;
        }

        openOverworldChunk(player, target[0], target[1]);
        return true;
    }

    private void openOverworldChunk(ServerPlayerEntity player, int owChunkX, int owChunkZ) {
        WorldProgress progress = storageManager.getProgress();
        progress.openChunk(owChunkX, owChunkZ);
        voidChunkManager.materialize(server, owChunkX, owChunkZ);
        progress.pendingChunks = Math.max(0, progress.pendingChunks - 1);
        progress.unlockedChunks = progress.openChunkCount();
        voidChunkManager.ensureScoutForFrontier(server);
        borderManager.apply(server, progress);
        storageManager.save(server);
        messageManager.chunkOpened(player, owChunkX, owChunkZ, progress.pendingChunks);
        syncAll();
    }

    private void consumeOneExpanderItem(ServerPlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isOf(ModItems.CHUNK_EXPANDER)) {
                stack.decrement(1);
                return;
            }
        }
    }

    public void togglePin(ServerPlayerEntity player, String questId) {
        if (player == null || questId == null || questId.isBlank()) return;
        WorldProgress progress = storageManager.getProgress();
        List<String> pins = progress.pinnedQuests.computeIfAbsent(player.getUuidAsString(), k -> new ArrayList<>());
        if (pins.contains(questId)) {
            pins.remove(questId);
        } else {
            if (pins.size() >= MAX_PINS) {
                pins.remove(0);
            }
            pins.add(questId);
        }
        storageManager.save(server);
        syncPlayer(player);
    }

    public void reset() {
        inventorySnapshots.clear();
        storageManager.initializeFromSpawn(server, configManager.getConfig());
        voidChunkManager.hideClosedChunksNearStart(server);
        voidChunkManager.ensureScoutForFrontier(server);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            voidChunkManager.ensurePlayerInsideOpenChunk(player);
        }
        borderManager.apply(server, storageManager.getProgress());
        storageManager.save(server);
        syncAll();
    }

    public void syncAll() {
        if (server == null) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            syncPlayer(p);
        }
    }

    public void syncPlayer(ServerPlayerEntity player) {
        if (player == null) return;
        OdysseyNetworking.sendState(player, buildSnapshot(player));
    }

    public OdysseySnapshot buildSnapshot(ServerPlayerEntity player) {
        WorldProgress progress = storageManager.getProgress();
        progress.normalize();
        var cfg = configManager.getConfig();

        OdysseySnapshot snap = new OdysseySnapshot();
        snap.enabled = cfg.enabled;
        snap.dragonDefeated = progress.dragonDefeated;
        snap.challengeCompleted = progress.challengeCompleted;
        snap.unlockedChunks = progress.unlockedChunks;
        snap.pendingChunks = progress.pendingChunks;
        snap.centerChunkX = progress.centerChunkX;
        snap.centerChunkZ = progress.centerChunkZ;
        snap.centerX = progress.centerX;
        snap.centerZ = progress.centerZ;
        snap.netherBaseChunkX = progress.netherBaseChunkX();
        snap.netherBaseChunkZ = progress.netherBaseChunkZ();
        if (player != null) {
            snap.playerChunkX = ChunkSectionPos.getSectionCoord(player.getX());
            snap.playerChunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
            snap.playerDimension = player.getWorld().getRegistryKey() == World.NETHER ? "the_nether"
                    : player.getWorld().getRegistryKey() == World.END ? "the_end" : "overworld";
            snap.pinnedQuestIds = new ArrayList<>(progress.pinnedQuests.getOrDefault(player.getUuidAsString(), List.of()));
        }

        snap.dailyEnabled = cfg.daily.enabled;
        snap.dailyDay = progress.dailyDay;
        snap.dailyStreak = progress.dailyStreak;
        snap.dailySweepClaimed = progress.dailySweepClaimed;
        snap.dailySweepBonus = cfg.daily.sweepBonusChunks;
        ServerWorld overworld = server == null ? null : server.getWorld(World.OVERWORLD);
        if (overworld != null) {
            long timeOfDay = overworld.getTimeOfDay();
            snap.ticksUntilNextDay = TICKS_PER_DAY - (timeOfDay % TICKS_PER_DAY);
        }

        // Chapters with live done/total counts
        Map<String, OdysseySnapshot.ChapterEntry> chapterMap = new HashMap<>();
        List<Chapter> sortedChapters = new ArrayList<>(cfg.chapters);
        sortedChapters.sort(Comparator.comparingInt(c -> c.order));
        for (Chapter ch : sortedChapters) {
            OdysseySnapshot.ChapterEntry ce = new OdysseySnapshot.ChapterEntry();
            ce.id = ch.id;
            ce.title = ch.displayName();
            ce.titleKey = ch.titleKey;
            ce.iconItem = ch.iconItem;
            ce.order = ch.order;
            ce.bonusChunks = ch.bonusChunks;
            ce.accentColor = ch.accentColor;
            ce.completed = progress.completedChapters.contains(ch.id);
            snap.chapters.add(ce);
            chapterMap.put(ch.id, ce);
        }

        for (Quest q : cfg.quests) {
            OdysseySnapshot.QuestEntry qe = toQuestDto(q, false);
            snap.mainQuests.add(qe);
            OdysseySnapshot.ChapterEntry ce = chapterMap.get(q.chapterId);
            if (ce != null) {
                ce.totalCount++;
                if (qe.completed) ce.doneCount++;
            }
        }

        for (String id : progress.dailyQuestIds) {
            dailyQuestById(id).ifPresent(q -> snap.dailyQuests.add(toQuestDto(q, true)));
        }

        for (Map.Entry<String, Integer> entry : cfg.advancements.specialRewards.entrySet()) {
            OdysseySnapshot.AdvancementEntryDto dto = new OdysseySnapshot.AdvancementEntryDto();
            dto.id = entry.getKey();
            dto.rewardChunks = entry.getValue();
            dto.rewarded = progress.rewardedAdvancements.contains(entry.getKey());
            dto.title = resolveAdvancementTitle(entry.getKey());
            Identifier parsed = Identifier.tryParse(entry.getKey());
            if (parsed != null) {
                dto.titleKey = "advancements." + parsed.getPath().replace('/', '.') + ".title";
            }
            snap.advancements.add(dto);
        }

        // Open + frontier chunk map entries (with biome scout info)
        Set<String> frontierKeys = new HashSet<>();
        int[] dirs = {-1, 0, 1};
        for (String key : progress.openChunks) {
            int[] c = WorldProgress.parseChunkKey(key);
            snap.openChunks.add(toChunkDto(progress, c[0], c[1], true));
            for (int dx : dirs) {
                for (int dz : dirs) {
                    if (Math.abs(dx) + Math.abs(dz) != 1) continue;
                    int nx = c[0] + dx;
                    int nz = c[1] + dz;
                    if (!progress.isChunkOpen(nx, nz)) {
                        String fk = WorldProgress.chunkKey(nx, nz);
                        if (frontierKeys.add(fk)) {
                            snap.frontierChunks.add(toChunkDto(progress, nx, nz, false));
                        }
                    }
                }
            }
        }

        return snap;
    }

    private OdysseySnapshot.QuestEntry toQuestDto(Quest q, boolean daily) {
        OdysseySnapshot.QuestEntry qe = new OdysseySnapshot.QuestEntry();
        qe.id = q.id;
        qe.chapterId = daily ? "daily" : q.chapterId;
        qe.type = q.type == null ? "COLLECT_ITEM" : q.type.name();
        qe.title = q.displayName();
        qe.titleKey = q.resolvedTitleKey();
        qe.iconItem = q.resolvedIconItem();
        qe.amount = Math.max(1, q.amount);
        qe.daily = daily;
        qe.completed = daily ? isDailyCompleted(q) : isCompleted(q);
        qe.progress = qe.completed ? qe.amount : (daily ? dailyProgressFor(q) : progressFor(q));
        qe.rewardChunks = q.rewardChunksOrDefault(daily ? configManager.getConfig().daily.rewardChunks : configManager.getConfig().chunksPerQuest);
        return qe;
    }

    private OdysseySnapshot.ChunkEntry toChunkDto(WorldProgress progress, int x, int z, boolean open) {
        OdysseySnapshot.ChunkEntry ce = new OdysseySnapshot.ChunkEntry();
        ce.x = x;
        ce.z = z;
        ce.open = open;
        ChunkScout scout = progress.scoutCache.get(WorldProgress.chunkKey(x, z));
        if (scout != null) {
            ce.biomeId = scout.biomeId;
            ce.surfaceY = scout.surfaceY;
            ce.hasWater = scout.hasWater;
            ce.hasLava = scout.hasLava;
            ce.hasBlockEntity = scout.hasBlockEntity;
        }
        return ce;
    }

    private String resolveAdvancementTitle(String id) {
        if (server != null) {
            AdvancementEntry adv = server.getAdvancementLoader().get(Identifier.tryParse(id));
            if (adv != null && adv.value().display().isPresent()) {
                return Advancement.getNameFromIdentity(adv).getString();
            }
        }
        int slash = id.indexOf('/');
        String raw = slash >= 0 ? id.substring(slash + 1) : id;
        return raw.replace('_', ' ');
    }

    public String statusText() {
        WorldProgress p = storageManager.getProgress();
        if (p.challengeCompleted) {
            return "&6&l* Onechunk Odyssey Complete *\n&fThe Ender Dragon is down.\n&aThe whole world is open.";
        }
        int dailyDone = (int) p.dailyQuestIds.stream().filter(p.completedDailyQuests::contains).count();
        return "&b&l* Onechunk Odyssey *\n"
                + "&7Open chunks: &a" + p.unlockedChunks + "  &7Ready: &b" + p.pendingChunks + "\n"
                + "&7Main quests: &e" + p.completedQuests.size() + "&7/&e" + configManager.getConfig().quests.size()
                + "  &7Chapters: &d" + p.completedChapters.size() + "&7/&d" + configManager.getConfig().chapters.size() + "\n"
                + "&7Daily: &6" + dailyDone + "&7/&6" + p.dailyQuestIds.size() + "  &7Streak: &e" + p.dailyStreak + "d\n"
                + "&7Press &e[J] &7to open the full Quest Journal & Map.";
    }

    public String compactQuestText() {
        WorldProgress p = storageManager.getProgress();
        if (p.challengeCompleted) {
            return configManager.getConfig().messages.questlineCompleted;
        }
        List<Quest> incomplete = incompleteQuests();
        if (incomplete.isEmpty()) {
            return configManager.getConfig().messages.allQuestsCompleted;
        }
        StringBuilder sb = new StringBuilder("&b&l* Active Quests * &7(" + incomplete.size() + " left)");
        int shown = Math.min(5, incomplete.size());
        for (int i = 0; i < shown; i++) {
            Quest q = incomplete.get(i);
            sb.append("\n&7- &f").append(q.displayName())
                    .append(" &7(&a").append(progressFor(q)).append("&7/&a").append(Math.max(1, q.amount)).append("&7) &b+")
                    .append(q.rewardChunksOrDefault(configManager.getConfig().chunksPerQuest));
        }
        if (incomplete.size() > shown) {
            sb.append("\n&8...and ").append(incomplete.size() - shown).append(" more in the Journal (J)");
        }
        return sb.toString();
    }

    public String dailyText() {
        if (!configManager.getConfig().daily.enabled) {
            return "&8Daily quests are disabled.";
        }
        WorldProgress p = storageManager.getProgress();
        if (p.dailyQuestIds.isEmpty()) {
            return "&e&l* Daily Quests *\n&7Fresh goals arrive with the next day.";
        }
        int done = 0;
        StringBuilder sb = new StringBuilder("&e&l* Daily Quests * &8Day ").append(p.dailyDay)
                .append(" &7| Streak: &e").append(p.dailyStreak).append("d");
        for (String id : p.dailyQuestIds) {
            Optional<Quest> opt = dailyQuestById(id);
            if (opt.isEmpty()) continue;
            Quest q = opt.get();
            boolean completed = isDailyCompleted(q);
            if (completed) done++;
            sb.append("\n").append(completed ? "&a[✓] " : "&7[ ] ")
                    .append("&f").append(q.displayName())
                    .append(" &7(").append(completed ? "&a" : "&e")
                    .append(completed ? q.amount : dailyProgressFor(q)).append("&7/")
                    .append(Math.max(1, q.amount)).append("&7)");
        }
        if (done >= p.dailyQuestIds.size()) {
            sb.append("\n&aAll daily goals done! Daily Sweep bonus claimed.");
        } else {
            sb.append("\n&7Sweep bonus: &6+").append(configManager.getConfig().daily.sweepBonusChunks).append(" chunks &7for completing all!");
        }
        return sb.toString();
    }

    private void increment(ServerPlayerEntity player, Quest quest, int amount) {
        setProgress(player, quest, progressFor(quest) + amount);
    }

    private void incrementDaily(ServerPlayerEntity player, Quest quest, int amount) {
        setDailyProgress(player, quest, dailyProgressFor(quest) + amount);
    }

    private void trackInventoryGain(ServerPlayerEntity player, Quest quest) {
        int current = countMatchingItems(player, quest);
        Map<String, Integer> snaps = inventorySnapshots.computeIfAbsent(player.getUuid(), u -> new HashMap<>());
        int bestSeen = Math.max(snaps.getOrDefault(quest.id, 0), progressFor(quest));
        if (current > bestSeen) {
            snaps.put(quest.id, current);
            setProgress(player, quest, current);
        } else if (!snaps.containsKey(quest.id)) {
            snaps.put(quest.id, bestSeen);
        }
    }

    private void trackDailyInventoryGain(ServerPlayerEntity player, Quest quest) {
        int current = countMatchingItems(player, quest);
        String key = "daily:" + quest.id;
        Map<String, Integer> snaps = inventorySnapshots.computeIfAbsent(player.getUuid(), u -> new HashMap<>());
        Integer prev = snaps.get(key);
        if (prev == null) {
            snaps.put(key, current);
            return;
        }
        if (current > prev) {
            snaps.put(key, current);
            setDailyProgress(player, quest, dailyProgressFor(quest) + (current - prev));
        }
    }

    private void setProgress(ServerPlayerEntity player, Quest quest, int value) {
        if (quest == null || isCompleted(quest)) return;
        int normalized = Math.max(0, Math.min(value, quest.amount));
        int previous = progressFor(quest);
        if (normalized == previous && normalized < quest.amount) return;

        storageManager.getProgress().questProgress.put(quest.id, normalized);
        if (player != null) {
            messageManager.actionBar(player, messageManager.formatProgress(quest, normalized));
            if (normalized < quest.amount && shouldPingProgress(previous, normalized, quest.amount)) {
                messageManager.questProgress(player);
            }
        }
        if (normalized >= quest.amount) {
            completeQuest(player, quest);
        } else {
            storageManager.save(server);
            syncAll();
        }
    }

    private void setDailyProgress(ServerPlayerEntity player, Quest quest, int value) {
        if (quest == null || isDailyCompleted(quest)) return;
        int normalized = Math.max(0, Math.min(value, quest.amount));
        int previous = dailyProgressFor(quest);
        if (normalized == previous && normalized < quest.amount) return;

        storageManager.getProgress().dailyQuestProgress.put(quest.id, normalized);
        if (player != null) {
            messageManager.actionBar(player, messageManager.formatProgress(quest, normalized));
            if (normalized < quest.amount && shouldPingProgress(previous, normalized, quest.amount)) {
                messageManager.questProgress(player);
            }
        }
        if (normalized >= quest.amount) {
            completeDailyQuest(player, quest);
        } else {
            storageManager.save(server);
            syncAll();
        }
    }

    private void completeQuest(ServerPlayerEntity player, Quest quest) {
        if (quest == null || isCompleted(quest)) return;
        int reward = quest.rewardChunksOrDefault(configManager.getConfig().chunksPerQuest);
        WorldProgress progress = storageManager.getProgress();
        progress.completedQuests.add(quest.id);
        progress.questProgress.put(quest.id, quest.amount);
        if (reward > 0) {
            addPendingChunks(reward);
        }
        messageManager.questCompleted(server, player, quest, reward);
        if (player != null && reward > 0) {
            grantExpansionItems(player, reward);
            messageManager.chunksAdded(player, reward, quest.displayName());
        }

        checkChapterCompletion(player, quest.chapterId);
        if (DRAGON_ADVANCEMENT_ID.equals(quest.advancement)) {
            onDragonDefeated(player);
        }
        storageManager.save(server);
        syncAll();

        if (player != null) {
            scanInventory(player);
        }
    }

    private void checkChapterCompletion(ServerPlayerEntity player, String chapterId) {
        if (chapterId == null || chapterId.isBlank()) return;
        WorldProgress progress = storageManager.getProgress();
        if (progress.completedChapters.contains(chapterId)) return;

        List<Quest> chapterQuests = configManager.getConfig().quests.stream()
                .filter(q -> chapterId.equals(q.chapterId))
                .toList();
        if (chapterQuests.isEmpty()) return;
        if (chapterQuests.stream().anyMatch(q -> !progress.completedQuests.contains(q.id))) return;

        Chapter chapter = configManager.getConfig().chapters.stream()
                .filter(c -> chapterId.equals(c.id))
                .findFirst().orElse(null);
        progress.completedChapters.add(chapterId);
        if (chapter != null) {
            int bonus = Math.max(0, chapter.bonusChunks);
            if (bonus > 0) {
                addPendingChunks(bonus);
                if (player != null) {
                    grantExpansionItems(player, bonus);
                }
            }
            messageManager.chapterCompleted(server, chapter, bonus);
        }
    }

    private void completeDailyQuest(ServerPlayerEntity player, Quest quest) {
        if (quest == null || isDailyCompleted(quest)) return;
        int reward = Math.max(1, quest.rewardChunksOrDefault(configManager.getConfig().daily.rewardChunks));
        WorldProgress progress = storageManager.getProgress();
        progress.completedDailyQuests.add(quest.id);
        progress.dailyQuestProgress.put(quest.id, quest.amount);
        addPendingChunks(reward);

        messageManager.dailyCompleted(server, player, quest, reward);
        if (player != null) {
            grantExpansionItems(player, reward);
        }

        // Daily Sweep bonus + Streak!
        boolean allDone = !progress.dailyQuestIds.isEmpty()
                && progress.dailyQuestIds.stream().allMatch(progress.completedDailyQuests::contains);
        if (allDone && !progress.dailySweepClaimed) {
            progress.dailySweepClaimed = true;
            if (progress.lastSweepDay == progress.dailyDay - 1) {
                progress.dailyStreak += 1;
            } else {
                progress.dailyStreak = 1;
            }
            progress.lastSweepDay = progress.dailyDay;
            int bonus = Math.max(0, configManager.getConfig().daily.sweepBonusChunks);
            if (bonus > 0) {
                addPendingChunks(bonus);
                if (player != null) {
                    grantExpansionItems(player, bonus);
                }
            }
            messageManager.dailySweep(server, progress.dailyStreak, bonus);
        }

        storageManager.save(server);
        syncAll();
    }

    private void onDragonDefeated(ServerPlayerEntity killer) {
        WorldProgress progress = storageManager.getProgress();
        if (progress.dragonDefeated) return;
        progress.dragonDefeated = true;
        if (killer != null) {
            grantWorldCore(killer);
        }
        messageManager.dragonDefeated(server, killer);
        storageManager.save(server);
        syncAll();
    }

    public void grantWorldCore(ServerPlayerEntity player) {
        if (player == null) return;
        ItemStack stack = new ItemStack(ModItems.WORLD_CORE, 1);
        if (!player.giveItemStack(stack)) {
            player.dropItem(stack, false);
        }
    }

    public boolean unbindWorld(ServerPlayerEntity player) {
        WorldProgress progress = storageManager.getProgress();
        if (progress.challengeCompleted) {
            if (player != null) {
                player.sendMessage(net.minecraft.text.Text.translatable("item.onechunk.world_core.already_open")
                        .formatted(net.minecraft.util.Formatting.GREEN), true);
            }
            return false;
        }
        completeChallenge();
        return true;
    }

    private void completeChallenge() {
        WorldProgress progress = storageManager.getProgress();
        if (progress.challengeCompleted || progress.questlineRewardClaimed) return;
        progress.questlineRewardClaimed = true;
        progress.challengeCompleted = true;
        progress.pendingChunks = 0;
        voidChunkManager.materializeAllSnapshots(server);
        borderManager.apply(server, progress);
        messageManager.questlineCompleted(server);
        storageManager.save(server);
        syncAll();
    }

    private void addPendingChunks(int amount) {
        WorldProgress progress = storageManager.getProgress();
        progress.pendingChunks = Math.max(0, progress.pendingChunks + amount);
    }

    private void grantExpansionItems(ServerPlayerEntity player, int amount) {
        if (player == null || amount <= 0) return;
        int remaining = amount;
        while (remaining > 0) {
            int size = Math.min(64, remaining);
            ItemStack stack = new ItemStack(ModItems.CHUNK_EXPANDER, size);
            if (!player.giveItemStack(stack)) {
                player.dropItem(stack, false);
            }
            remaining -= size;
        }
    }

    private int[] selectedClosedOverworldChunk(ServerPlayerEntity player, WorldProgress progress) {
        Vec3d start = player.getCameraPosVec(1.0F);
        Vec3d look = player.getRotationVec(1.0F);
        double horiz = Math.sqrt(look.x * look.x + look.z * look.z);
        if (horiz < 0.05D) return null;

        boolean inNether = player.getWorld().getRegistryKey() == World.NETHER;
        double dx = look.x / horiz;
        double dz = look.z / horiz;
        int prevX = ChunkSectionPos.getSectionCoord(start.x);
        int prevZ = ChunkSectionPos.getSectionCoord(start.z);

        for (double dist = 0.0D; dist <= EXPAND_RAY_DISTANCE; dist += EXPAND_RAY_STEP) {
            int cx = ChunkSectionPos.getSectionCoord(start.x + dx * dist);
            int cz = ChunkSectionPos.getSectionCoord(start.z + dz * dist);
            if (cx == prevX && cz == prevZ) continue;
            prevX = cx;
            prevZ = cz;
            int[] ow = inNether ? progress.overworldChunkForNetherChunk(cx, cz) : new int[]{cx, cz};
            if (progress.canOpenChunk(ow[0], ow[1])) {
                return ow;
            }
        }
        return null;
    }

    private int[] nextChunkInDirection(WorldProgress progress, String direction) {
        return switch (direction.toLowerCase()) {
            case "north" -> edgeCandidate(progress, 0, -1);
            case "south" -> edgeCandidate(progress, 0, 1);
            case "west" -> edgeCandidate(progress, -1, 0);
            case "east" -> edgeCandidate(progress, 1, 0);
            default -> null;
        };
    }

    private int[] edgeCandidate(WorldProgress progress, int dx, int dz) {
        int[] best = null;
        long bestScore = Long.MAX_VALUE;
        for (String key : progress.openChunks) {
            int[] c = WorldProgress.parseChunkKey(key);
            int nx = c[0] + dx;
            int nz = c[1] + dz;
            if (progress.isChunkOpen(nx, nz)) continue;
            long dist = Math.abs(nx - progress.centerChunkX) + Math.abs(nz - progress.centerChunkZ);
            long forward = dx != 0 ? Math.abs(nx - progress.centerChunkX) : Math.abs(nz - progress.centerChunkZ);
            long score = forward * 1000L + dist;
            if (score < bestScore) {
                bestScore = score;
                best = new int[]{nx, nz};
            }
        }
        return best;
    }

    private boolean shouldPingProgress(int previous, int current, int amount) {
        int norm = Math.max(1, amount);
        if (current <= previous) return false;
        if (current == 1) return true;
        int step = Math.max(1, norm / 4);
        return current / step > previous / step;
    }

    private boolean shouldRewardAdvancement(AdvancementEntry adv, PlayerAdvancementTracker tracker) {
        String ns = adv.id().getNamespace();
        String path = adv.id().getPath();
        String id = adv.id().toString();
        return tracker.getProgress(adv).isDone()
                && "minecraft".equals(ns)
                && !path.startsWith("recipes/")
                && !path.endsWith("/root")
                && adv.value().display().isPresent()
                && (DRAGON_ADVANCEMENT_ID.equals(id) || configManager.getConfig().advancements.specialRewards.containsKey(id));
    }

    private List<Quest> incompleteQuests() {
        List<Quest> list = new ArrayList<>();
        for (Quest q : configManager.getConfig().quests) {
            if (!isCompleted(q)) list.add(q);
        }
        return list;
    }

    private List<Quest> incompleteQuestsOfType(QuestType... types) {
        List<QuestType> wanted = List.of(types);
        return incompleteQuests().stream().filter(q -> wanted.contains(q.type)).toList();
    }

    private List<Quest> activeDailyQuests() {
        WorldProgress p = storageManager.getProgress();
        List<Quest> list = new ArrayList<>();
        for (String id : p.dailyQuestIds) {
            dailyQuestById(id).filter(q -> !isDailyCompleted(q)).ifPresent(list::add);
        }
        return list;
    }

    private List<Quest> activeDailyQuestsOfType(QuestType... types) {
        if (!configManager.getConfig().daily.enabled) return List.of();
        List<QuestType> wanted = List.of(types);
        return activeDailyQuests().stream().filter(q -> wanted.contains(q.type)).toList();
    }

    private boolean isCompleted(Quest q) {
        return q == null || q.id == null || storageManager.getProgress().completedQuests.contains(q.id);
    }

    private boolean isDailyCompleted(Quest q) {
        return q == null || q.id == null || storageManager.getProgress().completedDailyQuests.contains(q.id);
    }

    private int progressFor(Quest q) {
        if (q == null || q.id == null) return 0;
        return Math.min(storageManager.getProgress().questProgress.getOrDefault(q.id, 0), Math.max(1, q.amount));
    }

    private int dailyProgressFor(Quest q) {
        if (q == null || q.id == null) return 0;
        return Math.min(storageManager.getProgress().dailyQuestProgress.getOrDefault(q.id, 0), Math.max(1, q.amount));
    }

    private Optional<Quest> dailyQuestById(String questId) {
        if (questId == null || questId.isBlank()) return Optional.empty();
        return configManager.getConfig().daily.quests.stream().filter(q -> questId.equals(q.id)).findFirst();
    }

    private void rollDailyQuests(long day) {
        rollDailyQuests(day, day);
    }

    private void rollDailyQuests(long day, long seedDay) {
        WorldProgress progress = storageManager.getProgress();
        boolean netherUnlocked = progress.completedQuests.contains("visit_nether")
                || progress.completedChapters.contains("deep_earth")
                || progress.openChunkCount() >= 15;
        List<Quest> pool = new ArrayList<>(configManager.getConfig().daily.quests);
        pool.removeIf(q -> q.id == null || q.id.isBlank());
        if (!netherUnlocked) {
            pool.removeIf(QuestManager::isNetherDaily);
        }
        long seed = seedDay * 341873128712L
                + progress.centerChunkX * 132897987541L
                + progress.centerChunkZ * 42317861L;
        Collections.shuffle(pool, new Random(seed));

        int count = Math.min(Math.max(1, configManager.getConfig().daily.questsPerDay), pool.size());
        progress.dailyDay = day;
        progress.dailySweepClaimed = false;
        progress.dailyQuestIds = new ArrayList<>();
        progress.dailyQuestProgress = new HashMap<>();
        progress.completedDailyQuests = new HashSet<>();
        for (int i = 0; i < count; i++) {
            progress.dailyQuestIds.add(pool.get(i).id);
        }
        clearDailyInventorySnapshots();
    }

    private static boolean isNetherDaily(Quest q) {
        String s = (q.id + " " + q.item + " " + q.entity).toLowerCase();
        return s.contains("nether") || s.contains("quartz") || s.contains("glowstone")
                || s.contains("blackstone") || s.contains("basalt") || s.contains("crying_obsidian")
                || s.contains("magma") || s.contains("blaze") || s.contains("ghast");
    }

    private void clearDailyInventorySnapshots() {
        for (Map<String, Integer> map : inventorySnapshots.values()) {
            map.keySet().removeIf(k -> k.startsWith("daily:"));
        }
    }

    private void migrateLinearProgress() {
        WorldProgress progress = storageManager.getProgress();
        progress.normalize();
        if (!progress.completedQuests.isEmpty() || !progress.questProgress.isEmpty()) {
            return;
        }
        List<Quest> quests = configManager.getConfig().quests;
        int idx = Math.max(0, Math.min(progress.currentQuestIndex, quests.size()));
        for (int i = 0; i < idx; i++) {
            Quest q = quests.get(i);
            progress.completedQuests.add(q.id);
            progress.questProgress.put(q.id, q.amount);
        }
        if (idx < quests.size() && progress.currentQuestProgress > 0) {
            Quest q = quests.get(idx);
            progress.questProgress.put(q.id, Math.min(progress.currentQuestProgress, q.amount));
        }
    }

    private int countMatchingItems(ServerPlayerEntity player, Quest quest) {
        int total = 0;
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            if (matchesItem(quest, stack)) total += stack.getCount();
        }
        return total;
    }

    private boolean matchesItem(Quest quest, ItemStack stack) {
        if (quest.itemTag != null && !quest.itemTag.isBlank()) {
            Identifier tagId = Identifier.tryParse(quest.itemTag);
            if (tagId != null && stack.isIn(TagKey.of(RegistryKeys.ITEM, tagId))) return true;
        }
        if (quest.item != null && !quest.item.isBlank()) {
            Identifier itemId = Identifier.tryParse(quest.item);
            if (itemId != null && Registries.ITEM.containsId(itemId)) {
                Item target = Registries.ITEM.get(itemId);
                return stack.isOf(target);
            }
        }
        return false;
    }

    private boolean matchesBlock(Quest quest, BlockState state) {
        if (quest.blockTag != null && !quest.blockTag.isBlank()) {
            Identifier tagId = Identifier.tryParse(quest.blockTag);
            if (tagId != null && state.isIn(TagKey.of(RegistryKeys.BLOCK, tagId))) return true;
        }
        if (quest.block != null && !quest.block.isBlank()) {
            Identifier blockId = Identifier.tryParse(quest.block);
            if (blockId != null && Registries.BLOCK.containsId(blockId)) {
                Block target = Registries.BLOCK.get(blockId);
                return state.isOf(target);
            }
        }
        return false;
    }

    private boolean matchesEntity(Quest quest, EntityType<?> entityType) {
        if (quest.entity == null || quest.entity.isBlank()) return false;
        Identifier id = Identifier.tryParse(quest.entity);
        return id != null && Registries.ENTITY_TYPE.containsId(id) && Registries.ENTITY_TYPE.get(id).equals(entityType);
    }

    private boolean matchesBiome(Quest quest, RegistryEntry<Biome> entry, String biomeId) {
        if (quest.biomeTag != null && !quest.biomeTag.isBlank()) {
            Identifier tagId = Identifier.tryParse(quest.biomeTag);
            if (tagId != null && entry.isIn(TagKey.of(RegistryKeys.BIOME, tagId))) return true;
        }
        return quest.biome != null && !quest.biome.isBlank() && quest.biome.equals(biomeId);
    }
}
