package com.chunkbound.command;

import com.chunkbound.border.BorderManager;
import com.chunkbound.chunk.VoidChunkManager;
import com.chunkbound.config.ConfigManager;
import com.chunkbound.item.ModItems;
import com.chunkbound.message.MessageManager;
import com.chunkbound.permission.PermissionUtil;
import com.chunkbound.quest.QuestManager;
import com.chunkbound.storage.StorageManager;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(literal("chunkbound")
                .then(literal("status")
                        .requires(source -> PermissionUtil.has(source, "chunkbound.status", 0))
                        .executes(context -> status(context.getSource(), configManager, questManager, messageManager)))
                .then(literal("quest")
                        .requires(source -> PermissionUtil.has(source, "chunkbound.status", 0))
                        .executes(context -> quest(context.getSource(), configManager, questManager, messageManager)))
                .then(literal("expand")
                        .requires(source -> PermissionUtil.has(source, "chunkbound.status", 0))
                        .then(expandDirection("north", storageManager, questManager, messageManager))
                        .then(expandDirection("south", storageManager, questManager, messageManager))
                        .then(expandDirection("east", storageManager, questManager, messageManager))
                        .then(expandDirection("west", storageManager, questManager, messageManager)))
                .then(literal("reset")
                        .requires(source -> PermissionUtil.has(source, "chunkbound.admin", 2))
                        .executes(context -> reset(context.getSource(), configManager, questManager, messageManager)))
                .then(literal("addchunks")
                        .requires(source -> PermissionUtil.has(source, "chunkbound.admin", 2))
                        .then(argument("amount", IntegerArgumentType.integer())
                                .executes(context -> addChunks(context.getSource(), configManager, questManager, messageManager, IntegerArgumentType.getInteger(context, "amount")))))
                .then(literal("completequest")
                        .requires(source -> PermissionUtil.has(source, "chunkbound.admin", 2))
                        .executes(context -> completeQuest(context.getSource(), configManager, questManager, messageManager)))
                .then(literal("tool")
                        .requires(source -> PermissionUtil.has(source, "chunkbound.admin", 2))
                        .executes(context -> tool(context.getSource(), configManager, messageManager)))
                .then(literal("reload")
                        .requires(source -> PermissionUtil.has(source, "chunkbound.reload", 2))
                        .executes(context -> reload(context.getSource(), configManager, storageManager, questManager, borderManager, voidChunkManager, messageManager)))));
    }

    private static int status(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        source.sendFeedback(() -> messageManager.format(questManager.statusText()), false);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int quest(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        if (source.getEntity() instanceof net.minecraft.server.network.ServerPlayerEntity player) {
            questManager.sendQuest(player);
        } else {
            source.sendFeedback(() -> messageManager.format(questManager.statusText()), false);
        }
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<ServerCommandSource> expandDirection(String direction, StorageManager storageManager, QuestManager questManager, MessageManager messageManager) {
        return literal(direction)
                .executes(context -> expand(context.getSource(), storageManager, questManager, messageManager, direction, 1))
                .then(argument("amount", IntegerArgumentType.integer(1))
                        .executes(context -> expand(context.getSource(), storageManager, questManager, messageManager, direction, IntegerArgumentType.getInteger(context, "amount"))));
    }

    private static int expand(ServerCommandSource source, StorageManager storageManager, QuestManager questManager, MessageManager messageManager, String direction, int amount) {
        int before = storageManager.getProgress().pendingChunks;
        if (!questManager.expand(direction, amount)) {
            if (source.getEntity() instanceof net.minecraft.server.network.ServerPlayerEntity player) {
                messageManager.noPendingChunks(player);
            } else {
                source.sendFeedback(() -> Text.literal("[Chunkbound] No expansion chunks are ready."), false);
            }
            return 0;
        }

        int spent = before - storageManager.getProgress().pendingChunks;
        if (source.getEntity() instanceof net.minecraft.server.network.ServerPlayerEntity player) {
            messageManager.expanded(player, direction, spent, storageManager.getProgress().pendingChunks);
        } else {
            source.sendFeedback(() -> Text.literal("[Chunkbound] Expanded " + direction + " by " + spent + " chunk(s)."), true);
        }
        return spent;
    }

    private static int reset(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        questManager.reset();
        source.sendFeedback(() -> Text.literal("[Chunkbound] Progress reset. The challenge begins again."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int addChunks(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager, int amount) {
        if (source.getEntity() instanceof ServerPlayerEntity player) {
            questManager.addChunks(player, amount);
        } else {
            questManager.addChunks(amount);
        }
        source.sendFeedback(() -> Text.literal("[Chunkbound] Added " + amount + " pending expansion chunk(s)."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int completeQuest(ServerCommandSource source, ConfigManager configManager, QuestManager questManager, MessageManager messageManager) {
        questManager.completeCurrentQuest();
        source.sendFeedback(() -> Text.literal("[Chunkbound] Current quest completed by command."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int tool(ServerCommandSource source, ConfigManager configManager, MessageManager messageManager) {
        if (!(source.getEntity() instanceof ServerPlayerEntity player)) {
            source.sendFeedback(() -> Text.literal("[Chunkbound] Run this command as a player."), false);
            return 0;
        }

        player.giveItemStack(new ItemStack(ModItems.CHUNK_EXPANDER));
        source.sendFeedback(() -> Text.literal("[Onechunk Odyssey] Chunk Expander added to your inventory."), false);
        messageManager.playForSource(source, configManager.getConfig().sounds.adminAction);
        return 1;
    }

    private static int reload(ServerCommandSource source, ConfigManager configManager, StorageManager storageManager, QuestManager questManager, BorderManager borderManager, VoidChunkManager voidChunkManager, MessageManager messageManager) {
        configManager.reload();
        questManager.initialize(source.getServer());
        borderManager.apply(source.getServer(), storageManager.getProgress());
        storageManager.save(source.getServer());
        source.sendFeedback(() -> Text.literal("[Chunkbound] Config reloaded and world mode reapplied."), true);
        messageManager.playForSource(source, configManager.getConfig().sounds.reload);
        return 1;
    }

}
