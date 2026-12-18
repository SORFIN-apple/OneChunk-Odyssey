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
    private static final int MAX_ADD_CHUNKS = 1000;
    private static final int MAX_EXPAND_AMOUNT = 16;

    private CommandManager() {
    }

    public static void register(ConfigManager configManager, StorageManager storageManager, QuestManager questManager, BorderManager borderManager, VoidChunkManager voidChunkManager, MessageManager messageManager) {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(literal("onechunk")
                .requires(source -> PermissionUtil.has(source, "onechunk.status", 0)
                        || PermissionUtil.has(source, "onechunk.admin", 2)
                        || PermissionUtil.has(source, "onechunk.reload", 2))
                .executes(ctx -> openOrStatus(ctx.getSource(), questManager, 0))
                .then(literal("ui")
                        .requires(source -> PermissionUtil.has(source, "onechunk.status", 0))
                        .executes(ctx -> openOrStatus(ctx.getSource(), questManager, 0))
                        .then(argument("tab", IntegerArgumentType.integer(0, 3))
                                .executes(ctx -> openOrStatus(ctx.getSource(), questManager, IntegerArgumentType.getInteger(ctx, "tab")))))
                .then(literal("status")
                        .requires(source -> PermissionUtil.has(source, "onechunk.status", 0))
                        .executes(ctx -> status(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("quest")
                        .requires(source -> PermissionUtil.has(source, "onechunk.status", 0))
                        .executes(ctx -> quest(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("daily")
                        .requires(source -> PermissionUtil.has(source, "onechunk.status", 0))
                        .executes(ctx -> daily(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("expand")
                        .requires(source -> PermissionUtil.has(source, "onechunk.status", 0))
                        .then(expandDirection("north", storageManager, questManager, messageManager))
                        .then(expandDirection("south", storageManager, questManager, messageManager))
                        .then(expandDirection("east", storageManager, questManager, messageManager))
                        .then(expandDirection("west", storageManager, questManager, messageManager)))
                .then(literal("reset")
                        .requires(source -> PermissionUtil.has(source, "onechunk.admin", 2))
                        .executes(ctx -> reset(ctx.getSource(), configManager, questManager, messageManager)))
                .then(literal("addchunks")
                        .requires(source -> PermissionUtil.has(source, "onechunk.admin", 2))
                        .then(argument("amount", IntegerArgumentType.integer(1, MAX_ADD_CHUNKS))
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

    private static int openOrStatus(ServerCommandSource source, QuestManager questManager, int tab) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            questManager.syncPlayer(player);
            OdysseyNetworking.sendOpenJournal(player, tab);
        } else {
            source.sendFeedback(questManager::statusText, false);
        }
        return 1;
    }

    private static int status(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        source.sendFeedback(questManager::statusText, false);
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            player.sendMessage(messageManager.quickButtonsRow(), false);
        }
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int quest(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        source.sendFeedback(questManager::compactQuestText, false);
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            player.sendMessage(messageManager.quickButtonsRow(), false);
        }
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int daily(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        source.sendFeedback(questManager::dailyText, false);
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            player.sendMessage(messageManager.quickButtonsRow(), false);
        }
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> expandDirection(String direction, StorageManager storageManager, QuestManager questManager, MessageManager messageManager) {
        return literal(direction)
                .executes(ctx -> expand(ctx.getSource(), storageManager, questManager, messageManager, direction, 1))
                .then(argument("amount", IntegerArgumentType.integer(1, MAX_EXPAND_AMOUNT))
                        .executes(ctx -> expand(ctx.getSource(), storageManager, questManager, messageManager, direction, IntegerArgumentType.getInteger(ctx, "amount"))));
    }

    private static int expand(ServerCommandSource source, StorageManager storageManager, QuestManager questManager, MessageManager messageManager, String direction, int amount) {
        ServerPlayerEntity player = source.getEntity() instanceof ServerPlayerEntity sp ? sp : null;
        QuestManager.ExpandResult result = questManager.expand(player, direction, amount);
        if (result.opened() <= 0) {
            switch (result.status()) {
                case NO_PENDING -> {
                    if (player != null) {
                        messageManager.noPendingChunks(player);
                    } else {
                        source.sendFeedback(() -> Text.translatable("cmd.onechunk.no_pending"), false);
                    }
                }
                case NO_TARGET -> source.sendFeedback(() -> Text.translatable("cmd.onechunk.expand_no_target"), false);
                case COMPLETED -> source.sendFeedback(() -> Text.translatable("item.onechunk.world_core.already_open"), false);
                case WRONG_DIMENSION -> {
                    if (player != null) {
                        messageManager.chunkOpenDimensionBlocked(player);
                    } else {
                        source.sendFeedback(() -> Text.translatable("msg.onechunk.expand_wrong_dimension"), false);
                    }
                }
                default -> source.sendFeedback(() -> Text.translatable("cmd.onechunk.disabled"), false);
            }
            return 0;
        }
        if (player != null) {
            messageManager.expanded(player, direction, result.opened(), storageManager.getProgress().pendingChunks);
        } else {
            Text dirText = Text.translatableWithFallback("dir.onechunk." + direction, direction);
            source.sendFeedback(() -> Text.translatable("cmd.onechunk.expanded", dirText, result.opened(), storageManager.getProgress().pendingChunks), true);
        }
        return result.opened();
    }

    private static int reset(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        questManager.reset();
        source.sendFeedback(() -> Text.translatable("cmd.onechunk.reset"), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int addChunks(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager, int amount) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            questManager.addChunks(player, amount);
        } else {
            questManager.addChunks(amount);
        }
        source.sendFeedback(() -> Text.translatable("cmd.onechunk.addchunks", amount), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int completeQuest(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            questManager.completeCurrentQuest(player);
        } else {
            questManager.completeCurrentQuest();
        }
        source.sendFeedback(() -> Text.translatable("cmd.onechunk.completequest"), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int rerollDaily(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        questManager.rerollDailyNow();
        source.sendFeedback(() -> Text.translatable("cmd.onechunk.rerolldaily"), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int tool(ServerCommandSource source, ConfigManager configManager, MessageManager messageManager) {
        if (!(source.getEntity() instanceof ServerPlayerEntity player)) {
            source.sendFeedback(() -> Text.translatable("cmd.onechunk.player_only"), false);
            return 0;
        }
        ItemStack stack = new ItemStack(ModItems.CHUNK_EXPANDER);
        if (!player.giveItemStack(stack)) {
            player.dropItem(stack, false);
        }
        source.sendFeedback(() -> Text.translatable("cmd.onechunk.tool_given"), false);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int worldCore(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        if (!(source.getEntity() instanceof ServerPlayerEntity player)) {
            source.sendFeedback(() -> Text.translatable("cmd.onechunk.player_only"), false);
            return 0;
        }
        questManager.grantWorldCore(player);
        source.sendFeedback(() -> Text.translatable("cmd.onechunk.worldcore_given"), false);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int reload(ServerCommandSource source, ConfigManager configManager, StorageManager storageManager, QuestManager questManager, BorderManager borderManager, VoidChunkManager voidChunkManager, MessageManager messageManager) {
        configManager.reload();
        // Do not wipe inventorySnapshots on reload (would let players re-trigger dailies from old chest items)
        questManager.initialize(source.getServer(), false);
        borderManager.apply(source.getServer(), storageManager.getProgress());
        storageManager.save(source.getServer());
        questManager.syncAll();
        source.sendFeedback(() -> Text.translatable("cmd.onechunk.reload"), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.reload);
        return 1;
    }
}
