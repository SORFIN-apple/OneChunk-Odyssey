package com.onechunk.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.onechunk.OnechunkMod;
import com.onechunk.config.OnechunkConfig;
import com.onechunk.progress.WorldProgress;
import net.minecraft.block.BlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public class StorageManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "onechunk_progress.json";
    private static final String LEGACY_FILE_NAME = "chunkbound_progress.json";
    private static final int RECOVERY_SEARCH_RADIUS_CHUNKS = 3;

    private WorldProgress progress = new WorldProgress();

    public void load(MinecraftServer server, OnechunkConfig config) {
        progress = new WorldProgress();
        Path path = progressPath(server);
        Path source = Files.exists(path) ? path : legacyProgressPath(server);
        if (Files.exists(source)) {
            try (Reader reader = Files.newBufferedReader(source)) {
                WorldProgress loaded = GSON.fromJson(reader, WorldProgress.class);
                progress = loaded == null ? new WorldProgress() : loaded;
                if (source != path) {
                    OnechunkMod.LOGGER.info("Migrated legacy {} to {}.", LEGACY_FILE_NAME, FILE_NAME);
                }
            } catch (Exception exception) {
                OnechunkMod.LOGGER.error("Failed to load Onechunk world progress. Starting fresh.", exception);
                progress = new WorldProgress();
            }
        }
        progress.normalize();
        if (progress.initialized) {
            progress.initializeChunkBoundsFromCenter();
        }
    }

    public void initializeFromSpawn(MinecraftServer server, OnechunkConfig config) {
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        BlockPos spawn = overworld == null ? BlockPos.ORIGIN : overworld.getSpawnPos();
        int spawnChunkX = ChunkSectionPos.getSectionCoord(spawn.getX());
        int spawnChunkZ = ChunkSectionPos.getSectionCoord(spawn.getZ());
        if (overworld != null) {
            BlockPos safe = findSafeSpawnPosition(overworld, spawnChunkX, spawnChunkZ, RECOVERY_SEARCH_RADIUS_CHUNKS);
            if (safe != null) {
                spawnChunkX = ChunkSectionPos.getSectionCoord(safe.getX());
                spawnChunkZ = ChunkSectionPos.getSectionCoord(safe.getZ());
                overworld.setSpawnPos(safe, 0.0F);
            }
        }
        progress.reset(config.startingRadiusChunks, spawnChunkX * 16 + 8, spawnChunkZ * 16 + 8);
    }

    public boolean initializeFromPlayerIfNeeded(MinecraftServer server, OnechunkConfig config, ServerPlayerEntity player) {
        if (player == null || player.getWorld().getRegistryKey() != World.OVERWORLD || progress.initialized) {
            return false;
        }

        ServerWorld world = player.getServerWorld();
        int playerChunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int playerChunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        BlockPos safe = findSafeSpawnPosition(world, playerChunkX, playerChunkZ, RECOVERY_SEARCH_RADIUS_CHUNKS);
        if (safe != null) {
            playerChunkX = ChunkSectionPos.getSectionCoord(safe.getX());
            playerChunkZ = ChunkSectionPos.getSectionCoord(safe.getZ());
        } else {
            int y = Math.max(world.getBottomY() + 2, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, playerChunkX * 16 + 8, playerChunkZ * 16 + 8) + 1);
            safe = new BlockPos(playerChunkX * 16 + 8, y, playerChunkZ * 16 + 8);
        }
        progress.reset(config.startingRadiusChunks, playerChunkX * 16 + 8, playerChunkZ * 16 + 8);
        world.setSpawnPos(safe, 0.0F);
        save(server);
        return true;
    }

    public boolean alignFreshStartToPlayer(MinecraftServer server, OnechunkConfig config, ServerPlayerEntity player) {
        if (player == null || player.getWorld().getRegistryKey() != World.OVERWORLD || !isFreshStart()) {
            return false;
        }

        ServerWorld world = player.getServerWorld();
        int playerChunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int playerChunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        if (progress.isChunkOpen(playerChunkX, playerChunkZ) && hasSurface(world, playerChunkX, playerChunkZ)) {
            return false;
        }

        BlockPos safe = findSafeSpawnPosition(world, playerChunkX, playerChunkZ, RECOVERY_SEARCH_RADIUS_CHUNKS);
        if (safe != null) {
            playerChunkX = ChunkSectionPos.getSectionCoord(safe.getX());
            playerChunkZ = ChunkSectionPos.getSectionCoord(safe.getZ());
        } else {
            int y = Math.max(world.getBottomY() + 2, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, playerChunkX * 16 + 8, playerChunkZ * 16 + 8) + 1);
            safe = new BlockPos(playerChunkX * 16 + 8, y, playerChunkZ * 16 + 8);
        }
        progress.reset(config.startingRadiusChunks, playerChunkX * 16 + 8, playerChunkZ * 16 + 8);
        world.setSpawnPos(safe, 0.0F);
        save(server);
        return true;
    }

    public void save(MinecraftServer server) {
        if (server == null) {
            return;
        }
        try {
            Path path = progressPath(server);
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(progress, writer);
            }
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to save Onechunk world progress.", exception);
        }
    }

    public WorldProgress getProgress() {
        return progress;
    }

    private Path progressPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(FILE_NAME);
    }

    private Path legacyProgressPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(LEGACY_FILE_NAME);
    }

    private boolean isFreshStart() {
        return progress.initialized
                && !progress.welcomeShown
                && progress.pendingChunks == 0
                && progress.completedQuests.isEmpty()
                && progress.questProgress.isEmpty()
                && progress.openChunkCount() == 1;
    }

    private boolean hasSurface(ServerWorld world, int chunkX, int chunkZ) {
        return findSafeSpawnPositionInChunk(world, chunkX, chunkZ) != null;
    }

    private BlockPos findSafeSpawnPosition(ServerWorld world, int centerChunkX, int centerChunkZ, int radius) {
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    BlockPos candidate = findSafeSpawnPositionInChunk(world, centerChunkX + dx, centerChunkZ + dz);
                    if (candidate != null) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    private BlockPos findSafeSpawnPositionInChunk(ServerWorld world, int chunkX, int chunkZ) {
        int startX = chunkX * 16;
        int startZ = chunkZ * 16;
        int[][] offsets = {{8, 8}, {4, 4}, {12, 4}, {4, 12}, {12, 12}, {8, 4}, {8, 12}, {4, 8}, {12, 8}};
        for (int[] off : offsets) {
            int x = startX + off[0];
            int z = startZ + off[1];
            int topY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (topY <= world.getBottomY() + 1) {
                continue;
            }
            BlockPos ground = new BlockPos(x, topY - 1, z);
            BlockState groundState = world.getBlockState(ground);
            if (groundState.isAir() || !groundState.getFluidState().isEmpty()) {
                continue;
            }
            BlockPos feet = ground.up();
            if (world.getBlockState(feet).isAir() && world.getBlockState(feet.up()).isAir()) {
                return feet;
            }
        }
        return null;
    }
}
