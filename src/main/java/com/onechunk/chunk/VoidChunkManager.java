package com.onechunk.chunk;

import com.onechunk.OnechunkMod;
import com.onechunk.config.ConfigManager;
import com.onechunk.progress.ChunkScout;
import com.onechunk.progress.WorldProgress;
import com.onechunk.storage.StorageManager;
import com.onechunk.util.AtomicFileUtil;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerLightingProvider;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.chunk.WorldChunk;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public class VoidChunkManager {
    private static final int CHUNK_SIZE = 16;
    private static final int STARTUP_HIDE_RADIUS_CHUNKS = 4;
    private static final int RESET_NETHER_HIDE_RADIUS_CHUNKS = 2;
    private static final int SNAPSHOT_VERSION = 4;
    private static final long MAX_SNAPSHOT_NBT_BYTES = 32L * 1024L * 1024L;
    private static final int RESTORES_PER_TICK = 4;

    private static final int SURFACE_LAVA_DEPTH = 4;
    private static final int SURFACE_LAVA_MIN_BLOCKS = 4;
    private static final int DEEP_LAVA_MIN_BLOCKS = 6;
    private static final int SURFACE_WATER_DEPTH = 4;
    private static final int SURFACE_WATER_MIN_BLOCKS = 4;
    private static final int DEEP_WATER_MIN_BLOCKS = 8;

    private static final String SNAPSHOT_DIRECTORY = "onechunk_hidden_chunks";
    private static final String LEGACY_SNAPSHOT_DIRECTORY = "chunkbound_hidden_chunks";

    private final ConfigManager configManager;
    private final StorageManager storageManager;
    private final Deque<PendingRestore> restoreQueue = new ArrayDeque<>();
    private final Set<String> queuedKeys = new HashSet<>();
    private final Set<Path> pendingDelete = new HashSet<>();

    public VoidChunkManager(ConfigManager configManager, StorageManager storageManager) {
        this.configManager = configManager;
        this.storageManager = storageManager;
    }

    public void clearRuntimeQueues() {
        restoreQueue.clear();
        queuedKeys.clear();
        pendingDelete.clear();
    }

    public void flushPendingDeletes() {
        if (pendingDelete.isEmpty()) {
            return;
        }
        List<Path> snapshot = new ArrayList<>(pendingDelete);
        pendingDelete.clear();
        for (Path path : snapshot) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException exception) {
                OnechunkMod.LOGGER.warn("Failed to delete restored chunk snapshot {}.", path, exception);
            }
        }
    }

    public void tickRestoreQueue(MinecraftServer server) {
        if (server == null || restoreQueue.isEmpty()) {
            return;
        }
        int processed = 0;
        while (processed < RESTORES_PER_TICK && !restoreQueue.isEmpty()) {
            PendingRestore next = restoreQueue.pollFirst();
            queuedKeys.remove(next.dedupeKey());
            ServerWorld world = server.getWorld(next.dimension());
            if (world == null) {
                continue;
            }
            if (!Files.exists(next.target())) {
                continue;
            }
            try {
                WorldChunk chunk = world.getChunk(next.chunkX(), next.chunkZ());
                restoreSnapshot(world, chunk, next.target());
                if (next.primary() != null) pendingDelete.add(next.primary());
                if (next.legacy() != null) pendingDelete.add(next.legacy());
                processed++;
            } catch (Exception exception) {
                OnechunkMod.LOGGER.error("Failed to restore queued chunk {},{} in {}.", next.chunkX(), next.chunkZ(), next.dimension().getValue(), exception);
            }
        }
    }

    public void hideGeneratedIfClosed(ServerWorld world, WorldChunk chunk) {
        if (!enabledFor(world) || storageManager.isLoadFailed()) {
            return;
        }
        WorldProgress progress = storageManager.getProgress();
        if (!progress.initialized) {
            return;
        }

        ChunkPos pos = chunk.getPos();
        progress.initializeChunkBoundsFromCenter();
        if (isOpenInWorld(world, progress, pos.x, pos.z)) {
            captureScout(world, chunk, progress, false);
            return;
        }

        try {
            Path snapshot = snapshotPath(world, pos.x, pos.z);
            Path legacy = legacySnapshotPath(world, pos.x, pos.z);
            boolean hasSnapshot = Files.exists(snapshot) || Files.exists(legacy);
            if (!hasSnapshot) {
                saveSnapshot(world, chunk, snapshot, progress);
            } else if (world.getRegistryKey() == World.OVERWORLD) {
                String key = WorldProgress.chunkKey(pos.x, pos.z);
                ChunkScout existing = progress.scoutCache.get(key);
                if (existing == null || existing.isLegacyOrPlaceholder()) {
                    ChunkScout fromDisk = readScoutFromSnapshot(world, pos.x, pos.z);
                    if (fromDisk != null) {
                        progress.scoutCache.put(key, fromDisk);
                    }
                }
            }
            if (!isChunkAlreadyVoid(chunk)) {
                clearChunkDirect(world, chunk);
            }
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to void generated chunk {} in {}.", pos, world.getRegistryKey().getValue(), exception);
        }
    }

    public void hideClosedChunksNearStart(MinecraftServer server, boolean includeNether) {
        if (!enabled(server) || storageManager.isLoadFailed()) {
            return;
        }
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        WorldProgress progress = storageManager.getProgress();
        if (overworld == null || !progress.initialized) {
            return;
        }

        progress.initializeChunkBoundsFromCenter();
        for (int dx = -STARTUP_HIDE_RADIUS_CHUNKS; dx <= STARTUP_HIDE_RADIUS_CHUNKS; dx++) {
            for (int dz = -STARTUP_HIDE_RADIUS_CHUNKS; dz <= STARTUP_HIDE_RADIUS_CHUNKS; dz++) {
                int cx = progress.centerChunkX + dx;
                int cz = progress.centerChunkZ + dz;
                if (progress.isChunkOpen(cx, cz)) {
                    WorldChunk chunk = overworld.getChunk(cx, cz);
                    captureScout(overworld, chunk, progress, false);
                } else {
                    Path snapshot = snapshotPath(overworld, cx, cz);
                    Path legacy = legacySnapshotPath(overworld, cx, cz);
                    // Skip loading/rewiping closed chunks that already have a snapshot (protects builds & avoids join lag)
                    if (Files.exists(snapshot) || Files.exists(legacy)) {
                        if (!overworld.isChunkLoaded(cx, cz)) {
                            continue;
                        }
                    }
                    WorldChunk chunk = overworld.getChunk(cx, cz);
                    hideGeneratedIfClosed(overworld, chunk);
                }
            }
        }

        if (includeNether) {
            ServerWorld nether = server.getWorld(World.NETHER);
            if (nether != null) {
                int baseX = progress.netherBaseChunkX();
                int baseZ = progress.netherBaseChunkZ();
                for (int dx = -RESET_NETHER_HIDE_RADIUS_CHUNKS; dx <= RESET_NETHER_HIDE_RADIUS_CHUNKS + 1; dx++) {
                    for (int dz = -RESET_NETHER_HIDE_RADIUS_CHUNKS; dz <= RESET_NETHER_HIDE_RADIUS_CHUNKS + 1; dz++) {
                        int nx = baseX + dx;
                        int nz = baseZ + dz;
                        if (progress.isNetherChunkOpen(nx, nz)) continue;
                        if (!nether.isChunkLoaded(nx, nz)) continue;
                        hideGeneratedIfClosed(nether, nether.getChunk(nx, nz));
                    }
                }
            }
        }
    }

    public boolean isBlockedClosedPos(ServerWorld world, BlockPos pos) {
        if (!enabledFor(world) || storageManager.isLoadFailed() || pos == null) {
            return false;
        }
        WorldProgress progress = storageManager.getProgress();
        if (!progress.initialized) {
            return false;
        }
        progress.initializeChunkBoundsFromCenter();
        int chunkX = ChunkSectionPos.getSectionCoord(pos.getX());
        int chunkZ = ChunkSectionPos.getSectionCoord(pos.getZ());
        return !isOpenInWorld(world, progress, chunkX, chunkZ);
    }

    public void materialize(MinecraftServer server, int owChunkX, int owChunkZ) {
        if (!enabled(server)) {
            return;
        }
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        if (overworld != null) {
            materialize(overworld, owChunkX, owChunkZ);
        }
        ServerWorld nether = server.getWorld(World.NETHER);
        if (nether != null) {
            WorldProgress progress = storageManager.getProgress();
            for (int[] nc : progress.netherChunksForOverworldChunk(owChunkX, owChunkZ)) {
                materialize(nether, nc[0], nc[1]);
            }
        }
    }

    public int materializeAllSnapshots(MinecraftServer server) {
        if (server == null) {
            return 0;
        }
        int queued = 0;
        for (ServerWorld world : supportedWorlds(server)) {
            RegistryKey<World> dimKey = world.getRegistryKey();
            // Deduplicate by (x, z) giving primary directory priority over legacy
            Map<String, PendingRestore> byChunk = new LinkedHashMap<>();
            Path primaryDir = snapshotDirectory(server, dimKey, SNAPSHOT_DIRECTORY);
            Path legacyDir = snapshotDirectory(server, dimKey, LEGACY_SNAPSHOT_DIRECTORY);
            collectRestoreEntries(dimKey, primaryDir, true, byChunk);
            collectRestoreEntries(dimKey, legacyDir, false, byChunk);
            for (PendingRestore entry : byChunk.values()) {
                if (queuedKeys.add(entry.dedupeKey())) {
                    restoreQueue.addLast(entry);
                    queued++;
                }
            }
        }
        return queued;
    }

    private void collectRestoreEntries(RegistryKey<World> dimKey, Path dir, boolean isPrimary, Map<String, PendingRestore> byChunk) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (var paths = Files.list(dir)) {
            paths.filter(Files::isRegularFile).forEach(path -> {
                int[] coords = parseSnapshotFileName(path.getFileName().toString());
                if (coords == null) return;
                String chunkKey = coords[0] + "," + coords[1];
                PendingRestore existing = byChunk.get(chunkKey);
                if (existing == null) {
                    byChunk.put(chunkKey, new PendingRestore(
                            dimKey, coords[0], coords[1], path,
                            isPrimary ? path : null,
                            isPrimary ? null : path
                    ));
                } else if (isPrimary) {
                    byChunk.put(chunkKey, new PendingRestore(
                            dimKey, coords[0], coords[1], path, path, existing.legacy()
                    ));
                } else {
                    byChunk.put(chunkKey, new PendingRestore(
                            dimKey, coords[0], coords[1], existing.target(), existing.primary(), path
                    ));
                }
            });
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to list hidden chunk snapshots from {}.", dir, exception);
        }
    }

    public void ensurePlayerInsideOpenChunk(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        ServerWorld world = player.getServerWorld();
        if (!enabled(server) || !isSupportedWorld(world) || storageManager.isLoadFailed()) {
            return;
        }
        if (player.isSpectator()) {
            return;
        }

        WorldProgress progress = storageManager.getProgress();
        if (!progress.initialized) {
            return;
        }

        progress.initializeChunkBoundsFromCenter();
        int chunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int chunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        if (isOpenInWorld(world, progress, chunkX, chunkZ)) {
            materialize(world, chunkX, chunkZ);
            return;
        }

        int[] nearest = nearestOpenChunk(world, progress, chunkX, chunkZ);
        materialize(world, nearest[0], nearest[1]);
        BlockPos target = safeTopPosition(world, nearest[0], nearest[1]);
        player.teleport(world, target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, player.getYaw(), player.getPitch());
    }

    public boolean ensureScoutForFrontier(MinecraftServer server) {
        if (server == null || !configManager.getConfig().scoutEnabled || storageManager.isLoadFailed()) {
            return false;
        }
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        WorldProgress progress = storageManager.getProgress();
        if (overworld == null || !progress.initialized) {
            return false;
        }

        int beforeSize = progress.scoutCache.size();
        boolean changed = false;
        // Strictly scope scoutCache to open chunks + Manhattan-1 frontier neighbors
        Set<String> keepKeys = new HashSet<>();
        int[] offsets = {-1, 0, 1};
        for (String key : new ArrayList<>(progress.openChunks)) {
            int[] c = WorldProgress.parseChunkKeyOrNull(key);
            if (c == null) continue;
            keepKeys.add(key);
            for (int dx : offsets) {
                for (int dz : offsets) {
                    if (Math.abs(dx) + Math.abs(dz) != 1) continue;
                    int nx = c[0] + dx;
                    int nz = c[1] + dz;
                    String nKey = WorldProgress.chunkKey(nx, nz);
                    keepKeys.add(nKey);
                    ChunkScout existing = progress.scoutCache.get(nKey);
                    if (existing == null || existing.isLegacyOrPlaceholder()) {
                        ChunkScout fromSnapshot = readScoutFromSnapshot(overworld, nx, nz);
                        if (fromSnapshot != null) {
                            progress.scoutCache.put(nKey, fromSnapshot);
                            changed = true;
                        } else if (existing == null) {
                            String biomeId = sampleBiomeId(overworld, nx, nz, 64);
                            progress.scoutCache.put(nKey, ChunkScout.placeholder(biomeId, 64));
                            changed = true;
                        }
                    }
                }
            }
            ChunkScout openExisting = progress.scoutCache.get(key);
            if (openExisting == null || openExisting.isLegacyOrPlaceholder()) {
                if (overworld.isChunkLoaded(c[0], c[1])) {
                    captureScout(overworld, overworld.getChunk(c[0], c[1]), progress, true);
                    changed = true;
                } else if (openExisting == null) {
                    String biomeId = sampleBiomeId(overworld, c[0], c[1], 64);
                    progress.scoutCache.put(key, ChunkScout.placeholder(biomeId, 64));
                    changed = true;
                }
            }
        }
        if (progress.scoutCache.keySet().retainAll(keepKeys) || progress.scoutCache.size() != beforeSize) {
            changed = true;
        }
        return changed;
    }

    private ChunkScout readScoutFromSnapshot(ServerWorld world, int chunkX, int chunkZ) {
        Path primary = snapshotPath(world, chunkX, chunkZ);
        Path target = Files.exists(primary) ? primary : legacySnapshotPath(world, chunkX, chunkZ);
        if (!Files.exists(target)) {
            return null;
        }
        try {
            NbtCompound root = NbtIo.readCompressed(target, NbtSizeTracker.of(MAX_SNAPSHOT_NBT_BYTES));
            if (!root.contains("scout", NbtElement.COMPOUND_TYPE)) {
                return null;
            }
            NbtCompound s = root.getCompound("scout");
            if (s.contains("scoutVersion", NbtElement.INT_TYPE) && s.getInt("scoutVersion") >= ChunkScout.CURRENT_SCOUT_VERSION) {
                return new ChunkScout(
                        s.getString("biomeId"),
                        s.getInt("surfaceY"),
                        s.getBoolean("hasSurfaceWater"),
                        s.getBoolean("hasDeepWater"),
                        s.getBoolean("hasSurfaceLava"),
                        s.getBoolean("hasDeepLava"),
                        s.contains("lavaY", NbtElement.INT_TYPE) ? s.getInt("lavaY") : Integer.MIN_VALUE,
                        s.getBoolean("hasBlockEntity"),
                        s.getBoolean("hasLootContainer"),
                        s.getInt("scoutVersion"),
                        s.contains("waterPos", NbtElement.INT_TYPE) ? s.getInt("waterPos") : -1,
                        s.contains("lavaPos", NbtElement.INT_TYPE) ? s.getInt("lavaPos") : -1,
                        s.contains("lootPos", NbtElement.INT_TYPE) ? s.getInt("lootPos") : -1
                );
            }
            return ChunkScout.legacyFromFlags(
                    s.getString("biomeId"),
                    s.getInt("surfaceY"),
                    s.getBoolean("hasWater"),
                    s.getBoolean("hasLava"),
                    s.getBoolean("hasBlockEntity")
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean isNearOpenChunkManhattan1(WorldProgress progress, int chunkX, int chunkZ) {
        return progress.isChunkOpen(chunkX, chunkZ)
                || progress.isChunkOpen(chunkX + 1, chunkZ)
                || progress.isChunkOpen(chunkX - 1, chunkZ)
                || progress.isChunkOpen(chunkX, chunkZ + 1)
                || progress.isChunkOpen(chunkX, chunkZ - 1);
    }

    public boolean isOpenInWorld(ServerWorld world, WorldProgress progress, int chunkX, int chunkZ) {
        if (world.getRegistryKey() == World.OVERWORLD) {
            return progress.isChunkOpen(chunkX, chunkZ);
        }
        if (world.getRegistryKey() == World.NETHER) {
            return progress.isNetherChunkOpen(chunkX, chunkZ);
        }
        return true;
    }

    private void materialize(ServerWorld world, int chunkX, int chunkZ) {
        Path primary = snapshotPath(world, chunkX, chunkZ);
        Path legacy = legacySnapshotPath(world, chunkX, chunkZ);
        Path target = Files.exists(primary) ? primary : legacy;
        if (!Files.exists(target)) {
            return;
        }
        if (pendingDelete.contains(primary) || pendingDelete.contains(legacy)) {
            return;
        }
        try {
            WorldChunk chunk = world.getChunk(chunkX, chunkZ);
            restoreSnapshot(world, chunk, target);
            if (Files.exists(primary)) pendingDelete.add(primary);
            if (Files.exists(legacy)) pendingDelete.add(legacy);
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to materialize chunk {},{} in {}.", chunkX, chunkZ, world.getRegistryKey().getValue(), exception);
        }
    }

    private boolean isChunkAlreadyVoid(WorldChunk chunk) {
        if (!chunk.getBlockEntities().isEmpty()) {
            return false;
        }
        for (ChunkSection section : chunk.getSectionArray()) {
            if (section != null && !section.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private void clearChunkDirect(ServerWorld world, WorldChunk chunk) {
        // Instantiate & drop pending blockEntityNbts while real blocks remain so world saves never log DUMMY warnings
        for (BlockPos bePos : new ArrayList<>(chunk.getBlockEntityPositions())) {
            chunk.getBlockEntity(bePos, WorldChunk.CreationType.CHECK);
            chunk.removeBlockEntity(bePos);
        }
        ChunkSection[] sections = chunk.getSectionArray();
        for (int i = 0; i < sections.length; i++) {
            ChunkSection existing = sections[i];
            if (existing == null) continue;
            // Preserve the existing biome container so hidden/restored chunks never lose their real biomes
            PalettedContainer<BlockState> emptyBlocks = new PalettedContainer<>(
                    Block.STATE_IDS, Blocks.AIR.getDefaultState(), PalettedContainer.PaletteProvider.BLOCK_STATE);
            sections[i] = new ChunkSection(emptyBlocks, existing.getBiomeContainer());
        }
        chunk.clear();
        Heightmap.populateHeightmaps(chunk, EnumSet.allOf(Heightmap.Type.class));
        chunk.setNeedsSaving(true);

        ChunkPos pos = chunk.getPos();
        ServerLightingProvider lighting = world.getChunkManager().getLightingProvider();
        for (int i = 0; i < sections.length; i++) {
            lighting.setSectionStatus(ChunkSectionPos.from(pos, chunk.sectionIndexToCoord(i)), true);
        }
        if (!world.getChunkManager().chunkLoadingManager.getPlayersWatchingChunk(pos).isEmpty()) {
            lighting.enqueue(pos.x, pos.z)
                    .thenRunAsync(() -> sendChunkIfLoaded(world, pos), world.getServer())
                    .exceptionally(ex -> {
                        OnechunkMod.LOGGER.warn("Failed to sync cleared chunk {} in {}.", pos, world.getRegistryKey().getValue(), ex);
                        return null;
                    });
        }
    }

    private void saveSnapshot(ServerWorld world, WorldChunk chunk, Path path, WorldProgress progress) throws IOException {
        NbtCompound root = new NbtCompound();
        ChunkPos chunkPos = chunk.getPos();
        int bottomY = world.getBottomY();
        int height = world.getHeight();
        int[] positions = new int[4096];
        int[] stateIndexes = new int[4096];
        int blockCount = 0;

        Map<BlockState, Integer> paletteLookup = new HashMap<>();
        NbtList palette = new NbtList();
        int[] surfaceHeights = new int[256];
        int surfaceLavaBlocks = 0;
        int deepLavaBlocks = 0;
        int maxSurfaceLavaY = Integer.MIN_VALUE;
        int maxDeepLavaY = Integer.MIN_VALUE;
        int surfaceLavaSumX = 0, surfaceLavaSumZ = 0;
        int deepLavaSumX = 0, deepLavaSumZ = 0;
        int surfaceWaterBlocks = 0;
        int deepWaterBlocks = 0;
        int surfaceWaterSumX = 0, surfaceWaterSumZ = 0;

        boolean overworldScout = world.getRegistryKey() == World.OVERWORLD;
        if (overworldScout) {
            for (int localX = 0; localX < CHUNK_SIZE; localX++) {
                for (int localZ = 0; localZ < CHUNK_SIZE; localZ++) {
                    int h = chunk.sampleHeightmap(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, localX, localZ);
                    surfaceHeights[localX * CHUNK_SIZE + localZ] = Math.max(bottomY, h);
                }
            }
        }

        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (int localX = 0; localX < CHUNK_SIZE; localX++) {
            int x = chunkPos.getStartX() + localX;
            for (int localZ = 0; localZ < CHUNK_SIZE; localZ++) {
                int z = chunkPos.getStartZ() + localZ;
                int colSurface = overworldScout ? surfaceHeights[localX * CHUNK_SIZE + localZ] : bottomY;
                for (int y = bottomY; y < bottomY + height; y++) {
                    mutable.set(x, y, z);
                    BlockState state = chunk.getBlockState(mutable);
                    if (state.isAir()) {
                        continue;
                    }
                    if (overworldScout) {
                        if (state.getFluidState().isIn(FluidTags.LAVA)) {
                            if (y >= colSurface - SURFACE_LAVA_DEPTH) {
                                surfaceLavaBlocks++;
                                surfaceLavaSumX += localX;
                                surfaceLavaSumZ += localZ;
                                if (y > maxSurfaceLavaY) maxSurfaceLavaY = y;
                            } else {
                                deepLavaBlocks++;
                                deepLavaSumX += localX;
                                deepLavaSumZ += localZ;
                                if (y > maxDeepLavaY) maxDeepLavaY = y;
                            }
                        } else if (state.getFluidState().isIn(FluidTags.WATER)) {
                            if (y >= colSurface - SURFACE_WATER_DEPTH) {
                                surfaceWaterBlocks++;
                                surfaceWaterSumX += localX;
                                surfaceWaterSumZ += localZ;
                            } else {
                                deepWaterBlocks++;
                            }
                        }
                    }

                    Integer stateIndex = paletteLookup.get(state);
                    if (stateIndex == null) {
                        stateIndex = palette.size();
                        paletteLookup.put(state, stateIndex);
                        palette.add(palette.size(), NbtHelper.fromBlockState(state));
                    }

                    if (blockCount == positions.length) {
                        int newCap = positions.length * 2;
                        positions = Arrays.copyOf(positions, newCap);
                        stateIndexes = Arrays.copyOf(stateIndexes, newCap);
                    }
                    positions[blockCount] = encodePosition(localX, y - bottomY, localZ);
                    stateIndexes[blockCount] = stateIndex;
                    blockCount++;
                }
            }
        }

        // Load pending blockEntityNbts so structure chests/spawners are serialized and removed from blockEntityNbts
        for (BlockPos bePos : new ArrayList<>(chunk.getBlockEntityPositions())) {
            chunk.getBlockEntity(bePos, WorldChunk.CreationType.CHECK);
        }

        NbtList blockEntities = new NbtList();
        boolean hasLootContainer = false;
        int lootPos = -1;
        int anyBePos = -1;
        RegistryWrapper.WrapperLookup registries = world.getRegistryManager();
        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            BlockPos bp = blockEntity.getPos();
            int localPacked = ChunkScout.packLocalXZ(bp.getX() - chunkPos.getStartX(), bp.getZ() - chunkPos.getStartZ());
            if (anyBePos < 0) anyBePos = localPacked;
            if (blockEntity instanceof LootableContainerBlockEntity || blockEntity instanceof MobSpawnerBlockEntity) {
                hasLootContainer = true;
                if (lootPos < 0) lootPos = localPacked;
            }
            blockEntities.add(blockEntities.size(), blockEntity.createNbtWithIdentifyingData(registries));
        }
        if (lootPos < 0 && anyBePos >= 0) {
            lootPos = anyBePos;
        }

        // Preserve non-player entities inside the closed chunk so villagers/animals/item frames are not lost
        Box chunkBox = new Box(chunkPos.getStartX(), bottomY, chunkPos.getStartZ(), chunkPos.getStartX() + CHUNK_SIZE, bottomY + height, chunkPos.getStartZ() + CHUNK_SIZE);
        List<Entity> chunkEntities = world.getOtherEntities(null, chunkBox, e -> !(e instanceof PlayerEntity) && !e.isRemoved());
        List<Entity> savedEntities = new ArrayList<>(chunkEntities.size());
        NbtList entitiesNbt = new NbtList();
        for (Entity entity : chunkEntities) {
            NbtCompound entityNbt = new NbtCompound();
            if (entity.saveSelfNbt(entityNbt)) {
                entitiesNbt.add(entitiesNbt.size(), entityNbt);
                savedEntities.add(entity);
            }
        }

        if (overworldScout) {
            int[] sortedHeights = surfaceHeights.clone();
            Arrays.sort(sortedHeights);
            int medianSurfaceY = sortedHeights[sortedHeights.length / 2];
            boolean hasSurfaceLava = surfaceLavaBlocks >= SURFACE_LAVA_MIN_BLOCKS;
            boolean hasDeepLava = !hasSurfaceLava && deepLavaBlocks >= DEEP_LAVA_MIN_BLOCKS;
            int lavaY = hasSurfaceLava ? maxSurfaceLavaY : (hasDeepLava ? maxDeepLavaY : Integer.MIN_VALUE);
            int lavaPos = hasSurfaceLava
                    ? ChunkScout.packLocalXZ(surfaceLavaSumX / surfaceLavaBlocks, surfaceLavaSumZ / surfaceLavaBlocks)
                    : (hasDeepLava ? ChunkScout.packLocalXZ(deepLavaSumX / deepLavaBlocks, deepLavaSumZ / deepLavaBlocks) : -1);
            boolean hasSurfaceWater = surfaceWaterBlocks >= SURFACE_WATER_MIN_BLOCKS;
            boolean hasDeepWater = !hasSurfaceWater && deepWaterBlocks >= DEEP_WATER_MIN_BLOCKS;
            int waterPos = hasSurfaceWater
                    ? ChunkScout.packLocalXZ(surfaceWaterSumX / surfaceWaterBlocks, surfaceWaterSumZ / surfaceWaterBlocks)
                    : -1;
            String biomeId = sampleBiomeId(world, chunkPos.x, chunkPos.z, medianSurfaceY);

            ChunkScout scout = new ChunkScout(
                    biomeId, medianSurfaceY, hasSurfaceWater, hasDeepWater,
                    hasSurfaceLava, hasDeepLava, lavaY, !blockEntities.isEmpty(), hasLootContainer,
                    ChunkScout.CURRENT_SCOUT_VERSION, waterPos, lavaPos, lootPos
            );
            NbtCompound scoutNbt = new NbtCompound();
            scoutNbt.putString("biomeId", scout.biomeId);
            scoutNbt.putInt("surfaceY", scout.surfaceY);
            scoutNbt.putBoolean("hasWater", scout.hasWater);
            scoutNbt.putBoolean("hasLava", scout.hasLava);
            scoutNbt.putBoolean("hasSurfaceWater", scout.hasSurfaceWater);
            scoutNbt.putBoolean("hasDeepWater", scout.hasDeepWater);
            scoutNbt.putBoolean("hasSurfaceLava", scout.hasSurfaceLava);
            scoutNbt.putBoolean("hasDeepLava", scout.hasDeepLava);
            scoutNbt.putInt("lavaY", scout.lavaY);
            scoutNbt.putBoolean("hasBlockEntity", scout.hasBlockEntity);
            scoutNbt.putBoolean("hasLootContainer", scout.hasLootContainer);
            scoutNbt.putInt("scoutVersion", scout.scoutVersion);
            scoutNbt.putInt("waterPos", scout.waterPos);
            scoutNbt.putInt("lavaPos", scout.lavaPos);
            scoutNbt.putInt("lootPos", scout.lootPos);
            root.put("scout", scoutNbt);
            if (isNearOpenChunkManhattan1(progress, chunkPos.x, chunkPos.z)) {
                progress.scoutCache.put(WorldProgress.chunkKey(chunkPos.x, chunkPos.z), scout);
            }
        }

        root.putInt("version", SNAPSHOT_VERSION);
        root.putInt("chunkX", chunkPos.x);
        root.putInt("chunkZ", chunkPos.z);
        root.putInt("bottomY", bottomY);
        root.putInt("height", height);
        root.putIntArray("positions", Arrays.copyOf(positions, blockCount));
        root.putIntArray("states", Arrays.copyOf(stateIndexes, blockCount));
        root.put("palette", palette);
        root.put("blockEntities", blockEntities);
        root.put("entities", entitiesNbt);

        AtomicFileUtil.writeWithTemp(path, tmp -> NbtIo.writeCompressed(root, tmp), false);

        // Only remove entities that were actually serialized after the snapshot was atomically written to disk
        for (Entity entity : savedEntities) {
            if (!entity.isRemoved()) {
                entity.discard();
            }
        }
    }

    private void captureScout(ServerWorld world, WorldChunk chunk, WorldProgress progress, boolean force) {
        if (world.getRegistryKey() != World.OVERWORLD) {
            return;
        }
        ChunkPos pos = chunk.getPos();
        String key = WorldProgress.chunkKey(pos.x, pos.z);
        ChunkScout existing = progress.scoutCache.get(key);
        if (!force && existing != null && existing.isRealScan()) {
            return;
        }

        int bottomY = world.getBottomY();
        int[] heights = new int[256];
        for (int lx = 0; lx < CHUNK_SIZE; lx++) {
            for (int lz = 0; lz < CHUNK_SIZE; lz++) {
                heights[lx * CHUNK_SIZE + lz] = Math.max(bottomY, chunk.sampleHeightmap(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, lx, lz));
            }
        }
        Arrays.sort(heights);
        int medianY = heights[heights.length / 2];

        boolean hasLoot = false;
        int lootPos = -1;
        int anyBePos = -1;
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            BlockPos bp = be.getPos();
            int localPacked = ChunkScout.packLocalXZ(bp.getX() - pos.getStartX(), bp.getZ() - pos.getStartZ());
            if (anyBePos < 0) anyBePos = localPacked;
            if (be instanceof LootableContainerBlockEntity || be instanceof MobSpawnerBlockEntity) {
                hasLoot = true;
                if (lootPos < 0) lootPos = localPacked;
            }
        }
        if (lootPos < 0 && anyBePos >= 0) {
            lootPos = anyBePos;
        }
        String biomeId = sampleBiomeId(world, pos.x, pos.z, medianY);
        progress.scoutCache.put(key, new ChunkScout(
                biomeId,
                medianY,
                existing != null && existing.hasSurfaceWater,
                existing != null && existing.hasDeepWater,
                existing != null && existing.hasSurfaceLava,
                existing != null && existing.hasDeepLava,
                existing != null ? existing.lavaY : Integer.MIN_VALUE,
                !chunk.getBlockEntities().isEmpty(),
                hasLoot,
                ChunkScout.CURRENT_SCOUT_VERSION,
                existing != null ? existing.waterPos : -1,
                existing != null ? existing.lavaPos : -1,
                lootPos
        ));
    }

    private String sampleBiomeId(ServerWorld world, int chunkX, int chunkZ, int surfaceY) {
        int bx = (chunkX * 16 + 8) >> 2;
        int by = Math.max(world.getBottomY(), Math.min(world.getTopY() - 1, surfaceY)) >> 2;
        int bz = (chunkZ * 16 + 8) >> 2;
        return world.getChunkManager().getChunkGenerator().getBiomeSource()
                .getBiome(bx, by, bz, world.getChunkManager().getNoiseConfig().getMultiNoiseSampler())
                .getKey()
                .map(key -> key.getValue().toString())
                .orElse("");
    }

    private void restoreSnapshot(ServerWorld world, WorldChunk chunk, Path path) throws IOException {
        NbtCompound root = NbtIo.readCompressed(path, NbtSizeTracker.of(MAX_SNAPSHOT_NBT_BYTES));
        int bottomY = root.getInt("bottomY");
        int[] positions = root.getIntArray("positions");
        int[] stateIndexes = root.getIntArray("states");
        NbtList palette = root.getList("palette", NbtElement.COMPOUND_TYPE);

        RegistryWrapper.Impl<Block> blockLookup = world.getRegistryManager().getWrapperOrThrow(RegistryKeys.BLOCK);
        BlockState[] decodedPalette = new BlockState[palette.size()];
        for (int i = 0; i < palette.size(); i++) {
            decodedPalette[i] = NbtHelper.toBlockState(blockLookup, palette.getCompound(i));
        }

        ChunkSection[] sections = chunk.getSectionArray();
        int count = Math.min(positions.length, stateIndexes.length);
        for (int i = 0; i < count; i++) {
            int stateIndex = stateIndexes[i];
            if (stateIndex < 0 || stateIndex >= decodedPalette.length) continue;
            int encoded = positions[i];
            int localX = encoded & 15;
            int localZ = (encoded >> 4) & 15;
            int y = bottomY + (encoded >> 8);
            int sectionIdx = chunk.getSectionIndex(y);
            if (sectionIdx < 0 || sectionIdx >= sections.length) continue;
            ChunkSection section = sections[sectionIdx];
            if (section == null) continue;
            section.setBlockState(localX, y & 15, localZ, decodedPalette[stateIndex], false);
        }

        for (ChunkSection section : sections) {
            if (section != null) {
                section.calculateCounts();
            }
        }
        Heightmap.populateHeightmaps(chunk, EnumSet.allOf(Heightmap.Type.class));

        RegistryWrapper.WrapperLookup registries = world.getRegistryManager();
        NbtList blockEntities = root.getList("blockEntities", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < blockEntities.size(); i++) {
            NbtCompound blockEntityNbt = blockEntities.getCompound(i);
            BlockPos pos = BlockEntity.posFromNbt(blockEntityNbt);
            BlockState state = chunk.getBlockState(pos);
            if (!state.hasBlockEntity()) continue;
            BlockEntity blockEntity = BlockEntity.createFromNbt(pos, state, blockEntityNbt, registries);
            if (blockEntity != null) {
                chunk.setBlockEntity(blockEntity);
            }
        }

        if (root.contains("entities", NbtElement.LIST_TYPE)) {
            NbtList entitiesNbt = root.getList("entities", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < entitiesNbt.size(); i++) {
                NbtCompound entityNbt = entitiesNbt.getCompound(i);
                EntityType.getEntityFromNbt(entityNbt, world).ifPresent(world::tryLoadEntity);
            }
        }

        chunk.setNeedsSaving(true);
        scheduleRestoredChunkSync(world, chunk);
    }

    private void scheduleRestoredChunkSync(ServerWorld world, WorldChunk chunk) {
        ChunkPos pos = chunk.getPos();
        ChunkSection[] sections = chunk.getSectionArray();
        ServerLightingProvider lighting = world.getChunkManager().getLightingProvider();
        // Update section readiness and run initializeLight before light() so LightStorage allocates nibble arrays first
        for (int i = 0; i < sections.length; i++) {
            boolean empty = sections[i] == null || sections[i].isEmpty();
            lighting.setSectionStatus(ChunkSectionPos.from(pos, chunk.sectionIndexToCoord(i)), empty);
        }
        lighting.initializeLight(chunk, false)
                .thenComposeAsync(c -> {
                    if (!world.getServer().isRunning() || !world.getChunkManager().isChunkLoaded(pos.x, pos.z)) {
                        return CompletableFuture.completedFuture(c);
                    }
                    return lighting.light(c, false);
                }, world.getServer())
                .thenRunAsync(() -> sendChunkIfLoaded(world, pos), world.getServer())
                .exceptionally(ex -> {
                    OnechunkMod.LOGGER.warn("Failed to relight restored chunk {} in {}.", pos, world.getRegistryKey().getValue(), ex);
                    return null;
                });
    }

    private void sendChunkIfLoaded(ServerWorld world, ChunkPos pos) {
        if (!world.getChunkManager().isChunkLoaded(pos.x, pos.z)) {
            return;
        }
        List<ServerPlayerEntity> watchers = world.getChunkManager().chunkLoadingManager.getPlayersWatchingChunk(pos);
        if (watchers.isEmpty()) {
            return;
        }
        WorldChunk loaded = world.getChunk(pos.x, pos.z);
        ChunkDataS2CPacket packet = new ChunkDataS2CPacket(loaded, world.getLightingProvider(), null, null);
        for (ServerPlayerEntity watcher : watchers) {
            watcher.networkHandler.sendPacket(packet);
        }
    }

    private int[] parseSnapshotFileName(String fileName) {
        if (!fileName.endsWith(".nbt.gz")) {
            return null;
        }
        String chunkName = fileName.substring(0, fileName.length() - ".nbt.gz".length());
        int separator = chunkName.lastIndexOf('_');
        if (separator <= 0 || separator >= chunkName.length() - 1) {
            return null;
        }
        try {
            return new int[]{
                    Integer.parseInt(chunkName.substring(0, separator)),
                    Integer.parseInt(chunkName.substring(separator + 1))
            };
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private boolean enabledFor(ServerWorld world) {
        return world != null && enabled(world.getServer()) && isSupportedWorld(world);
    }

    private boolean enabled(MinecraftServer server) {
        return server != null
                && configManager.getConfig().enabled
                && configManager.getConfig().voidChunkMode
                && !storageManager.getProgress().challengeCompleted;
    }

    private boolean isSupportedWorld(ServerWorld world) {
        RegistryKey<World> key = world.getRegistryKey();
        return key == World.OVERWORLD || key == World.NETHER;
    }

    private List<ServerWorld> supportedWorlds(MinecraftServer server) {
        List<ServerWorld> list = new ArrayList<>(2);
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        if (overworld != null) list.add(overworld);
        ServerWorld nether = server.getWorld(World.NETHER);
        if (nether != null) list.add(nether);
        return list;
    }

    private int[] nearestOpenChunk(ServerWorld world, WorldProgress progress, int chunkX, int chunkZ) {
        int[] best = new int[]{progress.centerChunkX, progress.centerChunkZ};
        long bestDistance = Long.MAX_VALUE;
        for (String key : progress.openChunks) {
            int[] ow = WorldProgress.parseChunkKeyOrNull(key);
            if (ow == null) continue;
            if (world.getRegistryKey() == World.NETHER) {
                for (int[] nc : progress.netherChunksForOverworldChunk(ow[0], ow[1])) {
                    long dx = nc[0] - chunkX;
                    long dz = nc[1] - chunkZ;
                    long dist = dx * dx + dz * dz;
                    if (dist < bestDistance) {
                        bestDistance = dist;
                        best = nc;
                    }
                }
            } else {
                long dx = ow[0] - chunkX;
                long dz = ow[1] - chunkZ;
                long dist = dx * dx + dz * dz;
                if (dist < bestDistance) {
                    bestDistance = dist;
                    best = ow;
                }
            }
        }
        return best;
    }

    private BlockPos safeTopPosition(ServerWorld world, int chunkX, int chunkZ) {
        int startX = chunkX * CHUNK_SIZE;
        int startZ = chunkZ * CHUNK_SIZE;
        if (world.getRegistryKey() == World.NETHER) {
            int[][] offsets = {{8, 8}, {4, 4}, {12, 4}, {4, 12}, {12, 12}};
            for (int[] off : offsets) {
                int x = startX + off[0];
                int z = startZ + off[1];
                for (int y = 120; y >= 32; y--) {
                    BlockPos feet = new BlockPos(x, y, z);
                    BlockPos head = feet.up();
                    BlockPos floor = feet.down();
                    if (isSafeAir(world, feet) && isSafeAir(world, head) && isSafeFloor(world, floor)) {
                        return feet;
                    }
                }
            }
            // Fallback safe 3x3 platform so a player never spawns in lava or solid netherrack
            BlockPos platformCenter = new BlockPos(startX + 8, 64, startZ + 8);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos floor = platformCenter.add(dx, -1, dz);
                    if (!isSafeFloor(world, floor)) {
                        world.setBlockState(floor, Blocks.NETHERRACK.getDefaultState(), Block.NOTIFY_LISTENERS);
                    }
                    world.setBlockState(platformCenter.add(dx, 0, dz), Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
                    world.setBlockState(platformCenter.add(dx, 1, dz), Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
                }
            }
            return platformCenter;
        }

        int[][] offsets = {{8, 8}, {4, 4}, {12, 4}, {4, 12}, {12, 12}};
        for (int[] off : offsets) {
            int x = startX + off[0];
            int z = startZ + off[1];
            int topY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (topY <= world.getBottomY() + 1) continue;
            BlockPos feet = new BlockPos(x, topY, z);
            if (isSafeFloor(world, feet.down()) && isSafeAir(world, feet) && isSafeAir(world, feet.up())) {
                return feet;
            }
        }
        int cx = startX + 8;
        int cz = startZ + 8;
        int fallbackY = Math.max(world.getBottomY() + 2, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, cx, cz));
        BlockPos fallback = new BlockPos(cx, fallbackY, cz);
        if (!isSafeFloor(world, fallback.down())) {
            world.setBlockState(fallback.down(), Blocks.COBBLESTONE.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        return fallback;
    }

    private boolean isSafeAir(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.isAir() && state.getFluidState().isEmpty();
    }

    private boolean isSafeFloor(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return !state.isAir()
                && state.getFluidState().isEmpty()
                && !state.isOf(Blocks.MAGMA_BLOCK)
                && !state.isOf(Blocks.FIRE)
                && !state.isOf(Blocks.SOUL_FIRE)
                && !state.isOf(Blocks.CAMPFIRE)
                && !state.isOf(Blocks.SOUL_CAMPFIRE)
                && !state.isOf(Blocks.CACTUS)
                && !state.isOf(Blocks.SWEET_BERRY_BUSH);
    }

    private int encodePosition(int localX, int yOffset, int localZ) {
        return (yOffset << 8) | (localZ << 4) | localX;
    }

    private Path snapshotPath(ServerWorld world, int chunkX, int chunkZ) {
        return snapshotDirectory(world.getServer(), world.getRegistryKey(), SNAPSHOT_DIRECTORY)
                .resolve(chunkX + "_" + chunkZ + ".nbt.gz");
    }

    private Path legacySnapshotPath(ServerWorld world, int chunkX, int chunkZ) {
        return snapshotDirectory(world.getServer(), world.getRegistryKey(), LEGACY_SNAPSHOT_DIRECTORY)
                .resolve(chunkX + "_" + chunkZ + ".nbt.gz");
    }

    private Path snapshotDirectory(MinecraftServer server, RegistryKey<World> key, String rootName) {
        String dim = key == World.NETHER ? "the_nether" : "overworld";
        return Objects.requireNonNull(server, "server")
                .getSavePath(WorldSavePath.ROOT)
                .resolve(rootName)
                .resolve(dim);
    }

    private record PendingRestore(
            RegistryKey<World> dimension,
            int chunkX,
            int chunkZ,
            Path target,
            Path primary,
            Path legacy
    ) {
        String dedupeKey() {
            return dimension.getValue() + ":" + chunkX + "," + chunkZ;
        }
    }
}
