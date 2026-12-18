package com.onechunk.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.onechunk.border.BorderManager;
import com.onechunk.chunk.VoidChunkManager;
import com.onechunk.config.ConfigManager;
import com.onechunk.item.ModItems;
import com.onechunk.message.MessageManager;
import com.onechunk.network.OdysseyNetworking;
import com.onechunk.permission.PermissionUtil;
import com.onechunk.quest.QuestManager;
import com.onechunk.storage.StorageManager;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class CommandManager {
    private CommandManager() {
    }

    public static void register(ConfigManager configManager, StorageManager storageManager, QuestManager questManager, BorderManager borderManager, VoidChunkManager voidChunkManager, MessageManager messageManager) {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(literal("onechunk")
                .requires(source -> PermissionUtil.has(source, "onechunk.status", 0))
                .executes(ctx -> openOrStatus(ctx.getSource(), questManager, messageManager, 0))
                .then(literal("ui")
                        .executes(ctx -> openOrStatus(ctx.getSource(), questManager, messageManager, 0))
                        .then(argument("tab", IntegerArgumentType.integer(0, 3))
                                .executes(ctx -> openOrStatus(ctx.getSource(), questManager, messageManager, IntegerArgumentType.getInteger(ctx, "tab")))))
                .then(literal("status")
                        .executes(ctx -> status(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("quest")
                        .executes(ctx -> quest(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("daily")
                        .executes(ctx -> daily(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("expand")
                        .then(expandDirection("north", storageManager, questManager, messageManager))
                        .then(expandDirection("south", storageManager, questManager, messageManager))
                        .then(expandDirection("east", storageManager, questManager, messageManager))
                        .then(expandDirection("west", storageManager, questManager, messageManager)))
                .then(literal("reset")
                        .requires(source -> PermissionUtil.has(source, "onechunk.admin", 2))
                        .executes(ctx -> reset(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("addchunks")
                        .requires(source -> PermissionUtil.has(source, "onechunk.admin", 2))
                        .then(argument("amount", IntegerArgumentType.integer(1))
                                .executes(ctx -> addChunks(ctx.getSource(), configManager, questManager, messageManager, IntegerArgumentType.getInteger(ctx, "amount")))))
                .then(literal("completequest")
                        .requires(source -> PermissionUtil.has(source, "onechunk.admin", 2))
                        .executes(ctx -> completeQuest(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("rerolldaily")
                        .requires(source -> PermissionUtil.has(source, "onechunk.admin", 2))
                        .executes(ctx -> rerollDaily(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("tool")
                        .requires(source -> PermissionUtil.has(source, "onechunk.admin", 2))
                        .executes(ctx -> tool(ctx.getSource(), configManager, messageManager)))
                .then(literal("worldcore")
                        .requires(source -> PermissionUtil.has(source, "onechunk.admin", 2))
                        .executes(ctx -> worldCore(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("reload")
                        .requires(source -> PermissionUtil.has(source, "onechunk.reload", 2))
                        .executes(ctx -> reload(ctx.getSource(), configManager, storageManager, questManager, borderManager, voidChunkManager, messageManager)))));
    }

    private static int openOrStatus(ServerCommandSource source, QuestManager questManager, MessageManager messageManager, int tab) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            questManager.syncPlayer(player);
            OdysseyNetworking.sendOpenJournal(player, tab);
        } else {
            source.sendFeedback(() -> messageManager.format(questManager.statusText()), false);
        }
        return 1;
    }

    private static int status(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        source.sendFeedback(() -> messageManager.format(questManager.statusText()), false);
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            player.sendMessage(messageManager.quickButtonsRow(), false);
        }
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int quest(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        source.sendFeedback(() -> messageManager.format(questManager.compactQuestText()), false);
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            player.sendMessage(messageManager.quickButtonsRow(), false);
        }
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int daily(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        source.sendFeedback(() -> messageManager.format(questManager.dailyText()), false);
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            player.sendMessage(messageManager.quickButtonsRow(), false);
        }
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> expandDirection(String direction, StorageManager storageManager, QuestManager questManager, MessageManager messageManager) {
        return literal(direction)
                .executes(ctx -> expand(ctx.getSource(), storageManager, questManager, messageManager, direction, 1))
                .then(argument("amount", IntegerArgumentType.integer(1))
                        .executes(ctx -> expand(ctx.getSource(), storageManager, questManager, messageManager, direction, IntegerArgumentType.getInteger(ctx, "amount"))));
    }

    private static int expand(ServerCommandSource source, StorageManager storageManager, QuestManager questManager, MessageManager messageManager, String direction, int amount) {
        int before = storageManager.getProgress().pendingChunks;
        if (!questManager.expand(direction, amount)) {
            if (source.getEntity() instanceof ServerPlayerEntity player) {
                messageManager.noPendingChunks(player);
            } else {
                source.sendFeedback(() -> Text.literal("[Onechunk] No expansion chunks are ready."), false);
            }
            return 0;
        }
        int spent = before - storageManager.getProgress().pendingChunks;
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            messageManager.expanded(player, direction, spent, storageManager.getProgress().pendingChunks);
        } else {
            source.sendFeedback(() -> Text.literal("[Onechunk] Expanded " + direction + " by " + spent + " chunk(s)."), true);
        }
        return spent;
    }

    private static int reset(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        questManager.reset();
        source.sendFeedback(() -> Text.literal("[Onechunk] Progress reset. The challenge begins again."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int addChunks(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager, int amount) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            questManager.addChunks(player, amount);
        } else {
            questManager.addChunks(amount);
        }
        source.sendFeedback(() -> Text.literal("[Onechunk] Added " + amount + " pending expansion chunk(s)."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int completeQuest(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            questManager.completeCurrentQuest(player);
        } else {
            questManager.completeCurrentQuest();
        }
        source.sendFeedback(() -> Text.literal("[Onechunk] First unfinished main quest completed."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int rerollDaily(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        questManager.rerollDailyNow();
        source.sendFeedback(() -> Text.literal("[Onechunk] Daily quests rerolled."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int tool(ServerCommandSource source, ConfigManager configManager, MessageManager messageManager) {
        if (!(source.getEntity() instanceof ServerPlayerEntity player)) {
            source.sendFeedback(() -> Text.literal("[Onechunk] Run this command as a player."), false);
            return 0;
        }
        player.giveItemStack(new ItemStack(ModItems.CHUNK_EXPANDER));
        source.sendFeedback(() -> Text.literal("[Onechunk Odyssey] Chunk Expander added to your inventory."), false);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int worldCore(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        if (!(source.getEntity() instanceof ServerPlayerEntity player)) {
            source.sendFeedback(() -> Text.literal("[Onechunk] Run this command as a player."), false);
            return 0;
        }
        questManager.grantWorldCore(player);
        source.sendFeedback(() -> Text.literal("[Onechunk Odyssey] World Core added to your inventory."), false);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int reload(ServerCommandSource source, ConfigManager configManager, StorageManager storageManager, QuestManager questManager, BorderManager borderManager, VoidChunkManager voidChunkManager, MessageManager messageManager) {
        configManager.reload();
        questManager.initialize(source.getServer());
        borderManager.apply(source.getServer(), storageManager.getProgress());
        storageManager.save(source.getServer());
        questManager.syncAll();
        source.sendFeedback(() -> Text.literal("[Onechunk] Config reloaded and synced."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.reload);
        return 1;
    }
}
