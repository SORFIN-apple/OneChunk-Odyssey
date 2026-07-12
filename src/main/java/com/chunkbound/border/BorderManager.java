package com.chunkbound.border;

import com.chunkbound.config.ConfigManager;
import com.chunkbound.progress.WorldProgress;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.border.WorldBorder;

public class BorderManager {
    private static final double CHUNK_SIZE = 16.0D;
    private static final double VANILLA_BORDER_SIZE = 59_999_968.0D;

    private final ConfigManager configManager;

    public BorderManager(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public void apply(MinecraftServer server, WorldProgress progress) {
        if (server == null || progress == null || !configManager.getConfig().enabled) {
            return;
        }

        if (progress.challengeCompleted) {
            clearVanillaBorder(server);
            return;
        }

        if (!progress.initialized) {
            if (configManager.getConfig().voidChunkMode) {
                clearVanillaBorder(server);
            }
            return;
        }

        progress.initializeChunkBoundsFromCenter();
        progress.unlockedChunks = progress.openChunkCount();

        if (configManager.getConfig().voidChunkMode) {
            clearVanillaBorder(server);
            return;
        }

        if (configManager.getConfig().useWorldBorder) {
            ServerWorld overworld = server.getWorld(World.OVERWORLD);
            if (overworld != null) {
                WorldBorder border = overworld.getWorldBorder();
                border.setCenter(rectCenterX(progress), rectCenterZ(progress));
                border.setSize(squareVisualBorderSize(progress));
                border.setWarningBlocks(1);
                border.setDamagePerBlock(0.2D);
            }
        }

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            keepInside(player, progress);
        }
    }

    public void clearVanillaBorder(MinecraftServer server) {
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        if (overworld == null) {
            return;
        }

        WorldBorder border = overworld.getWorldBorder();
        border.setCenter(0.0D, 0.0D);
        border.setSize(VANILLA_BORDER_SIZE);
        border.setWarningBlocks(0);
        border.setDamagePerBlock(0.0D);
    }

    public void keepInside(ServerPlayerEntity player, WorldProgress progress) {
        if (player == null || progress == null || !configManager.getConfig().enabled || configManager.getConfig().voidChunkMode) {
            return;
        }

        if (player.getWorld().getRegistryKey() != World.OVERWORLD) {
            return;
        }

        progress.initializeChunkBoundsFromCenter();

        int playerChunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int playerChunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        if (!progress.isChunkOpen(playerChunkX, playerChunkZ)) {
            int[] nearest = nearestOpenChunk(progress, playerChunkX, playerChunkZ);
            double targetX = nearest[0] * CHUNK_SIZE + CHUNK_SIZE / 2.0D;
            double targetZ = nearest[1] * CHUNK_SIZE + CHUNK_SIZE / 2.0D;
            player.teleport(player.getServerWorld(), targetX, player.getY(), targetZ, player.getYaw(), player.getPitch());
            return;
        }

        double minX = progress.minChunkX * CHUNK_SIZE + 0.5D;
        double maxX = (progress.maxChunkX + 1) * CHUNK_SIZE - 0.5D;
        double minZ = progress.minChunkZ * CHUNK_SIZE + 0.5D;
        double maxZ = (progress.maxChunkZ + 1) * CHUNK_SIZE - 0.5D;

        double clampedX = MathHelper.clamp(player.getX(), minX, maxX);
        double clampedZ = MathHelper.clamp(player.getZ(), minZ, maxZ);
        if (clampedX != player.getX() || clampedZ != player.getZ()) {
            player.teleport(player.getServerWorld(), clampedX, player.getY(), clampedZ, player.getYaw(), player.getPitch());
        }
    }

    private double rectCenterX(WorldProgress progress) {
        return ((progress.minChunkX + progress.maxChunkX + 1) * CHUNK_SIZE) / 2.0D;
    }

    private double rectCenterZ(WorldProgress progress) {
        return ((progress.minChunkZ + progress.maxChunkZ + 1) * CHUNK_SIZE) / 2.0D;
    }

    private double squareVisualBorderSize(WorldProgress progress) {
        int widthChunks = progress.maxChunkX - progress.minChunkX + 1;
        int depthChunks = progress.maxChunkZ - progress.minChunkZ + 1;
        return Math.max(widthChunks, depthChunks) * CHUNK_SIZE;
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
}
