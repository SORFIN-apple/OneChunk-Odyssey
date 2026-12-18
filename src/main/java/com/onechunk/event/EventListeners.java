package com.onechunk.event;

import com.onechunk.border.BorderManager;
import com.onechunk.chunk.VoidChunkManager;
import com.onechunk.config.ConfigManager;
import com.onechunk.message.MessageManager;
import com.onechunk.quest.QuestManager;
import com.onechunk.storage.StorageManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;

public final class EventListeners {
    private static int tickCounter;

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
            if (!configManager.getConfig().enabled) return;
            storageManager.initializeFromPlayerIfNeeded(server, configManager.getConfig(), handler.player);
            storageManager.alignFreshStartToPlayer(server, configManager.getConfig(), handler.player);
            voidChunkManager.ensurePlayerInsideOpenChunk(handler.player);
            voidChunkManager.hideClosedChunksNearStart(server);
            if (voidChunkManager.ensureScoutForFrontier(server)) {
                storageManager.save(server);
            }
            borderManager.apply(server, storageManager.getProgress());
            questManager.tickDaily(server);
            questManager.initializeAdvancementBaseline(handler.player);
            if (!storageManager.getProgress().welcomeShown) {
                messageManager.welcome(handler.player);
                storageManager.getProgress().welcomeShown = true;
                storageManager.save(server);
            } else {
                handler.player.sendMessage(messageManager.quickButtonsRow(), false);
            }
            questManager.syncPlayer(handler.player);
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!configManager.getConfig().enabled) return;
            voidChunkManager.ensurePlayerInsideOpenChunk(newPlayer);
            voidChunkManager.hideClosedChunksNearStart(newPlayer.getServer());
            borderManager.apply(newPlayer.getServer(), storageManager.getProgress());
            questManager.syncPlayer(newPlayer);
        });

        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            if (!configManager.getConfig().enabled) return;
            voidChunkManager.ensurePlayerInsideOpenChunk(player);
            questManager.scanBiomes(player);
            questManager.syncPlayer(player);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!configManager.getConfig().enabled) return;
            tickCounter = (tickCounter + 1) % 20;
            boolean scanInv = tickCounter % 5 == 0;
            boolean scanSlow = tickCounter == 0;
            if (scanSlow) {
                questManager.tickDaily(server);
            }
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (scanInv) questManager.scanInventory(player);
                if (scanSlow) {
                    questManager.scanAdvancements(player);
                    questManager.scanBiomes(player);
                }
            }
        });
    }
}
