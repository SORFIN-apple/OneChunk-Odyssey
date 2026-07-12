package com.chunkbound.event;

import com.chunkbound.border.BorderManager;
import com.chunkbound.chunk.VoidChunkManager;
import com.chunkbound.config.ConfigManager;
import com.chunkbound.message.MessageManager;
import com.chunkbound.quest.QuestManager;
import com.chunkbound.storage.StorageManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;

public final class EventListeners {
    private static int advancementScanTicker;

    private EventListeners() {
    }

    public static void register(QuestManager questManager, BorderManager borderManager, VoidChunkManager voidChunkManager, StorageManager storageManager, ConfigManager configManager, MessageManager messageManager) {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                questManager.onBlockMined(serverPlayer, state);
            }
        });

        ServerChunkEvents.CHUNK_GENERATE.register(voidChunkManager::hideGeneratedIfClosed);

        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, entity, killedEntity) -> {
            if (entity instanceof ServerPlayerEntity player && killedEntity instanceof LivingEntity) {
                questManager.onMobKilled(player, killedEntity.getType());
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!configManager.getConfig().enabled) {
                return;
            }
            storageManager.initializeFromPlayerIfNeeded(server, configManager.getConfig(), handler.player);
            storageManager.alignFreshStartToPlayer(server, configManager.getConfig(), handler.player);
            voidChunkManager.ensurePlayerInsideOpenChunk(handler.player);
            voidChunkManager.hideLoadedClosedChunks(server);
            borderManager.apply(server, storageManager.getProgress());
            questManager.tickDaily(server);
            questManager.initializeAdvancementBaseline(handler.player);
            boolean showedWelcome = false;
            if (!storageManager.getProgress().welcomeShown) {
                messageManager.welcome(handler.player, questManager.currentQuest());
                storageManager.getProgress().welcomeShown = true;
                storageManager.save(server);
                showedWelcome = true;
            }
            if (!showedWelcome) {
                questManager.sendQuest(handler.player);
            }
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!configManager.getConfig().enabled) {
                return;
            }
            voidChunkManager.ensurePlayerInsideOpenChunk(newPlayer);
            voidChunkManager.hideLoadedClosedChunks(newPlayer.getServer());
            borderManager.apply(newPlayer.getServer(), storageManager.getProgress());
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!configManager.getConfig().enabled) {
                return;
            }
            advancementScanTicker = (advancementScanTicker + 1) % 20;
            if (advancementScanTicker == 0) {
                questManager.tickDaily(server);
            }
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                questManager.scanInventory(player);
                if (advancementScanTicker == 0) {
                    questManager.scanAdvancements(player);
                }
            }
        });
    }
}
