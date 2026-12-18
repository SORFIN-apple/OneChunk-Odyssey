package com.onechunk;

import com.onechunk.border.BorderManager;
import com.onechunk.chunk.VoidChunkManager;
import com.onechunk.command.CommandManager;
import com.onechunk.config.ConfigManager;
import com.onechunk.event.EventListeners;
import com.onechunk.item.ModItems;
import com.onechunk.message.MessageManager;
import com.onechunk.network.OdysseyNetworking;
import com.onechunk.quest.QuestManager;
import com.onechunk.storage.StorageManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class OnechunkMod implements ModInitializer {
    public static final String MOD_ID = "onechunk";
    public static final Logger LOGGER = LoggerFactory.getLogger("OnechunkOdyssey");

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
        OdysseyNetworking.registerPayloads();
        OdysseyNetworking.registerServerReceivers();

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
        ServerLifecycleEvents.SERVER_STOPPED.register(this::onServerStopped);
    }

    private void onServerStarted(MinecraftServer minecraftServer) {
        server = minecraftServer;
        configManager.load();
        storageManager.load(minecraftServer, configManager.getConfig());
        questManager.initialize(minecraftServer, true);
        borderManager.apply(minecraftServer, storageManager.getProgress());
        String ver = FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        LOGGER.info("Onechunk Odyssey {} initialized.", ver);
    }

    private void onServerStopping(MinecraftServer minecraftServer) {
        questManager.flushDirty(minecraftServer, true);
        storageManager.save(minecraftServer);
        questManager.clearServer();
        EventListeners.resetTickCounter();
        OdysseyNetworking.clearRateLimits();
        server = null;
    }

    private void onServerStopped(MinecraftServer minecraftServer) {
        // Region files are now flushed; safe to delete restored snapshot backups
        voidChunkManager.flushPendingDeletes();
        voidChunkManager.clearRuntimeQueues();
    }

    public static MinecraftServer getServer() {
        return server;
    }

    public static QuestManager getQuestManager() {
        return questManager;
    }
}
