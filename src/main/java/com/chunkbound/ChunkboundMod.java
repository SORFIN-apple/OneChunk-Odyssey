package com.chunkbound;

import com.chunkbound.border.BorderManager;
import com.chunkbound.chunk.VoidChunkManager;
import com.chunkbound.command.CommandManager;
import com.chunkbound.config.ConfigManager;
import com.chunkbound.event.EventListeners;
import com.chunkbound.item.ModItems;
import com.chunkbound.message.MessageManager;
import com.chunkbound.quest.QuestManager;
import com.chunkbound.storage.StorageManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ChunkboundMod implements ModInitializer {
    public static final String MOD_ID = "chunkbound";
    public static final Logger LOGGER = LoggerFactory.getLogger("Chunkbound");

    private static MinecraftServer server;
    private static ConfigManager configManager;
    private static StorageManager storageManager;
    private static QuestManager questManager;
    private static BorderManager borderManager;
    private static MessageManager messageManager;
    private static VoidChunkManager voidChunkManager;

    @Override
    public void onInitialize() {
        ModItems.register();

        configManager = new ConfigManager();
        messageManager = new MessageManager(configManager);
        storageManager = new StorageManager();
        borderManager = new BorderManager(configManager);
        voidChunkManager = new VoidChunkManager(configManager, storageManager);
        questManager = new QuestManager(configManager, storageManager, borderManager, voidChunkManager, messageManager);

        CommandManager.register(configManager, storageManager, questManager, borderManager, voidChunkManager, messageManager);
        EventListeners.register(questManager, borderManager, voidChunkManager, storageManager, configManager, messageManager);

        ServerLifecycleEvents.SERVER_STARTED.register(this::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(this::onServerStopping);
    }

    private void onServerStarted(MinecraftServer minecraftServer) {
        server = minecraftServer;
        configManager.load();
        storageManager.load(minecraftServer, configManager.getConfig());
        questManager.initialize(minecraftServer);
        borderManager.apply(minecraftServer, storageManager.getProgress());
        LOGGER.info("Chunkbound initialized.");
    }

    private void onServerStopping(MinecraftServer minecraftServer) {
        storageManager.save(minecraftServer);
        server = null;
    }

    public static MinecraftServer getServer() {
        return server;
    }

    public static QuestManager getQuestManager() {
        return questManager;
    }
}
