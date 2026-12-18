package com.onechunk.quest;

import com.onechunk.border.BorderManager;
import com.onechunk.chunk.VoidChunkManager;
import com.onechunk.config.ConfigManager;
import com.onechunk.item.ModItems;
import com.onechunk.message.MessageManager;
import com.onechunk.network.OdysseyNetworking;
import com.onechunk.network.OdysseySnapshot;
import com.onechunk.permission.PermissionUtil;
import com.onechunk.progress.ChunkScout;
import com.onechunk.progress.WorldProgress;
import com.onechunk.storage.StorageManager;
import com.onechunk.util.ChunkMath;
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
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class QuestManager {
    private static final long TICKS_PER_DAY = 24000L;
    private static final int MAX_PINS = 3;
    private static final int MAX_PENDING_CHUNKS = 100_000;
    private static final long WORLD_CORE_CONFIRM_MS = 10_000L;
    private static final long SAVE_INTERVAL_MS = 5_000L;
    private static final String DRAGON_ADVANCEMENT_ID = "minecraft:end/kill_dragon";

    public enum ExpandStatus { OPENED, NO_PENDING, NO_TARGET, DISABLED, COMPLETED, WRONG_DIMENSION }
    public record ExpandResult(ExpandStatus status, int opened) {}

    private final ConfigManager configManager;
    private final StorageManager storageManager;
    private final BorderManager borderManager;
    private final VoidChunkManager voidChunkManager;
    private final MessageManager messageManager;
    private final Map<UUID, Map<String, Integer>> inventorySnapshots = new HashMap<>();
    private final Map<UUID, Long> worldCoreConfirmTimes = new HashMap<>();

    private MinecraftServer server;
    private boolean dirtySave;
    private boolean dirtySync;
    private long lastSaveMs;

    public QuestManager(ConfigManager configManager, StorageManager storageManager, BorderManager borderManager, VoidChunkManager voidChunkManager, MessageManager messageManager) {
        this.configManager = configManager;
        this.storageManager = storageManager;
        this.borderManager = borderManager;
        this.voidChunkManager = voidChunkManager;
        this.messageManager = messageManager;
    }

    public void initialize(MinecraftServer server, boolean clearSnapshots) {
        this.server = server;
        if (clearSnapshots) {
            inventorySnapshots.clear();
            worldCoreConfirmTimes.clear();
        }
        migrateLinearProgress();
        voidChunkManager.ensureScoutForFrontier(server);
        dirtySave = false;
        dirtySync = false;
        lastSaveMs = System.currentTimeMillis();
    }

    public void clearServer() {
        this.server = null;
        inventorySnapshots.clear();
        worldCoreConfirmTimes.clear();
        dirtySave = false;
        dirtySync = false;
    }

    public void onPlayerDisconnect(UUID uuid) {
        if (uuid == null) return;
        inventorySnapshots.remove(uuid);
        worldCoreConfirmTimes.remove(uuid);
    }

    public void flushDirty(MinecraftServer targetServer, boolean force) {
        if (targetServer == null || storageManager.isLoadFailed()) return;
        if (dirtySync) {
            dirtySync = false;
            syncAll();
        }
        if (dirtySave && (force || System.currentTimeMillis() - lastSaveMs >= SAVE_INTERVAL_MS)) {
            dirtySave = false;
            lastSaveMs = System.currentTimeMillis();
            storageManager.save(targetServer);
        }
    }

    private boolean isActiveChallenge() {
        WorldProgress p = storageManager.getProgress();
        return configManager.getConfig().enabled && p.initialized && !p.challengeCompleted && !storageManager.isLoadFailed();
    }

    public void onBlockMined(ServerPlayerEntity player, BlockState state) {
        if (!isActiveChallenge()) return;

        for (Quest q : incompleteQuestsOfType(QuestType.MINE_BLOCK)) {
            if (matchesBlock(q, state)) increment(player, q, 1);
        }
        for (Quest q : activeDailyQuestsOfType(QuestType.MINE_BLOCK)) {
            if (matchesBlock(q, state)) incrementDaily(player, q, 1);
        }
    }

    public void onMobKilled(ServerPlayerEntity player, EntityType<?> entityType) {
        if (!isActiveChallenge()) return;

        for (Quest q : incompleteQuestsOfType(QuestType.KILL_MOB)) {
            if (matchesEntity(q, entityType)) increment(player, q, 1);
        }
        for (Quest q : activeDailyQuestsOfType(QuestType.KILL_MOB)) {
            if (matchesEntity(q, entityType)) incrementDaily(player, q, 1);
        }
    }

    public void scanInventory(ServerPlayerEntity player) {
        if (!isActiveChallenge()) return;

        for (Quest q : incompleteQuestsOfType(QuestType.COLLECT_ITEM, QuestType.CRAFT_ITEM)) {
            trackInventoryGain(player, q);
        }
        for (Quest q : activeDailyQuestsOfType(QuestType.COLLECT_ITEM, QuestType.CRAFT_ITEM)) {
            trackDailyInventoryGain(player, q);
        }
    }

    public void scanBiomes(ServerPlayerEntity player) {
        if (!isActiveChallenge() || player == null) return;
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
        if (!isActiveChallenge() || server == null) return;
        initializeAdvancementBaseline(player);

        PlayerAdvancementTracker tracker = player.getAdvancementTracker();
        WorldProgress progress = storageManager.getProgress();
        boolean changed = false;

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

        // Only probe target advancement IDs instead of iterating all ~1,100+ server advancements every second
        int rewarded = 0;
        Set<String> candidates = new HashSet<>(configManager.getConfig().advancements.specialRewards.keySet());
        candidates.add(DRAGON_ADVANCEMENT_ID);
        for (String id : candidates) {
            if (progress.rewardedAdvancements.contains(id)) continue;
            Identifier parsed = Identifier.tryParse(id);
            if (parsed == null) continue;
            AdvancementEntry adv = server.getAdvancementLoader().get(parsed);
            if (adv == null || !shouldRewardAdvancement(adv, tracker)) continue;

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
                messageManager.chunksAdded(player, reward, Advancement.getNameFromIdentity(adv));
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
        if (progress.advancementBaselineInitialized || server == null || player == null) return;

        PlayerAdvancementTracker tracker = player.getAdvancementTracker();
        Set<String> candidates = new HashSet<>(configManager.getConfig().advancements.specialRewards.keySet());
        candidates.add(DRAGON_ADVANCEMENT_ID);
        for (String id : candidates) {
            Identifier parsed = Identifier.tryParse(id);
            if (parsed == null) continue;
            AdvancementEntry adv = server.getAdvancementLoader().get(parsed);
            if (adv != null && shouldRewardAdvancement(adv, tracker)) {
                progress.rewardedAdvancements.add(id);
            }
        }
        progress.advancementBaselineInitialized = true;
        storageManager.save(server);
    }

    public void tickDaily(MinecraftServer server) {
        if (server == null || !isActiveChallenge() || !configManager.getConfig().daily.enabled) return;
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        if (overworld == null) return;

        WorldProgress progress = storageManager.getProgress();
        long day = Math.max(0L, overworld.getTimeOfDay() / TICKS_PER_DAY);
        // Only advance forward so /time set 0 cannot trigger a free daily reroll
        boolean needsInitialRoll = progress.dailyDay < 0L || (progress.dailyQuestIds.isEmpty() && !filteredDailyPool(progress).isEmpty());
        if (!needsInitialRoll && day <= progress.dailyDay) return;

        boolean announce = progress.dailyDay >= 0L && !server.getPlayerManager().getPlayerList().isEmpty();
        if (rollDailyQuests(day, day, false)) {
            storageManager.save(server);
            if (announce) {
                messageManager.dailyStarted(server);
            }
            syncAll();
        }
    }

    public void rerollDailyNow() {
        if (server == null || !isActiveChallenge()) return;
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        long day = overworld == null ? 0L : Math.max(0L, overworld.getTimeOfDay() / TICKS_PER_DAY);
        long seedOffset = System.currentTimeMillis() & 0xFFFFL;
        if (rollDailyQuests(Math.max(day, storageManager.getProgress().dailyDay), day + seedOffset, true)) {
            storageManager.save(server);
            messageManager.dailyStarted(server);
            syncAll();
        }
    }

    public void completeCurrentQuest() {
        completeCurrentQuest(null);
    }

    public void completeCurrentQuest(ServerPlayerEntity player) {
        if (!isActiveChallenge()) return;
        incompleteQuests().stream().findFirst().ifPresent(q -> completeQuest(player, q));
    }

    public void addChunks(int amount) {
        if (amount <= 0) return;
        addPendingChunks(amount);
        storageManager.save(server);
        syncAll();
    }

    public void addChunks(ServerPlayerEntity player, int amount) {
        if (amount <= 0) return;
        addPendingChunks(amount);
        grantExpansionItems(player, amount);
        storageManager.save(server);
        syncAll();
    }

    private ExpandStatus checkExpandReady(ServerPlayerEntity player) {
        WorldProgress progress = storageManager.getProgress();
        if (!configManager.getConfig().enabled || server == null || !progress.initialized || storageManager.isLoadFailed()) {
            return ExpandStatus.DISABLED;
        }
        if (progress.challengeCompleted) {
            return ExpandStatus.COMPLETED;
        }
        if (player != null) {
            var dim = player.getWorld().getRegistryKey();
            if (dim != World.OVERWORLD && dim != World.NETHER) {
                return ExpandStatus.WRONG_DIMENSION;
            }
        }
        progress.initializeChunkBoundsFromCenter();
        if (progress.pendingChunks <= 0) {
            return ExpandStatus.NO_PENDING;
        }
        return ExpandStatus.OPENED;
    }

    public ExpandResult expand(ServerPlayerEntity player, String direction, int amount) {
        ExpandStatus ready = checkExpandReady(player);
        if (ready != ExpandStatus.OPENED) {
            return new ExpandResult(ready, 0);
        }
        WorldProgress progress = storageManager.getProgress();
        int spend = Math.min(Math.max(1, amount), progress.pendingChunks);
        int opened = 0;
        for (int i = 0; i < spend; i++) {
            int[] next = nextChunkInDirection(progress, direction);
            if (next == null) break;
            progress.openChunk(next[0], next[1]);
            voidChunkManager.materialize(server, next[0], next[1]);
            opened++;
        }
        if (opened <= 0) {
            return new ExpandResult(ExpandStatus.NO_TARGET, 0);
        }

        progress.pendingChunks = Math.max(0, progress.pendingChunks - opened);
        progress.unlockedChunks = progress.openChunkCount();
        if (player != null && !player.isCreative()) {
            consumeExpanderItems(player, opened);
        }
        voidChunkManager.ensureScoutForFrontier(server);
        borderManager.apply(server, progress);
        storageManager.save(server);
        syncAll();
        return new ExpandResult(ExpandStatus.OPENED, opened);
    }

    public boolean expandChunkFromMap(ServerPlayerEntity player, int owChunkX, int owChunkZ) {
        ExpandStatus ready = checkExpandReady(player);
        if (ready != ExpandStatus.OPENED) {
            if (ready == ExpandStatus.NO_PENDING) messageManager.noPendingChunks(player);
            else if (ready == ExpandStatus.WRONG_DIMENSION) messageManager.chunkOpenDimensionBlocked(player);
            return false;
        }
        WorldProgress progress = storageManager.getProgress();
        if (!progress.canOpenChunk(owChunkX, owChunkZ)) {
            messageManager.chunkOpenFailed(player);
            return false;
        }

        openOverworldChunk(player, owChunkX, owChunkZ, !player.isCreative());
        return true;
    }

    public boolean expandLookedChunk(ServerPlayerEntity player) {
        ExpandStatus ready = checkExpandReady(player);
        if (ready != ExpandStatus.OPENED) {
            if (ready == ExpandStatus.NO_PENDING) messageManager.noPendingChunks(player);
            else if (ready == ExpandStatus.WRONG_DIMENSION) messageManager.chunkOpenDimensionBlocked(player);
            return false;
        }
        WorldProgress progress = storageManager.getProgress();
        int[] target = selectedClosedOverworldChunk(player, progress);
        if (target == null) {
            messageManager.chunkOpenFailed(player);
            return false;
        }

        // Hand-held ChunkExpanderItem decrements its own stack in ChunkExpanderItem.use()
        openOverworldChunk(player, target[0], target[1], false);
        return true;
    }

    private void openOverworldChunk(ServerPlayerEntity player, int owChunkX, int owChunkZ, boolean consumeInventoryToken) {
        WorldProgress progress = storageManager.getProgress();
        progress.openChunk(owChunkX, owChunkZ);
        voidChunkManager.materialize(server, owChunkX, owChunkZ);
        progress.pendingChunks = Math.max(0, progress.pendingChunks - 1);
        progress.unlockedChunks = progress.openChunkCount();
        if (consumeInventoryToken && player != null) {
            consumeExpanderItems(player, 1);
        }
        voidChunkManager.ensureScoutForFrontier(server);
        borderManager.apply(server, progress);
        storageManager.save(server);
        messageManager.chunkOpened(player, owChunkX, owChunkZ, progress.pendingChunks);
        syncAll();
    }

    private void consumeExpanderItems(ServerPlayerEntity player, int count) {
        int left = count;
        for (int i = 0; i < player.getInventory().size() && left > 0; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isOf(ModItems.CHUNK_EXPANDER)) {
                int take = Math.min(left, stack.getCount());
                stack.decrement(take);
                left -= take;
            }
        }
    }

    private boolean isValidQuestId(String questId) {
        if (questId == null || questId.isBlank()) return false;
        for (Quest q : configManager.getConfig().quests) {
            if (questId.equals(q.id)) return true;
        }
        return storageManager.getProgress().dailyQuestIds.contains(questId);
    }

    public void togglePin(ServerPlayerEntity player, String questId) {
        if (player == null || !isValidQuestId(questId)) return;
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
        dirtySave = true;
        syncPlayer(player);
    }

    public void reset() {
        inventorySnapshots.clear();
        worldCoreConfirmTimes.clear();
        voidChunkManager.clearRuntimeQueues();
        storageManager.initializeFromSpawn(server, configManager.getConfig());
        voidChunkManager.hideClosedChunksNearStart(server, true);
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
        snap.challengeCompleted = progress.challengeCompleted;
        snap.unlockedChunks = progress.openChunkCount();
        snap.pendingChunks = progress.pendingChunks;
        snap.centerChunkX = progress.centerChunkX;
        snap.centerChunkZ = progress.centerChunkZ;
        snap.netherBaseChunkX = progress.netherBaseChunkX();
        snap.netherBaseChunkZ = progress.netherBaseChunkZ();
        if (player != null) {
            snap.playerChunkX = ChunkMath.floorChunk(player.getX());
            snap.playerChunkZ = ChunkMath.floorChunk(player.getZ());
            snap.playerYaw = player.getYaw();
            snap.playerDimension = player.getWorld().getRegistryKey() == World.NETHER ? "the_nether"
                    : player.getWorld().getRegistryKey() == World.END ? "the_end" : "overworld";
            snap.pinnedQuestIds = new ArrayList<>(progress.pinnedQuests.getOrDefault(player.getUuidAsString(), List.of()));
        }
        if (server != null) {
            for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
                OdysseySnapshot.PlayerMarker pm = new OdysseySnapshot.PlayerMarker();
                pm.name = other.getName().getString();
                pm.x = other.getX();
                pm.z = other.getZ();
                pm.yaw = other.getYaw();
                pm.dim = other.getWorld().getRegistryKey() == World.NETHER ? "the_nether"
                        : other.getWorld().getRegistryKey() == World.END ? "the_end" : "overworld";
                pm.self = player != null && other.getUuid().equals(player.getUuid());
                snap.players.add(pm);
            }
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
            if (parsed != null && "minecraft".equals(parsed.getNamespace())) {
                dto.titleKey = "advancements." + parsed.getPath().replace('/', '.') + ".title";
            }
            snap.advancements.add(dto);
        }

        // Compact palette-encoded chunk entries: [x, z, biomeIdx, surfaceY, flags, lavaY]
        Map<String, Integer> paletteIndex = new HashMap<>();
        Set<String> frontierKeys = new HashSet<>();
        int[] dirs = {-1, 0, 1};
        for (String key : progress.openChunks) {
            int[] c = WorldProgress.parseChunkKeyOrNull(key);
            if (c == null) continue;
            snap.chunks.add(packChunkDto(progress, c[0], c[1], true, paletteIndex, snap.biomePalette));
            for (int dx : dirs) {
                for (int dz : dirs) {
                    if (Math.abs(dx) + Math.abs(dz) != 1) continue;
                    int nx = c[0] + dx;
                    int nz = c[1] + dz;
                    if (!progress.isChunkOpen(nx, nz)) {
                        String fk = WorldProgress.chunkKey(nx, nz);
                        if (frontierKeys.add(fk)) {
                            snap.chunks.add(packChunkDto(progress, nx, nz, false, paletteIndex, snap.biomePalette));
                        }
                    }
                }
            }
        }

        return snap;
    }

    private int[] packChunkDto(WorldProgress progress, int x, int z, boolean open, Map<String, Integer> paletteIndex, List<String> palette) {
        ChunkScout scout = progress.scoutCache.get(WorldProgress.chunkKey(x, z));
        String biomeId = scout == null || scout.biomeId == null ? "" : scout.biomeId;
        int biomeIdx = paletteIndex.computeIfAbsent(biomeId, b -> {
            palette.add(b);
            return palette.size() - 1;
        });
        if (scout == null) {
            int flags = OdysseySnapshot.packChunkFlags(open, false, false, false, false, false, false, false, true);
            return new int[]{x, z, biomeIdx, 64, flags, Integer.MIN_VALUE, 0};
        }
        int flags = OdysseySnapshot.packChunkFlags(
                open,
                scout.hasSurfaceWater,
                scout.hasDeepWater,
                scout.hasSurfaceLava,
                scout.hasDeepLava,
                scout.hasBlockEntity,
                scout.hasLootContainer,
                scout.scoutVersion == 1,
                scout.scoutVersion == 0
        );
        int wPos = scout.waterPos >= 0 ? (scout.waterPos & 0xFF) : 0x88;
        int lPos = scout.lavaPos >= 0 ? (scout.lavaPos & 0xFF) : 0x88;
        int cPos = scout.lootPos >= 0 ? (scout.lootPos & 0xFF) : 0x88;
        int packedPos = (wPos << 16) | (lPos << 8) | cPos;
        return new int[]{x, z, biomeIdx, scout.surfaceY, flags, scout.lavaY, packedPos};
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

    public Text statusText() {
        WorldProgress p = storageManager.getProgress();
        if (p.challengeCompleted) {
            return Text.translatable("cmd.onechunk.status_complete").formatted(Formatting.GOLD);
        }
        int dailyDone = (int) p.dailyQuestIds.stream().filter(p.completedDailyQuests::contains).count();
        return Text.translatable(
                "cmd.onechunk.status_body",
                p.openChunkCount(),
                p.pendingChunks,
                p.completedQuests.size(),
                configManager.getConfig().quests.size(),
                p.completedChapters.size(),
                configManager.getConfig().chapters.size(),
                dailyDone,
                p.dailyQuestIds.size(),
                p.dailyStreak
        );
    }

    public Text compactQuestText() {
        WorldProgress p = storageManager.getProgress();
        if (p.challengeCompleted) {
            return Text.translatable("msg.onechunk.world_unbound");
        }
        List<Quest> incomplete = incompleteQuests();
        if (incomplete.isEmpty()) {
            return Text.translatable("msg.onechunk.all_quests_completed");
        }
        MutableText out = Text.translatable("cmd.onechunk.quest_header", incomplete.size()).formatted(Formatting.AQUA);
        int shown = Math.min(5, incomplete.size());
        for (int i = 0; i < shown; i++) {
            Quest q = incomplete.get(i);
            Text qName = Text.translatableWithFallback(q.resolvedTitleKey(), q.displayName());
            int rw = q.rewardChunksOrDefault(configManager.getConfig().chunksPerQuest);
            out.append("\n").append(Text.translatable("cmd.onechunk.quest_line", qName, progressFor(q), Math.max(1, q.amount), rw));
        }
        if (incomplete.size() > shown) {
            out.append("\n").append(Text.translatable("cmd.onechunk.quest_more", incomplete.size() - shown));
        }
        return out;
    }

    public Text dailyText() {
        if (!configManager.getConfig().daily.enabled) {
            return Text.translatable("ui.onechunk.daily.disabled").formatted(Formatting.GRAY);
        }
        WorldProgress p = storageManager.getProgress();
        if (p.dailyQuestIds.isEmpty()) {
            return Text.translatable("cmd.onechunk.daily_empty").formatted(Formatting.YELLOW);
        }
        int done = 0;
        MutableText out = Text.translatable("cmd.onechunk.daily_header", p.dailyDay, p.dailyStreak).formatted(Formatting.YELLOW);
        for (String id : p.dailyQuestIds) {
            Optional<Quest> opt = dailyQuestById(id);
            if (opt.isEmpty()) continue;
            Quest q = opt.get();
            boolean completed = isDailyCompleted(q);
            if (completed) done++;
            Text qName = Text.translatableWithFallback(q.resolvedTitleKey(), q.displayName());
            out.append("\n").append(Text.translatable(
                    completed ? "cmd.onechunk.daily_line_done" : "cmd.onechunk.daily_line_open",
                    qName,
                    completed ? q.amount : dailyProgressFor(q),
                    Math.max(1, q.amount)
            ));
        }
        if (done >= p.dailyQuestIds.size()) {
            out.append("\n").append(Text.translatable("ui.onechunk.daily.sweep_done").formatted(Formatting.GREEN));
        } else {
            out.append("\n").append(Text.translatable("cmd.onechunk.daily_sweep_hint", configManager.getConfig().daily.sweepBonusChunks));
        }
        return out;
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
            int gain = current - prev;
            snaps.put(key, current);
            setDailyProgress(player, quest, dailyProgressFor(quest) + gain);
        } else if (current < prev) {
            // Lower baseline when player spends/crafts items so legitimate progress is never permanently locked
            snaps.put(key, current);
        }
    }

    private void setProgress(ServerPlayerEntity player, Quest quest, int value) {
        if (quest == null || isCompleted(quest)) return;
        int normalized = Math.max(0, Math.min(value, Math.max(1, quest.amount)));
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
            dirtySave = true;
            dirtySync = true;
        }
    }

    private void setDailyProgress(ServerPlayerEntity player, Quest quest, int value) {
        if (quest == null || isDailyCompleted(quest)) return;
        int normalized = Math.max(0, Math.min(value, Math.max(1, quest.amount)));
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
            dirtySave = true;
            dirtySync = true;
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
            messageManager.chunksAdded(player, reward, Text.translatableWithFallback(quest.resolvedTitleKey(), quest.displayName()));
        }

        boolean dragonNow = DRAGON_ADVANCEMENT_ID.equals(quest.advancement);
        checkChapterCompletion(player, quest.chapterId, dragonNow);
        if (dragonNow) {
            onDragonDefeated(player);
        }
        dirtySave = false;
        dirtySync = false;
        lastSaveMs = System.currentTimeMillis();
        storageManager.save(server);
        syncAll();
    }

    private void checkChapterCompletion(ServerPlayerEntity player, String chapterId, boolean finaleDragonFollows) {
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
            messageManager.chapterCompleted(server, chapter, bonus, finaleDragonFollows);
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

        boolean allDone = !progress.dailyQuestIds.isEmpty()
                && progress.dailyQuestIds.stream().allMatch(progress.completedDailyQuests::contains);
        if (allDone && !progress.dailySweepClaimed && progress.lastSweepDay < progress.dailyDay) {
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

        dirtySave = false;
        dirtySync = false;
        lastSaveMs = System.currentTimeMillis();
        storageManager.save(server);
        syncAll();
    }

    private void onDragonDefeated(ServerPlayerEntity killer) {
        WorldProgress progress = storageManager.getProgress();
        if (progress.dragonDefeated) return;
        if (killer != null) {
            progress.dragonDefeated = true;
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
        if (progress.challengeCompleted || progress.questlineRewardClaimed) {
            if (player != null) {
                player.sendMessage(Text.translatable("item.onechunk.world_core.already_open").formatted(Formatting.GREEN), true);
            }
            return false;
        }
        if (player != null && configManager.getConfig().worldCoreAdminOnly
                && !PermissionUtil.has(player.getCommandSource(), "onechunk.admin", 2)) {
            player.sendMessage(Text.translatable("item.onechunk.world_core.admin_only").formatted(Formatting.RED), true);
            return false;
        }
        // Two-step confirmation within 10s prevents accidental irreversible world unbind
        if (player != null) {
            long now = System.currentTimeMillis();
            Long firstTap = worldCoreConfirmTimes.get(player.getUuid());
            if (firstTap == null || now - firstTap > WORLD_CORE_CONFIRM_MS) {
                worldCoreConfirmTimes.put(player.getUuid(), now);
                player.sendMessage(Text.translatable("item.onechunk.world_core.confirm_second").formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD), true);
                return false;
            }
            worldCoreConfirmTimes.remove(player.getUuid());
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
        int queued = voidChunkManager.materializeAllSnapshots(server);
        borderManager.apply(server, progress);
        messageManager.questlineCompleted(server);
        if (queued > 0 && server != null) {
            server.getPlayerManager().broadcast(Text.translatable("msg.onechunk.restoring_queue", queued).formatted(Formatting.GRAY), false);
        }
        storageManager.save(server);
        syncAll();
    }

    private void addPendingChunks(int amount) {
        if (amount <= 0) return;
        WorldProgress progress = storageManager.getProgress();
        progress.pendingChunks = (int) Math.min(MAX_PENDING_CHUNKS, Math.max(0L, (long) progress.pendingChunks + amount));
    }

    private void grantExpansionItems(ServerPlayerEntity player, int amount) {
        if (player == null || amount <= 0) return;
        int remaining = Math.min(amount, MAX_PENDING_CHUNKS);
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
        boolean inNether = player.getWorld().getRegistryKey() == World.NETHER;
        return ChunkMath.raycastTarget(
                start.x, start.z, look.x, look.z, inNether,
                progress.centerChunkX, progress.centerChunkZ,
                progress.netherBaseChunkX(), progress.netherBaseChunkZ(),
                progress::isChunkOpen, true
        );
    }

    private int[] nextChunkInDirection(WorldProgress progress, String direction) {
        return switch (direction.toLowerCase(Locale.ROOT)) {
            case "north" -> ChunkMath.edgeCandidate(progress.openChunks, progress.centerChunkX, progress.centerChunkZ, 0, -1);
            case "south" -> ChunkMath.edgeCandidate(progress.openChunks, progress.centerChunkX, progress.centerChunkZ, 0, 1);
            case "west" -> ChunkMath.edgeCandidate(progress.openChunks, progress.centerChunkX, progress.centerChunkZ, -1, 0);
            case "east" -> ChunkMath.edgeCandidate(progress.openChunks, progress.centerChunkX, progress.centerChunkZ, 1, 0);
            default -> null;
        };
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
        List<Quest> out = new ArrayList<>();
        for (Quest q : configManager.getConfig().quests) {
            if (!isCompleted(q) && wanted.contains(q.type)) out.add(q);
        }
        return out;
    }

    private List<Quest> activeDailyQuestsOfType(QuestType... types) {
        if (!configManager.getConfig().daily.enabled) return List.of();
        List<QuestType> wanted = List.of(types);
        List<Quest> out = new ArrayList<>();
        for (String id : storageManager.getProgress().dailyQuestIds) {
            dailyQuestById(id).filter(q -> !isDailyCompleted(q) && wanted.contains(q.type)).ifPresent(out::add);
        }
        return out;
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

    private List<Quest> filteredDailyPool(WorldProgress progress) {
        boolean netherUnlocked = progress.completedQuests.contains("visit_nether")
                || progress.completedChapters.contains("deep_earth")
                || progress.openChunkCount() >= 15;
        List<Quest> pool = new ArrayList<>(configManager.getConfig().daily.quests);
        pool.removeIf(q -> q == null || q.id == null || q.id.isBlank());
        if (!netherUnlocked) {
            pool.removeIf(QuestManager::isNetherDaily);
        }
        return pool;
    }

    private boolean rollDailyQuests(long day, long seedDay, boolean isAdminReroll) {
        WorldProgress progress = storageManager.getProgress();
        List<Quest> pool = filteredDailyPool(progress);
        if (pool.isEmpty()) {
            return false;
        }
        long seed = seedDay * 341873128712L
                + progress.centerChunkX * 132897987541L
                + progress.centerChunkZ * 42317861L;
        Collections.shuffle(pool, new Random(seed));

        int count = Math.min(Math.max(1, configManager.getConfig().daily.questsPerDay), pool.size());
        progress.dailyDay = day;
        // Keep sweep claimed on same-day admin reroll so streak cannot reset to 1 or double-award
        if (!isAdminReroll || progress.lastSweepDay < day) {
            progress.dailySweepClaimed = false;
        }
        progress.dailyQuestIds = new ArrayList<>();
        progress.dailyQuestProgress = new HashMap<>();
        progress.completedDailyQuests = new HashSet<>();
        for (int i = 0; i < count; i++) {
            progress.dailyQuestIds.add(pool.get(i).id);
        }
        clearDailyInventorySnapshots();
        return true;
    }

    private static boolean isNetherDaily(Quest q) {
        String s = (q.id + " " + q.item + " " + q.entity + " " + q.block + " " + q.blockTag).toLowerCase(Locale.ROOT);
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

    public static String normalizeResourceId(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        return trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
    }

    private boolean matchesItem(Quest quest, ItemStack stack) {
        if (quest.itemTag != null && !quest.itemTag.isBlank()) {
            Identifier tagId = Identifier.tryParse(normalizeResourceId(quest.itemTag));
            if (tagId != null && stack.isIn(TagKey.of(RegistryKeys.ITEM, tagId))) return true;
        }
        if (quest.item != null && !quest.item.isBlank()) {
            Identifier itemId = Identifier.tryParse(normalizeResourceId(quest.item));
            if (itemId != null && Registries.ITEM.containsId(itemId)) {
                Item target = Registries.ITEM.get(itemId);
                return stack.isOf(target);
            }
        }
        return false;
    }

    private boolean matchesBlock(Quest quest, BlockState state) {
        if (quest.blockTag != null && !quest.blockTag.isBlank()) {
            Identifier tagId = Identifier.tryParse(normalizeResourceId(quest.blockTag));
            if (tagId != null && state.isIn(TagKey.of(RegistryKeys.BLOCK, tagId))) return true;
        }
        if (quest.block != null && !quest.block.isBlank()) {
            Identifier blockId = Identifier.tryParse(normalizeResourceId(quest.block));
            if (blockId != null && Registries.BLOCK.containsId(blockId)) {
                Block target = Registries.BLOCK.get(blockId);
                return state.isOf(target);
            }
        }
        return false;
    }

    private boolean matchesEntity(Quest quest, EntityType<?> entityType) {
        if (quest.entity == null || quest.entity.isBlank()) return false;
        Identifier id = Identifier.tryParse(normalizeResourceId(quest.entity));
        return id != null && Registries.ENTITY_TYPE.containsId(id) && Registries.ENTITY_TYPE.get(id).equals(entityType);
    }

    private boolean matchesBiome(Quest quest, RegistryEntry<Biome> entry, String biomeId) {
        if (quest.biomeTag != null && !quest.biomeTag.isBlank()) {
            Identifier tagId = Identifier.tryParse(normalizeResourceId(quest.biomeTag));
            if (tagId != null && entry.isIn(TagKey.of(RegistryKeys.BIOME, tagId))) return true;
        }
        return quest.biome != null && !quest.biome.isBlank() && quest.biome.equals(biomeId);
    }
}
