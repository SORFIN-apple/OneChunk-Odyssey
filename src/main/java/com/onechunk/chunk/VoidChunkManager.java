package com.onechunk.chunk;

import com.onechunk.OnechunkMod;
import com.onechunk.config.ConfigManager;
import com.onechunk.progress.ChunkScout;
import com.onechunk.progress.WorldProgress;
import com.onechunk.storage.StorageManager;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class VoidChunkManager {
    private static final int CHUNK_SIZE = 16;
    private static final int STARTUP_HIDE_RADIUS_CHUNKS = 4;
    private static final int SNAPSHOT_VERSION = 3;
    private static final int RESTORE_FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
    private static final String SNAPSHOT_DIRECTORY = "onechunk_hidden_chunks";
    private static final String LEGACY_SNAPSHOT_DIRECTORY = "chunkbound_hidden_chunks";

    private final ConfigManager configManager;
    private final StorageManager storageManager;

    public VoidChunkManager(ConfigManager configManager, StorageManager storageManager) {
        this.configManager = configManager;
        this.storageManager = storageManager;
    }

    public void hideGeneratedIfClosed(ServerWorld world, WorldChunk chunk) {
        if (!enabledFor(world)) {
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
            if (!Files.exists(snapshot) && !Files.exists(legacy)) {
                saveSnapshot(world, chunk, snapshot, progress);
            } else {
                captureScout(world, chunk, progress, false);
            }
            clearChunkDirect(world, chunk);
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to void generated chunk {} in {}.", pos, world.getRegistryKey().getValue(), exception);
        }
    }

    public void hideClosedChunksNearStart(MinecraftServer server) {
        if (!enabled(server)) {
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
                WorldChunk chunk = overworld.getChunk(cx, cz);
                if (progress.isChunkOpen(cx, cz)) {
                    captureScout(overworld, chunk, progress, false);
                } else {
                    hideGeneratedIfClosed(overworld, chunk);
                }
            }
        }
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

    public void materializeAllSnapshots(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerWorld world : supportedWorlds(server)) {
            for (Path dir : snapshotDirectories(server, world.getRegistryKey())) {
                if (!Files.isDirectory(dir)) {
                    continue;
                }
                try (var paths = Files.list(dir)) {
                    paths.filter(Files::isRegularFile).forEach(path -> materializeSnapshotFile(world, path));
                } catch (Exception exception) {
                    OnechunkMod.LOGGER.error("Failed to restore hidden chunk snapshots from {}.", dir, exception);
                }
            }
        }
    }

    public void ensurePlayerInsideOpenChunk(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        ServerWorld world = player.getServerWorld();
        if (!enabled(server) || !isSupportedWorld(world)) {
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
        BlockPos target = safeTopPosition(world, nearest[0], nearest[1]);
        player.teleport(world, target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, player.getYaw(), player.getPitch());
    }

    public boolean ensureScoutForFrontier(MinecraftServer server) {
        if (server == null || !configManager.getConfig().scoutEnabled) {
            return false;
        }
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        WorldProgress progress = storageManager.getProgress();
        if (overworld == null || !progress.initialized) {
            return false;
        }

        int beforeSize = progress.scoutCache.size();
        boolean changed = false;
        // Keep scout cache strictly scoped to open chunks + immediate frontier neighbors
        java.util.Set<String> keepKeys = new java.util.HashSet<>();
        int[] offsets = {-1, 0, 1};
        for (String key : new ArrayList<>(progress.openChunks)) {
            keepKeys.add(key);
            int[] c = WorldProgress.parseChunkKey(key);
            for (int dx : offsets) {
                for (int dz : offsets) {
                    if (Math.abs(dx) + Math.abs(dz) != 1) {
                        continue;
                    }
                    int nx = c[0] + dx;
                    int nz = c[1] + dz;
                    String nKey = WorldProgress.chunkKey(nx, nz);
                    keepKeys.add(nKey);
                    if (!progress.scoutCache.containsKey(nKey)) {
                        ChunkScout fromSnapshot = readScoutFromSnapshot(overworld, nx, nz);
                        if (fromSnapshot != null) {
                            progress.scoutCache.put(nKey, fromSnapshot);
                        } else {
                            String biomeId = sampleBiomeId(overworld, nx, nz);
                            progress.scoutCache.put(nKey, new ChunkScout(biomeId, 64, false, false, false, "overworld"));
                        }
                        changed = true;
                    }
                }
            }
            if (!progress.scoutCache.containsKey(key)) {
                String biomeId = sampleBiomeId(overworld, c[0], c[1]);
                progress.scoutCache.put(key, new ChunkScout(biomeId, 64, false, false, false, "overworld"));
                changed = true;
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
            NbtCompound root = NbtIo.readCompressed(target, NbtSizeTracker.ofUnlimitedBytes());
            if (!root.contains("scout", NbtElement.COMPOUND_TYPE)) {
                return null;
            }
            NbtCompound s = root.getCompound("scout");
            return new ChunkScout(
                    s.getString("biomeId"),
                    s.getInt("surfaceY"),
                    s.getBoolean("hasWater"),
                    s.getBoolean("hasLava"),
                    s.getBoolean("hasBlockEntity"),
                    "overworld"
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean isNearOpenChunk(WorldProgress progress, int chunkX, int chunkZ, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (progress.isChunkOpen(chunkX + dx, chunkZ + dz)) {
                    return true;
                }
            }
        }
        return false;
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
        try {
            WorldChunk chunk = world.getChunk(chunkX, chunkZ);
            restoreSnapshot(world, chunk, target);
            Files.deleteIfExists(primary);
            Files.deleteIfExists(legacy);
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to materialize chunk {},{} in {}.", chunkX, chunkZ, world.getRegistryKey().getValue(), exception);
        }
    }

    private void clearChunkDirect(ServerWorld world, WorldChunk chunk) {
        for (BlockPos bePos : new ArrayList<>(chunk.getBlockEntityPositions())) {
            chunk.removeBlockEntity(bePos);
        }
        Registry<Biome> biomeRegistry = world.getRegistryManager().get(RegistryKeys.BIOME);
        ChunkSection[] sections = chunk.getSectionArray();
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new ChunkSection(biomeRegistry);
        }
        chunk.clear();
        Heightmap.populateHeightmaps(chunk, EnumSet.allOf(Heightmap.Type.class));
        chunk.setNeedsSaving(true);
    }

    private void saveSnapshot(ServerWorld world, WorldChunk chunk, Path path, WorldProgress progress) throws IOException {
        Files.createDirectories(path.getParent());

        NbtCompound root = new NbtCompound();
        ChunkPos chunkPos = chunk.getPos();
        int bottomY = world.getBottomY();
        int height = world.getHeight();
        List<Integer> positions = new ArrayList<>();
        List<Integer> stateIndexes = new ArrayList<>();
        Map<BlockState, Integer> paletteLookup = new HashMap<>();
        NbtList palette = new NbtList();
        boolean hasWater = false;
        boolean hasLava = false;
        int maxSurfaceY = bottomY;

        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (int localX = 0; localX < CHUNK_SIZE; localX++) {
            int x = chunkPos.getStartX() + localX;
            for (int localZ = 0; localZ < CHUNK_SIZE; localZ++) {
                int z = chunkPos.getStartZ() + localZ;
                for (int y = bottomY; y < bottomY + height; y++) {
                    mutable.set(x, y, z);
                    BlockState state = chunk.getBlockState(mutable);
                    if (state.isAir()) {
                        continue;
                    }
                    if (!hasWater && state.getFluidState().isIn(FluidTags.WATER)) {
                        hasWater = true;
                    }
                    if (!hasLava && state.getFluidState().isIn(FluidTags.LAVA)) {
                        hasLava = true;
                    }
                    if (y > maxSurfaceY && state.getFluidState().isEmpty()) {
                        maxSurfaceY = y;
                    }

                    Integer stateIndex = paletteLookup.get(state);
                    if (stateIndex == null) {
                        stateIndex = palette.size();
                        paletteLookup.put(state, stateIndex);
                        palette.add(palette.size(), NbtHelper.fromBlockState(state));
                    }

                    positions.add(encodePosition(localX, y - bottomY, localZ));
                    stateIndexes.add(stateIndex);
                }
            }
        }

        NbtList blockEntities = new NbtList();
        RegistryWrapper.WrapperLookup registries = world.getRegistryManager();
        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            blockEntities.add(blockEntities.size(), blockEntity.createNbtWithIdentifyingData(registries));
        }

        if (world.getRegistryKey() == World.OVERWORLD) {
            String biomeId = sampleBiomeId(world, chunkPos.x, chunkPos.z);
            ChunkScout scout = new ChunkScout(biomeId, maxSurfaceY, hasWater, hasLava, !blockEntities.isEmpty(), "overworld");
            NbtCompound scoutNbt = new NbtCompound();
            scoutNbt.putString("biomeId", scout.biomeId);
            scoutNbt.putInt("surfaceY", scout.surfaceY);
            scoutNbt.putBoolean("hasWater", scout.hasWater);
            scoutNbt.putBoolean("hasLava", scout.hasLava);
            scoutNbt.putBoolean("hasBlockEntity", scout.hasBlockEntity);
            root.put("scout", scoutNbt);
            if (isNearOpenChunk(progress, chunkPos.x, chunkPos.z, 2)) {
                progress.scoutCache.put(WorldProgress.chunkKey(chunkPos.x, chunkPos.z), scout);
            }
        }

        root.putInt("version", SNAPSHOT_VERSION);
        root.putInt("chunkX", chunkPos.x);
        root.putInt("chunkZ", chunkPos.z);
        root.putInt("bottomY", bottomY);
        root.putInt("height", height);
        root.putIntArray("positions", positions);
        root.putIntArray("states", stateIndexes);
        root.put("palette", palette);
        root.put("blockEntities", blockEntities);

        NbtIo.writeCompressed(root, path);
    }

    private void captureScout(ServerWorld world, WorldChunk chunk, WorldProgress progress, boolean force) {
        if (world.getRegistryKey() != World.OVERWORLD) {
            return;
        }
        ChunkPos pos = chunk.getPos();
        String key = WorldProgress.chunkKey(pos.x, pos.z);
        if (!force && progress.scoutCache.containsKey(key)) {
            return;
        }
        int cx = pos.getStartX() + 8;
        int cz = pos.getStartZ() + 8;
        int surfaceY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, cx, cz);
        String biomeId = sampleBiomeId(world, pos.x, pos.z);
        progress.scoutCache.put(key, new ChunkScout(
                biomeId,
                surfaceY,
                false,
                false,
                !chunk.getBlockEntities().isEmpty(),
                "overworld"
        ));
    }

    private String sampleBiomeId(ServerWorld world, int chunkX, int chunkZ) {
        int bx = (chunkX * 16 + 8) >> 2;
        int by = Math.max(world.getBottomY() + 64, 64) >> 2;
        int bz = (chunkZ * 16 + 8) >> 2;
        return world.getChunkManager().getChunkGenerator().getBiomeSource()
                .getBiome(bx, by, bz, world.getChunkManager().getNoiseConfig().getMultiNoiseSampler())
                .getKey()
                .map(key -> key.getValue().toString())
                .orElse("minecraft:plains");
    }

    private void restoreSnapshot(ServerWorld world, WorldChunk chunk, Path path) throws IOException {
        NbtCompound root = NbtIo.readCompressed(path, NbtSizeTracker.ofUnlimitedBytes());
        int bottomY = root.getInt("bottomY");
        int[] positions = root.getIntArray("positions");
        int[] stateIndexes = root.getIntArray("states");
        NbtList palette = root.getList("palette", NbtElement.COMPOUND_TYPE);

        RegistryWrapper.Impl<Block> blockLookup = world.getRegistryManager().getWrapperOrThrow(RegistryKeys.BLOCK);
        ChunkPos chunkPos = chunk.getPos();
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        int count = Math.min(positions.length, stateIndexes.length);
        for (int i = 0; i < count; i++) {
            int encoded = positions[i];
            int stateIndex = stateIndexes[i];
            if (stateIndex < 0 || stateIndex >= palette.size()) {
                continue;
            }
            int localX = encoded & 15;
            int localZ = (encoded >> 4) & 15;
            int y = bottomY + (encoded >> 8);
            mutable.set(chunkPos.getStartX() + localX, y, chunkPos.getStartZ() + localZ);
            BlockState state = NbtHelper.toBlockState(blockLookup, palette.getCompound(stateIndex));
            world.setBlockState(mutable, state, RESTORE_FLAGS);
        }

        RegistryWrapper.WrapperLookup registries = world.getRegistryManager();
        NbtList blockEntities = root.getList("blockEntities", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < blockEntities.size(); i++) {
            NbtCompound blockEntityNbt = blockEntities.getCompound(i);
            BlockPos pos = BlockEntity.posFromNbt(blockEntityNbt);
            BlockState state = world.getBlockState(pos);
            if (!state.hasBlockEntity()) {
                continue;
            }
            BlockEntity blockEntity = BlockEntity.createFromNbt(pos, state, blockEntityNbt, registries);
            if (blockEntity != null) {
                chunk.setBlockEntity(blockEntity);
                world.getChunkManager().markForUpdate(pos);
            }
        }
        chunk.setNeedsSaving(true);
    }

    private void materializeSnapshotFile(ServerWorld world, Path path) {
        String fileName = path.getFileName().toString();
        if (!fileName.endsWith(".nbt.gz")) {
            return;
        }
        String chunkName = fileName.substring(0, fileName.length() - ".nbt.gz".length());
        int separator = chunkName.lastIndexOf('_');
        if (separator <= 0 || separator >= chunkName.length() - 1) {
            return;
        }
        try {
            int chunkX = Integer.parseInt(chunkName.substring(0, separator));
            int chunkZ = Integer.parseInt(chunkName.substring(separator + 1));
            WorldChunk chunk = world.getChunk(chunkX, chunkZ);
            restoreSnapshot(world, chunk, path);
            Files.deleteIfExists(path);
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to restore snapshot {}.", path, exception);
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
            int[] ow = WorldProgress.parseChunkKey(key);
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
        int x = chunkX * CHUNK_SIZE + CHUNK_SIZE / 2;
        int z = chunkZ * CHUNK_SIZE + CHUNK_SIZE / 2;
        int y = Math.max(world.getBottomY() + 2, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) + 1);
        if (world.getRegistryKey() == World.NETHER && y >= 126) {
            y = 64;
        }
        return new BlockPos(x, y, z);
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

    private List<Path> snapshotDirectories(MinecraftServer server, RegistryKey<World> key) {
        return List.of(
                snapshotDirectory(server, key, SNAPSHOT_DIRECTORY),
                snapshotDirectory(server, key, LEGACY_SNAPSHOT_DIRECTORY)
        );
    }

    private Path snapshotDirectory(MinecraftServer server, RegistryKey<World> key, String rootName) {
        String dim = key == World.NETHER ? "the_nether" : "overworld";
        return Objects.requireNonNull(server, "server")
                .getSavePath(WorldSavePath.ROOT)
                .resolve(rootName)
                .resolve(dim);
    }
}
