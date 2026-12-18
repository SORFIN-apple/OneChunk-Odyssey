package com.onechunk.event;

import com.onechunk.border.BorderManager;
import com.onechunk.chunk.VoidChunkManager;
import com.onechunk.config.ConfigManager;
import com.onechunk.message.MessageManager;
import com.onechunk.network.OdysseyNetworking;
import com.onechunk.quest.QuestManager;
import com.onechunk.storage.StorageManager;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.BucketItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

public final class EventListeners {
    private static int tickCounter;

    private EventListeners() {
    }

    public static void resetTickCounter() {
        tickCounter = 0;
    }

    public static void register(QuestManager questManager, BorderManager borderManager, VoidChunkManager voidChunkManager, StorageManager storageManager, ConfigManager configManager, MessageManager messageManager) {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                questManager.onBlockMined(serverPlayer, state);
            }
        });

        // Prevent placing blocks or emptying buckets into closed void chunks so builds cannot be wiped later
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!configManager.getConfig().blockBuildInClosedChunks) {
                return ActionResult.PASS;
            }
            if (world.isClient() || !(world instanceof ServerWorld serverWorld) || player.isSpectator() || player.isCreative()) {
                return ActionResult.PASS;
            }
            ItemStack held = player.getStackInHand(hand);
            if (!(held.getItem() instanceof BlockItem) && !(held.getItem() instanceof BucketItem)) {
                return ActionResult.PASS;
            }
            BlockPos placePos = hitResult.getBlockPos().offset(hitResult.getSide());
            if (voidChunkManager.isBlockedClosedPos(serverWorld, placePos)) {
                player.sendMessage(Text.translatable("msg.onechunk.closed_chunk_build_blocked").formatted(Formatting.RED), true);
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });

        ServerChunkEvents.CHUNK_GENERATE.register(voidChunkManager::hideGeneratedIfClosed);

        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, entity, killedEntity) -> {
            if (entity instanceof ServerPlayerEntity player && killedEntity instanceof LivingEntity) {
                questManager.onMobKilled(player, killedEntity.getType());
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!configManager.getConfig().enabled) return;
            if (storageManager.isLoadFailed()) {
                handler.player.sendMessage(Text.translatable("msg.onechunk.load_failed").formatted(Formatting.RED), false);
                return;
            }
            storageManager.ensureAnchoredToPlayer(server, configManager.getConfig(), handler.player);
            voidChunkManager.ensurePlayerInsideOpenChunk(handler.player);
            voidChunkManager.hideClosedChunksNearStart(server, false);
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

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            questManager.onPlayerDisconnect(handler.player.getUuid());
            OdysseyNetworking.onPlayerDisconnect(handler.player.getUuid());
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            if (!configManager.getConfig().enabled) return;
            voidChunkManager.ensurePlayerInsideOpenChunk(newPlayer);
            questManager.syncPlayer(newPlayer);
        });

        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            if (!configManager.getConfig().enabled) return;
            voidChunkManager.ensurePlayerInsideOpenChunk(player);
            questManager.scanBiomes(player);
            questManager.syncPlayer(player);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            voidChunkManager.tickRestoreQueue(server);
            if (!configManager.getConfig().enabled || storageManager.isLoadFailed()) return;

            tickCounter = (tickCounter + 1) % 20;
            boolean scanInv = tickCounter % 5 == 0;
            boolean containCheck = tickCounter % 10 == 0;
            boolean scanSlow = tickCounter == 0;
            if (scanSlow) {
                questManager.tickDaily(server);
                questManager.flushDirty(server, false);
            }
            boolean enforceBoundary = configManager.getConfig().enforceChunkBoundary;
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (enforceBoundary && containCheck) voidChunkManager.ensurePlayerInsideOpenChunk(player);
                if (scanInv) questManager.scanInventory(player);
                if (scanSlow) {
                    questManager.scanAdvancements(player);
                    questManager.scanBiomes(player);
                }
            }
        });
    }
}
