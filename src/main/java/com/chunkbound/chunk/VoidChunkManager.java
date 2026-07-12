package com.chunkbound.chunk;

import com.chunkbound.ChunkboundMod;
import com.chunkbound.config.ConfigManager;
import com.chunkbound.progress.WorldProgress;
import com.chunkbound.storage.StorageManager;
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
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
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
    private static final int SNAPSHOT_VERSION = 3;
    private static final int RESTORE_FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;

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
        if (progress.isChunkOpen(pos.x, pos.z)) {
            return;
        }

        try {
            Path snapshot = snapshotPath(world.getServer(), pos.x, pos.z);
            if (!Files.exists(snapshot)) {
                saveSnapshot(world, chunk, snapshot);
            }
            clearChunkDirect(world, chunk);
        } catch (Exception exception) {
            ChunkboundMod.LOGGER.error("Failed to void generated Chunkbound chunk {}.", pos, exception);
        }
    }

    public void hideLoadedClosedChunks(MinecraftServer server) {
        if (!enabled(server)) {
            return;
        }

        ServerWorld world = server.getWorld(World.OVERWORLD);
        WorldProgress progress = storageManager.getProgress();
        if (world == null || !progress.initialized) {
            return;
        }

        progress.initializeChunkBoundsFromCenter();
        int radius = Math.max(2, Math.min(12, server.getPlayerManager().getViewDistance() + 2));
        for (int chunkX = progress.centerChunkX - radius; chunkX <= progress.centerChunkX + radius; chunkX++) {
            for (int chunkZ = progress.centerChunkZ - radius; chunkZ <= progress.centerChunkZ + radius; chunkZ++) {
                if (progress.isChunkOpen(chunkX, chunkZ) || !world.isChunkLoaded(ChunkPos.toLong(chunkX, chunkZ))) {
                    continue;
                }
                hideGeneratedIfClosed(world, world.getChunk(chunkX, chunkZ));
            }
        }
    }

    public void materialize(MinecraftServer server, int chunkX, int chunkZ) {
        if (!enabled(server)) {
            return;
        }

        ServerWorld world = server.getWorld(World.OVERWORLD);
        if (world == null) {
            return;
        }

        Path snapshot = snapshotPath(server, chunkX, chunkZ);
        if (!Files.exists(snapshot)) {
            return;
        }

        try {
            WorldChunk chunk = world.getChunk(chunkX, chunkZ);
            restoreSnapshot(world, chunk, snapshot);
            Files.deleteIfExists(snapshot);
        } catch (Exception exception) {
            ChunkboundMod.LOGGER.error("Failed to materialize Chunkbound chunk {},{}.", chunkX, chunkZ, exception);
        }
    }

    public void materializeAllSnapshots(MinecraftServer server) {
        if (server == null) {
            return;
        }

        ServerWorld world = server.getWorld(World.OVERWORLD);
        Path directory = snapshotsDirectory(server);
        if (world == null || !Files.isDirectory(directory)) {
            return;
        }

        try (var paths = Files.list(directory)) {
            paths.filter(Files::isRegularFile).forEach(path -> materializeSnapshotFile(world, path));
        } catch (Exception exception) {
            ChunkboundMod.LOGGER.error("Failed to restore Chunkbound hidden chunk snapshots.", exception);
        }
    }

    public void ensurePlayerInsideOpenChunk(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (!enabled(server) || player.getWorld().getRegistryKey() != World.OVERWORLD) {
            return;
        }

        WorldProgress progress = storageManager.getProgress();
        if (!progress.initialized) {
            return;
        }

        int chunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int chunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        progress.initializeChunkBoundsFromCenter();
        if (progress.isChunkOpen(chunkX, chunkZ)) {
            materialize(server, chunkX, chunkZ);
            return;
        }

        int[] nearest = nearestOpenChunk(progress, chunkX, chunkZ);
        BlockPos target = safeTopPosition(player.getServerWorld(), nearest[0], nearest[1]);
        player.teleport(player.getServerWorld(), target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, player.getYaw(), player.getPitch());
    }

    private void clearChunkDirect(ServerWorld world, WorldChunk chunk) {
        Registry<Biome> biomeRegistry = world.getRegistryManager().get(RegistryKeys.BIOME);
        ChunkSection[] sections = chunk.getSectionArray();
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new ChunkSection(biomeRegistry);
        }
        chunk.clear();
        Heightmap.populateHeightmaps(chunk, EnumSet.allOf(Heightmap.Type.class));
        chunk.setNeedsSaving(false);
    }

    private void saveSnapshot(ServerWorld world, WorldChunk chunk, Path path) throws IOException {
        Files.createDirectories(path.getParent());

        NbtCompound root = new NbtCompound();
        ChunkPos chunkPos = chunk.getPos();
        int bottomY = world.getBottomY();
        int height = world.getHeight();
        List<Integer> positions = new ArrayList<>();
        List<Integer> stateIndexes = new ArrayList<>();
        Map<BlockState, Integer> paletteLookup = new HashMap<>();
        NbtList palette = new NbtList();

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
            BlockEntity blockEntity = BlockEntity.createFromNbt(pos, state, blockEntityNbt, registries);
            if (blockEntity != null) {
                chunk.setBlockEntity(blockEntity);
                world.getChunkManager().markForUpdate(pos);
            }
        }

        chunk.setNeedsSaving(true);
    }

    private boolean enabledFor(ServerWorld world) {
        return world != null
                && enabled(world.getServer())
                && world.getRegistryKey() == World.OVERWORLD;
    }

    private boolean enabled(MinecraftServer server) {
        return server != null
                && configManager.getConfig().enabled
                && configManager.getConfig().voidChunkMode
                && !storageManager.getProgress().challengeCompleted;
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
            ChunkboundMod.LOGGER.error("Failed to restore Chunkbound hidden chunk snapshot {}.", path, exception);
        }
    }

    private int[] nearestOpenChunk(WorldProgress progress, int chunkX, int chunkZ) {
        int[] best = new int[]{progress.centerChunkX, progress.centerChunkZ};
        long bestDistance = Long.MAX_VALUE;
        for (String key : progress.openChunks) {
            int[] candidate = WorldProgress.parseChunkKey(key);
            long dx = candidate[0] - chunkX;
            long dz = candidate[1] - chunkZ;
            long distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    private BlockPos safeTopPosition(ServerWorld world, int chunkX, int chunkZ) {
        int x = chunkX * CHUNK_SIZE + CHUNK_SIZE / 2;
        int z = chunkZ * CHUNK_SIZE + CHUNK_SIZE / 2;
        int y = Math.max(world.getBottomY() + 2, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) + 1);
        return new BlockPos(x, y, z);
    }

    private int encodePosition(int localX, int yOffset, int localZ) {
        return (yOffset << 8) | (localZ << 4) | localX;
    }

    private Path snapshotPath(MinecraftServer server, int chunkX, int chunkZ) {
        return snapshotsDirectory(server).resolve(chunkX + "_" + chunkZ + ".nbt.gz");
    }

    private Path snapshotsDirectory(MinecraftServer server) {
        return Objects.requireNonNull(server, "server")
                .getSavePath(WorldSavePath.ROOT)
                .resolve("chunkbound_hidden_chunks")
                .resolve("overworld");
    }
}
