package com.onechunk.border;

import com.onechunk.config.ConfigManager;
import com.onechunk.progress.WorldProgress;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.world.border.WorldBorder;

public class BorderManager {
    private static final double VANILLA_BORDER_SIZE = 59_999_968.0D;
    private final ConfigManager configManager;

    public BorderManager(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public void apply(MinecraftServer server, WorldProgress progress) {
        if (server == null || progress == null || !configManager.getConfig().enabled) {
            return;
        }
        // Void chunk mode replaces the vanilla world border with real void space.
        clearVanillaBorder(server);
        if (progress.initialized) {
            progress.initializeChunkBoundsFromCenter();
            progress.unlockedChunks = progress.openChunkCount();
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
}
