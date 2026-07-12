package com.chunkbound.quest;

import com.chunkbound.border.BorderManager;
import com.chunkbound.chunk.VoidChunkManager;
import com.chunkbound.config.ConfigManager;
import com.chunkbound.item.ModItems;
import com.chunkbound.message.MessageManager;
import com.chunkbound.progress.WorldProgress;
import com.chunkbound.storage.StorageManager;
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
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

public class QuestManager {
    private static final double EXPAND_RAY_DISTANCE = 96.0D;
    private static final double EXPAND_RAY_STEP = 0.5D;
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
    }

    public void onBlockMined(ServerPlayerEntity player, BlockState state) {
        if (!configManager.getConfig().enabled) {
            return;
        }

        for (Quest quest : incompleteQuestsOfType(QuestType.MINE_BLOCK)) {
            if (matchesBlock(quest, state)) {
                increment(player, quest, 1);
            }
        }

        for (Quest quest : activeDailyQuestsOfType(QuestType.MINE_BLOCK)) {
            if (matchesBlock(quest, state)) {
                incrementDaily(player, quest, 1);
            }
        }
    }

    public void onMobKilled(ServerPlayerEntity player, EntityType<?> entityType) {
        if (!configManager.getConfig().enabled) {
            return;
        }

        for (Quest quest : incompleteQuestsOfType(QuestType.KILL_MOB)) {
            if (matchesEntity(quest, entityType)) {
                increment(player, quest, 1);
            }
        }

        for (Quest quest : activeDailyQuestsOfType(QuestType.KILL_MOB)) {
            if (matchesEntity(quest, entityType)) {
                incrementDaily(player, quest, 1);
            }
        }
    }

    public void scanInventory(ServerPlayerEntity player) {
        if (!configManager.getConfig().enabled) {
            return;
        }

        for (Quest quest : incompleteQuestsOfType(QuestType.COLLECT_ITEM, QuestType.CRAFT_ITEM)) {
            trackInventoryGain(player, quest);
        }

        for (Quest quest : activeDailyQuestsOfType(QuestType.COLLECT_ITEM, QuestType.CRAFT_ITEM)) {
            trackDailyInventoryGain(player, quest);
        }
    }

    public void scanAdvancements(ServerPlayerEntity player) {
        if (!configManager.getConfig().enabled || !configManager.getConfig().advancements.enabled || server == null) {
            return;
        }
        initializeAdvancementBaseline(player);

        PlayerAdvancementTracker tracker = player.getAdvancementTracker();
        int rewarded = 0;
        for (AdvancementEntry advancement : server.getAdvancementLoader().getAdvancements()) {
            if (!shouldRewardAdvancement(advancement, tracker)) {
                continue;
            }

            String id = advancement.id().toString();
            if (storageManager.getProgress().rewardedAdvancements.contains(id)) {
                continue;
            }

            if (tracker.getProgress(advancement).isDone()) {
                storageManager.getProgress().rewardedAdvancements.add(id);
                if (DRAGON_ADVANCEMENT_ID.equals(id)) {
                    completeChallenge(player);
                    continue;
                }

                int rewardChunks = advancementRewardFor(id);
                rewarded += rewardChunks;
                if (rewardChunks > 0) {
                    messageManager.advancementReward(player, advancement, rewardChunks);
                    grantExpansionItems(player, rewardChunks);
                    messageManager.chunksAdded(player, rewardChunks, Advancement.getNameFromIdentity(advancement).getString());
                }
            }
        }

        if (rewarded > 0) {
            addPendingChunks(rewarded);
            storageManager.save(server);
        }
    }

    public void initializeAdvancementBaseline(ServerPlayerEntity player) {
        WorldProgress progress = storageManager.getProgress();
        if (progress.advancementBaselineInitialized || server == null) {
            return;
        }

        PlayerAdvancementTracker tracker = player.getAdvancementTracker();
        for (AdvancementEntry advancement : server.getAdvancementLoader().getAdvancements()) {
            if (shouldRewardAdvancement(advancement, tracker) && tracker.getProgress(advancement).isDone()) {
                progress.rewardedAdvancements.add(advancement.id().toString());
            }
        }
        progress.advancementBaselineInitialized = true;
        storageManager.save(server);
    }

    public void tickDaily(MinecraftServer server) {
        if (server == null || !configManager.getConfig().enabled || !configManager.getConfig().daily.enabled) {
            return;
        }

        WorldProgress progress = storageManager.getProgress();
        if (!progress.initialized || progress.challengeCompleted) {
            return;
        }

        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        if (overworld == null) {
            return;
        }

        long day = Math.max(0L, overworld.getTimeOfDay() / 24000L);
        if (progress.dailyDay == day && !progress.dailyQuestIds.isEmpty()) {
            return;
        }

        boolean announce = progress.dailyDay >= 0L && !server.getPlayerManager().getPlayerList().isEmpty();
        rollDailyQuests(day);
        storageManager.save(server);
        if (announce) {
            messageManager.dailyStarted(server);
        }
    }

    public Quest currentQuest() {
        return incompleteQuests().stream().findFirst().orElse(null);
    }

    public int currentProgress() {
        Quest quest = currentQuest();
        return quest == null ? 0 : progressFor(quest);
    }

    public void completeCurrentQuest() {
        Quest quest = currentQuest();
        if (quest != null) {
            completeQuest(null, quest);
        }
    }

    public void addChunks(int amount) {
        addPendingChunks(amount);
        storageManager.save(server);
    }

    public void addChunks(ServerPlayerEntity player, int amount) {
        addPendingChunks(amount);
        grantExpansionItems(player, amount);
        storageManager.save(server);
    }

    public boolean expand(String direction, int amount) {
        WorldProgress progress = storageManager.getProgress();
        progress.initializeChunkBoundsFromCenter();
        int spend = Math.min(Math.max(1, amount), progress.pendingChunks);
        if (spend <= 0) {
            return false;
        }

        int opened = 0;
        for (int i = 0; i < spend; i++) {
            int[] next = nextChunkInDirection(progress, direction);
            if (next == null) {
                return opened > 0;
            }
            progress.openChunk(next[0], next[1]);
            voidChunkManager.materialize(server, next[0], next[1]);
            opened++;
        }

        progress.pendingChunks -= opened;
        progress.unlockedChunks = progress.openChunkCount();
        borderManager.apply(server, progress);
        storageManager.save(server);
        return opened > 0;
    }

    public boolean expandLookedChunk(ServerPlayerEntity player) {
        WorldProgress progress = storageManager.getProgress();
        if (!configManager.getConfig().enabled || server == null || !progress.initialized) {
            return false;
        }

        progress.initializeChunkBoundsFromCenter();
        if (progress.pendingChunks <= 0) {
            messageManager.noPendingChunks(player);
            return false;
        }

        int[] target = selectedClosedChunk(player, progress);
        if (target == null) {
            messageManager.chunkOpenFailed(player);
            return false;
        }

        progress.openChunk(target[0], target[1]);
        voidChunkManager.materialize(server, target[0], target[1]);
        progress.pendingChunks = Math.max(0, progress.pendingChunks - 1);
        progress.unlockedChunks = progress.openChunkCount();
        borderManager.apply(server, progress);
        storageManager.save(server);
        messageManager.chunkOpened(player, target[0], target[1], progress.pendingChunks);
        return true;
    }

    public void reset() {
        inventorySnapshots.clear();
        storageManager.initializeFromSpawn(server, configManager.getConfig());
        voidChunkManager.hideLoadedClosedChunks(server);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            voidChunkManager.ensurePlayerInsideOpenChunk(player);
        }
        borderManager.apply(server, storageManager.getProgress());
        storageManager.save(server);
    }

    public String statusText() {
        WorldProgress progress = storageManager.getProgress();
        if (progress.challengeCompleted) {
            return "&6&l* Chunkbound Complete *\n"
                    + "&fThe Ender Dragon is down.\n"
                    + "&aThe whole world is open.";
        }

        List<Quest> incomplete = incompleteQuests();
        return "&b&l* Chunkbound Status *\n"
                + "&7Open chunks: &a" + progress.unlockedChunks + "\n"
                + "&7Ready to expand: &b" + progress.pendingChunks + "\n"
                + "&7Done quests: &e" + progress.completedQuests.size() + "&7/&e" + configManager.getConfig().quests.size() + "\n"
                + "&7Cozy goals left: &d" + incomplete.size() + "\n"
                + questListText(8)
                + "\n"
                + dailyQuestListText(5);
    }

    public void sendQuest(ServerPlayerEntity player) {
        if (storageManager.getProgress().challengeCompleted) {
            player.sendMessage(messageManager.format(configManager.getConfig().messages.questlineCompleted), false);
            return;
        }

        if (incompleteQuests().isEmpty()) {
            player.sendMessage(messageManager.format(configManager.getConfig().messages.allQuestsCompleted), false);
            return;
        }

        player.sendMessage(messageManager.format(questListText(12) + "\n" + dailyQuestListText(5)), false);
    }

    private void increment(ServerPlayerEntity player, Quest quest, int amount) {
        setProgress(player, quest, progressFor(quest) + amount);
    }

    private void incrementDaily(ServerPlayerEntity player, Quest quest, int amount) {
        setDailyProgress(player, quest, dailyProgressFor(quest) + amount);
    }

    private void trackInventoryGain(ServerPlayerEntity player, Quest quest) {
        int current = countMatchingItems(player, quest);
        Map<String, Integer> playerSnapshots = inventorySnapshots.computeIfAbsent(player.getUuid(), uuid -> new HashMap<>());
        int bestSeen = Math.max(playerSnapshots.getOrDefault(quest.id, 0), progressFor(quest));
        if (current > bestSeen) {
            playerSnapshots.put(quest.id, current);
            setProgress(player, quest, current);
        } else if (!playerSnapshots.containsKey(quest.id)) {
            playerSnapshots.put(quest.id, bestSeen);
        }
    }

    private void trackDailyInventoryGain(ServerPlayerEntity player, Quest quest) {
        int current = countMatchingItems(player, quest);
        String snapshotKey = "daily:" + quest.id;
        Map<String, Integer> playerSnapshots = inventorySnapshots.computeIfAbsent(player.getUuid(), uuid -> new HashMap<>());
        Integer previousBest = playerSnapshots.get(snapshotKey);
        if (previousBest == null) {
            playerSnapshots.put(snapshotKey, current);
            return;
        }

        if (current > previousBest) {
            playerSnapshots.put(snapshotKey, current);
            setDailyProgress(player, quest, dailyProgressFor(quest) + current - previousBest);
        }
    }

    private void setProgress(ServerPlayerEntity player, Quest quest, int value) {
        if (quest == null || isCompleted(quest)) {
            return;
        }

        int normalized = Math.max(0, Math.min(value, quest.amount));
        int previous = progressFor(quest);
        if (normalized == previous && normalized < quest.amount) {
            return;
        }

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
        }
    }

    private void setDailyProgress(ServerPlayerEntity player, Quest quest, int value) {
        if (quest == null || isDailyCompleted(quest)) {
            return;
        }

        int normalized = Math.max(0, Math.min(value, quest.amount));
        int previous = dailyProgressFor(quest);
        if (normalized == previous && normalized < quest.amount) {
            return;
        }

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
        }
    }

    private void completeQuest(ServerPlayerEntity player, Quest quest) {
        if (quest == null || isCompleted(quest)) {
            return;
        }

        int rewardChunks = quest.rewardChunksOrDefault(configManager.getConfig().chunksPerQuest);
        WorldProgress progress = storageManager.getProgress();
        progress.completedQuests.add(quest.id);
        progress.questProgress.put(quest.id, quest.amount);
        addPendingChunks(rewardChunks);

        messageManager.questCompleted(server, rewardChunks);
        if (player != null) {
            grantExpansionItems(player, rewardChunks);
            messageManager.chunksAdded(player, rewardChunks, quest.displayName());
        }
        if (incompleteQuests().isEmpty()) {
            messageManager.questStarted(server, null);
        }
        storageManager.save(server);

        if (player != null) {
            scanInventory(player);
        }
    }

    private void completeDailyQuest(ServerPlayerEntity player, Quest quest) {
        if (quest == null || isDailyCompleted(quest)) {
            return;
        }

        int rewardChunks = Math.max(1, quest.rewardChunksOrDefault(configManager.getConfig().daily.rewardChunks));
        WorldProgress progress = storageManager.getProgress();
        progress.completedDailyQuests.add(quest.id);
        progress.dailyQuestProgress.put(quest.id, quest.amount);
        addPendingChunks(rewardChunks);

        if (player != null) {
            grantExpansionItems(player, rewardChunks);
            messageManager.dailyCompleted(player, rewardChunks, quest.displayName());
            messageManager.chunksAdded(player, rewardChunks, "Daily: " + quest.displayName());
        }
        storageManager.save(server);
    }

    private void addPendingChunks(int amount) {
        WorldProgress progress = storageManager.getProgress();
        progress.pendingChunks = Math.max(0, progress.pendingChunks + amount);
    }

    private boolean shouldPingProgress(int previous, int current, int amount) {
        int normalizedAmount = Math.max(1, amount);
        if (current <= previous) {
            return false;
        }
        if (current == 1) {
            return true;
        }
        int step = Math.max(1, normalizedAmount / 4);
        return current / step > previous / step;
    }

    private void completeChallenge(ServerPlayerEntity player) {
        WorldProgress progress = storageManager.getProgress();
        if (progress.challengeCompleted || progress.questlineRewardClaimed) {
            return;
        }

        progress.questlineRewardClaimed = true;
        progress.challengeCompleted = true;
        progress.pendingChunks = 0;
        voidChunkManager.materializeAllSnapshots(server);
        borderManager.apply(server, progress);
        messageManager.questlineCompleted(server);
        storageManager.save(server);
    }

    private void grantExpansionItems(ServerPlayerEntity player, int amount) {
        if (player == null || amount <= 0) {
            return;
        }

        int remaining = amount;
        while (remaining > 0) {
            int stackSize = Math.min(64, remaining);
            ItemStack stack = new ItemStack(ModItems.CHUNK_EXPANDER, stackSize);
            if (!player.giveItemStack(stack)) {
                player.dropItem(stack, false);
            }
            remaining -= stackSize;
        }
    }

    private int[] selectedClosedChunk(ServerPlayerEntity player, WorldProgress progress) {
        Vec3d start = player.getCameraPosVec(1.0F);
        Vec3d look = player.getRotationVec(1.0F);
        double horizontalLength = Math.sqrt(look.x * look.x + look.z * look.z);
        if (horizontalLength < 0.05D) {
            return null;
        }

        double directionX = look.x / horizontalLength;
        double directionZ = look.z / horizontalLength;
        int previousChunkX = ChunkSectionPos.getSectionCoord(start.x);
        int previousChunkZ = ChunkSectionPos.getSectionCoord(start.z);
        for (double distance = 0.0D; distance <= EXPAND_RAY_DISTANCE; distance += EXPAND_RAY_STEP) {
            int chunkX = ChunkSectionPos.getSectionCoord(start.x + directionX * distance);
            int chunkZ = ChunkSectionPos.getSectionCoord(start.z + directionZ * distance);
            if (chunkX == previousChunkX && chunkZ == previousChunkZ) {
                continue;
            }
            previousChunkX = chunkX;
            previousChunkZ = chunkZ;
            if (canOpenTarget(progress, chunkX, chunkZ)) {
                return new int[]{chunkX, chunkZ};
            }
        }

        return null;
    }

    private boolean canOpenTarget(WorldProgress progress, int chunkX, int chunkZ) {
        return !progress.isChunkOpen(chunkX, chunkZ) && isAdjacentToOpenChunk(progress, chunkX, chunkZ);
    }

    private boolean isAdjacentToOpenChunk(WorldProgress progress, int chunkX, int chunkZ) {
        return progress.isChunkOpen(chunkX + 1, chunkZ)
                || progress.isChunkOpen(chunkX - 1, chunkZ)
                || progress.isChunkOpen(chunkX, chunkZ + 1)
                || progress.isChunkOpen(chunkX, chunkZ - 1);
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
            int[] chunk = WorldProgress.parseChunkKey(key);
            int candidateX = chunk[0] + dx;
            int candidateZ = chunk[1] + dz;
            if (progress.isChunkOpen(candidateX, candidateZ)) {
                continue;
            }

            long centerDistance = Math.abs(candidateX - progress.centerChunkX) + Math.abs(candidateZ - progress.centerChunkZ);
            long forwardDistance = dx != 0 ? Math.abs(candidateX - progress.centerChunkX) : Math.abs(candidateZ - progress.centerChunkZ);
            long score = forwardDistance * 1000L + centerDistance;
            if (score < bestScore) {
                bestScore = score;
                best = new int[]{candidateX, candidateZ};
            }
        }
        return best;
    }

    private List<Quest> incompleteQuests() {
        List<Quest> quests = new ArrayList<>();
        for (Quest quest : configManager.getConfig().quests) {
            if (!isCompleted(quest)) {
                quests.add(quest);
            }
        }
        return quests;
    }

    private List<Quest> incompleteQuestsOfType(QuestType... types) {
        List<QuestType> wanted = List.of(types);
        return incompleteQuests().stream()
                .filter(quest -> wanted.contains(quest.type))
                .toList();
    }

    private List<Quest> activeDailyQuests() {
        WorldProgress progress = storageManager.getProgress();
        List<Quest> quests = new ArrayList<>();
        for (String questId : progress.dailyQuestIds) {
            dailyQuestById(questId)
                    .filter(quest -> !isDailyCompleted(quest))
                    .ifPresent(quests::add);
        }
        return quests;
    }

    private List<Quest> activeDailyQuestsOfType(QuestType... types) {
        if (!configManager.getConfig().daily.enabled) {
            return List.of();
        }

        List<QuestType> wanted = List.of(types);
        return activeDailyQuests().stream()
                .filter(quest -> wanted.contains(quest.type))
                .toList();
    }

    private String questListText(int limit) {
        List<Quest> quests = new ArrayList<>(incompleteQuests());

        StringBuilder builder = new StringBuilder("&b&l* Chunkbound Quests *");
        int shown = 0;
        for (Quest quest : quests) {
            if (shown >= limit) {
                break;
            }
            builder.append("\n")
                    .append("&7- &f")
                    .append(quest.displayName())
                    .append(" &7- &a")
                    .append(progressFor(quest))
                    .append("&7/&a")
                    .append(Math.max(1, quest.amount));
            shown++;
        }
        int remaining = quests.size() - shown;
        if (remaining > 0) {
            builder.append("\n&8...and ").append(remaining).append(" more");
        }
        return builder.toString();
    }

    private String dailyQuestListText(int limit) {
        if (!configManager.getConfig().daily.enabled) {
            return "&8Daily goals disabled.";
        }

        List<Quest> quests = activeDailyQuests();
        if (quests.isEmpty()) {
            if (!storageManager.getProgress().dailyQuestIds.isEmpty()) {
                return "&e&l* Daily Goals *\n&aAll daily goals are done for today.";
            }
            return "&e&l* Daily Goals *\n&7Fresh goals arrive with the next day.";
        }

        StringBuilder builder = new StringBuilder("&e&l* Daily Goals * &8Day ")
                .append(storageManager.getProgress().dailyDay);
        int shown = 0;
        for (Quest quest : quests) {
            if (shown >= limit) {
                break;
            }
            builder.append("\n")
                    .append("&7- &f")
                    .append(quest.displayName())
                    .append(" &7- &e")
                    .append(dailyProgressFor(quest))
                    .append("&7/&e")
                    .append(Math.max(1, quest.amount));
            shown++;
        }
        int remaining = quests.size() - shown;
        if (remaining > 0) {
            builder.append("\n&8...and ").append(remaining).append(" more daily goals");
        }
        return builder.toString();
    }

    private boolean shouldRewardAdvancement(AdvancementEntry advancement, PlayerAdvancementTracker tracker) {
        String namespace = advancement.id().getNamespace();
        String path = advancement.id().getPath();
        String id = advancement.id().toString();
        return tracker.getProgress(advancement).isDone()
                && "minecraft".equals(namespace)
                && !path.startsWith("recipes/")
                && !path.endsWith("/root")
                && advancement.value().display().isPresent()
                && (DRAGON_ADVANCEMENT_ID.equals(id) || configManager.getConfig().advancements.specialRewards.containsKey(id));
    }

    private int advancementRewardFor(String advancementId) {
        Integer specialReward = configManager.getConfig().advancements.specialRewards.get(advancementId);
        if (specialReward != null) {
            return Math.max(0, specialReward);
        }
        return 0;
    }

    private boolean isCompleted(Quest quest) {
        return quest == null || quest.id == null || storageManager.getProgress().completedQuests.contains(quest.id);
    }

    private boolean isDailyCompleted(Quest quest) {
        return quest == null || quest.id == null || storageManager.getProgress().completedDailyQuests.contains(quest.id);
    }

    private int progressFor(Quest quest) {
        if (quest == null || quest.id == null) {
            return 0;
        }
        return Math.min(storageManager.getProgress().questProgress.getOrDefault(quest.id, 0), Math.max(1, quest.amount));
    }

    private int dailyProgressFor(Quest quest) {
        if (quest == null || quest.id == null) {
            return 0;
        }
        return Math.min(storageManager.getProgress().dailyQuestProgress.getOrDefault(quest.id, 0), Math.max(1, quest.amount));
    }

    private Optional<Quest> dailyQuestById(String questId) {
        if (questId == null || questId.isBlank()) {
            return Optional.empty();
        }

        return configManager.getConfig().daily.quests.stream()
                .filter(quest -> questId.equals(quest.id))
                .findFirst();
    }

    private void rollDailyQuests(long day) {
        WorldProgress progress = storageManager.getProgress();
        List<Quest> pool = new ArrayList<>(configManager.getConfig().daily.quests);
        pool.removeIf(quest -> quest.id == null || quest.id.isBlank());
        long seed = day * 341873128712L
                + progress.centerChunkX * 132897987541L
                + progress.centerChunkZ * 42317861L;
        Collections.shuffle(pool, new Random(seed));

        int count = Math.min(Math.max(1, configManager.getConfig().daily.questsPerDay), pool.size());
        progress.dailyDay = day;
        progress.dailyQuestIds = new ArrayList<>();
        progress.dailyQuestProgress = new HashMap<>();
        progress.completedDailyQuests = new java.util.HashSet<>();
        for (int i = 0; i < count; i++) {
            progress.dailyQuestIds.add(pool.get(i).id);
        }

        clearDailyInventorySnapshots();
    }

    private void clearDailyInventorySnapshots() {
        for (Map<String, Integer> snapshots : inventorySnapshots.values()) {
            snapshots.keySet().removeIf(key -> key.startsWith("daily:"));
        }
    }

    private void migrateLinearProgress() {
        WorldProgress progress = storageManager.getProgress();
        progress.normalize();
        if (!progress.completedQuests.isEmpty() || !progress.questProgress.isEmpty()) {
            return;
        }

        List<Quest> quests = configManager.getConfig().quests;
        int index = Math.max(0, Math.min(progress.currentQuestIndex, quests.size()));
        for (int i = 0; i < index; i++) {
            Quest quest = quests.get(i);
            progress.completedQuests.add(quest.id);
            progress.questProgress.put(quest.id, quest.amount);
        }
        if (index < quests.size() && progress.currentQuestProgress > 0) {
            Quest quest = quests.get(index);
            progress.questProgress.put(quest.id, Math.min(progress.currentQuestProgress, quest.amount));
        }
    }

    private boolean matchesBlock(Quest quest, BlockState state) {
        if (quest.blockTag != null && !quest.blockTag.isBlank()) {
            Optional<TagKey<Block>> tag = blockTagFromId(quest.blockTag);
            if (tag.isPresent() && state.isIn(tag.get())) {
                return true;
            }
        }

        return blockFromId(quest.block).map(state.getBlock()::equals).orElse(false);
    }

    private boolean matchesEntity(Quest quest, EntityType<?> entityType) {
        return entityFromId(quest.entity).map(entityType::equals).orElse(false);
    }

    private Optional<Block> blockFromId(String id) {
        return identifier(id).filter(Registries.BLOCK::containsId).map(Registries.BLOCK::get);
    }

    private Optional<Item> itemFromId(String id) {
        return identifier(id).filter(Registries.ITEM::containsId).map(Registries.ITEM::get);
    }

    private Optional<EntityType<?>> entityFromId(String id) {
        return identifier(id).filter(Registries.ENTITY_TYPE::containsId).map(Registries.ENTITY_TYPE::get);
    }

    private int countMatchingItems(ServerPlayerEntity player, Quest quest) {
        Optional<Item> item = itemFromId(quest.item);
        Optional<TagKey<Item>> itemTag = itemTagFromId(quest.itemTag);
        if (item.isEmpty() && itemTag.isEmpty()) {
            return 0;
        }

        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (item.map(stack::isOf).orElse(false) || itemTag.map(stack::isIn).orElse(false)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private Optional<TagKey<Item>> itemTagFromId(String id) {
        return identifier(id).map(identifier -> TagKey.of(RegistryKeys.ITEM, identifier));
    }

    private Optional<TagKey<Block>> blockTagFromId(String id) {
        return identifier(id).map(identifier -> TagKey.of(RegistryKeys.BLOCK, identifier));
    }

    private Optional<Identifier> identifier(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Identifier.of(id));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }
}
