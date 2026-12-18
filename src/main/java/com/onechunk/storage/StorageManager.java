package com.onechunk.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.onechunk.OnechunkMod;
import com.onechunk.config.OnechunkConfig;
import com.onechunk.progress.WorldProgress;
import com.onechunk.util.AtomicFileUtil;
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
import java.nio.file.Files;
import java.nio.file.Path;

public class StorageManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "onechunk_progress.json";
    private static final String LEGACY_FILE_NAME = "chunkbound_progress.json";
    private static final int RECOVERY_SEARCH_RADIUS_CHUNKS = 8;

    private WorldProgress progress = new WorldProgress();
    private boolean loadFailed;

    public void load(MinecraftServer server, OnechunkConfig config) {
        progress = new WorldProgress();
        loadFailed = false;
        Path path = progressPath(server);
        Path backup = AtomicFileUtil.backupPath(path);
        Path legacy = legacyProgressPath(server);
        boolean migrated = false;

        if (Files.exists(path)) {
            WorldProgress loaded = tryRead(path);
            if (loaded != null) {
                progress = loaded;
            } else if (Files.exists(backup) && (loaded = tryRead(backup)) != null) {
                OnechunkMod.LOGGER.warn("Recovered {} from backup {}.", FILE_NAME, backup.getFileName());
                progress = loaded;
            } else {
                // Fail-safe: never silently wipe an existing corrupted world save
                loadFailed = true;
                OnechunkMod.LOGGER.error("CRITICAL: Failed to load {} and backup. Auto-init/save paused to protect existing chunks.", FILE_NAME);
                return;
            }
        } else if (Files.exists(legacy)) {
            WorldProgress loaded = tryRead(legacy);
            if (loaded != null) {
                progress = loaded;
                migrated = true;
                OnechunkMod.LOGGER.info("Migrated legacy {} to {}.", LEGACY_FILE_NAME, FILE_NAME);
            } else {
                loadFailed = true;
                OnechunkMod.LOGGER.error("CRITICAL: Failed to load legacy {}. Auto-init/save paused.", LEGACY_FILE_NAME);
                return;
            }
        }

        progress.normalize();
        if (progress.initialized) {
            progress.initializeChunkBoundsFromCenter();
        }
        if (migrated) {
            save(server);
        }
    }

    public boolean isLoadFailed() {
        return loadFailed;
    }

    public void clearLoadFailed() {
        loadFailed = false;
    }

    private WorldProgress tryRead(Path file) {
        try (Reader reader = Files.newBufferedReader(file)) {
            return GSON.fromJson(reader, WorldProgress.class);
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to read progress file {}.", file, exception);
            return null;
        }
    }

    public void initializeFromSpawn(MinecraftServer server, OnechunkConfig config) {
        loadFailed = false;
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

    public boolean ensureAnchoredToPlayer(MinecraftServer server, OnechunkConfig config, ServerPlayerEntity player) {
        if (loadFailed || player == null || player.getWorld().getRegistryKey() != World.OVERWORLD) {
            return false;
        }
        boolean fresh = isFreshStart(config);
        if (progress.initialized && !fresh) {
            return false;
        }

        ServerWorld world = player.getServerWorld();
        int playerChunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int playerChunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        if (progress.initialized && progress.isChunkOpen(playerChunkX, playerChunkZ) && hasSurface(world, playerChunkX, playerChunkZ)) {
            return false;
        }

        BlockPos safe = findSafeSpawnPosition(world, playerChunkX, playerChunkZ, RECOVERY_SEARCH_RADIUS_CHUNKS);
        if (safe != null) {
            playerChunkX = ChunkSectionPos.getSectionCoord(safe.getX());
            playerChunkZ = ChunkSectionPos.getSectionCoord(safe.getZ());
        } else {
            int x = playerChunkX * 16 + 8;
            int z = playerChunkZ * 16 + 8;
            int y = Math.max(world.getBottomY() + 2, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) + 1);
            safe = new BlockPos(x, y, z);
        }
        progress.reset(config.startingRadiusChunks, playerChunkX * 16 + 8, playerChunkZ * 16 + 8);
        world.setSpawnPos(safe, 0.0F);
        save(server);
        return true;
    }

    public void save(MinecraftServer server) {
        if (server == null || loadFailed) {
            return;
        }
        try {
            Path path = progressPath(server);
            AtomicFileUtil.writeStringAtomic(path, GSON.toJson(progress), true);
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

    private boolean isFreshStart(OnechunkConfig config) {
        int side = Math.max(0, config.startingRadiusChunks) * 2 + 1;
        int expectedChunks = side * side;
        return progress.initialized
                && !progress.welcomeShown
                && progress.pendingChunks == 0
                && progress.completedQuests.isEmpty()
                && progress.questProgress.isEmpty()
                && progress.openChunkCount() == expectedChunks;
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
