package com.chunkbound.storage;

import com.chunkbound.ChunkboundMod;
import com.chunkbound.config.ChunkboundConfig;
import com.chunkbound.progress.WorldProgress;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
    private static final String FILE_NAME = "chunkbound_progress.json";

    private WorldProgress progress = new WorldProgress();

    public void load(MinecraftServer server, ChunkboundConfig config) {
        progress = new WorldProgress();
        Path path = progressPath(server);
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                WorldProgress loaded = GSON.fromJson(reader, WorldProgress.class);
                progress = loaded == null ? new WorldProgress() : loaded;
            } catch (Exception exception) {
                ChunkboundMod.LOGGER.error("Failed to load Chunkbound world progress. Starting fresh.", exception);
                progress = new WorldProgress();
            }
        }
        progress.normalize();

        if (progress.initialized) {
            progress.initializeChunkBoundsFromCenter();
        }
    }

    public void initializeFromSpawn(MinecraftServer server, ChunkboundConfig config) {
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        BlockPos spawn = overworld == null ? BlockPos.ORIGIN : overworld.getSpawnPos();
        double centerX = (spawn.getX() >> 4) * 16 + 8;
        double centerZ = (spawn.getZ() >> 4) * 16 + 8;
        progress.reset(config.startingRadiusChunks, centerX, centerZ);
    }

    public boolean initializeFromPlayerIfNeeded(MinecraftServer server, ChunkboundConfig config, ServerPlayerEntity player) {
        if (player == null || player.getWorld().getRegistryKey() != World.OVERWORLD || progress.initialized) {
            return false;
        }

        int playerChunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int playerChunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        double centerX = playerChunkX * 16 + 8;
        double centerZ = playerChunkZ * 16 + 8;
        progress.reset(config.startingRadiusChunks, centerX, centerZ);
        int spawnY = Math.max(player.getServerWorld().getBottomY() + 2, player.getServerWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) centerX, (int) centerZ) + 1);
        player.getServerWorld().setSpawnPos(new BlockPos((int) centerX, spawnY, (int) centerZ), 0.0F);
        save(server);
        return true;
    }

    public boolean alignFreshStartToPlayer(MinecraftServer server, ChunkboundConfig config, ServerPlayerEntity player) {
        if (player == null || player.getWorld().getRegistryKey() != World.OVERWORLD || !isFreshStart()) {
            return false;
        }

        int playerChunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int playerChunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        if (progress.isChunkOpen(playerChunkX, playerChunkZ) && hasSurface(player.getServerWorld(), playerChunkX, playerChunkZ)) {
            return false;
        }

        double centerX = playerChunkX * 16 + 8;
        double centerZ = playerChunkZ * 16 + 8;
        progress.reset(config.startingRadiusChunks, centerX, centerZ);
        int spawnY = Math.max(player.getServerWorld().getBottomY() + 2, player.getServerWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) centerX, (int) centerZ) + 1);
        player.getServerWorld().setSpawnPos(new BlockPos((int) centerX, spawnY, (int) centerZ), 0.0F);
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
            ChunkboundMod.LOGGER.error("Failed to save Chunkbound world progress.", exception);
        }
    }

    private Path progressPath(MinecraftServer server) {
        return server.getSavePath(WorldSavePath.ROOT).resolve(FILE_NAME);
    }

    public WorldProgress getProgress() {
        return progress;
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
        int x = chunkX * 16 + 8;
        int z = chunkZ * 16 + 8;
        return world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) > world.getBottomY() + 1;
    }
}
