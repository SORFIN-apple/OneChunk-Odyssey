package com.onechunk.client;

import com.onechunk.client.ui.OdysseyHudOverlay;
import com.onechunk.client.ui.OdysseyJournalScreen;
import com.onechunk.client.ui.SmartChunkPreview;
import com.onechunk.network.OdysseyNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public final class OnechunkClient implements ClientModInitializer {
    private static KeyBinding openJournalKey;
    private static KeyBinding toggleHudKey;

    public static KeyBinding getOpenJournalKey() {
        return openJournalKey;
    }

    @Override
    public void onInitializeClient() {
        OdysseyNetworking.registerPayloads();

        openJournalKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.onechunk.journal",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                "category.onechunk.controls"
        ));
        toggleHudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.onechunk.hud",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                "category.onechunk.controls"
        ));

        ClientPlayNetworking.registerGlobalReceiver(OdysseyNetworking.SyncStatePayload.ID, (payload, context) ->
                context.client().execute(() -> ClientState.applySnapshot(OdysseyNetworking.parseSnapshot(payload.json()))));

        ClientPlayNetworking.registerGlobalReceiver(OdysseyNetworking.OpenJournalPayload.ID, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new OdysseyJournalScreen(payload.tab()))));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (ClientPlayNetworking.canSend(OdysseyNetworking.RequestSyncPayload.ID)) {
                ClientPlayNetworking.send(new OdysseyNetworking.RequestSyncPayload());
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientState.clear());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            while (openJournalKey.wasPressed()) {
                if (!ClientPlayNetworking.canSend(OdysseyNetworking.RequestSyncPayload.ID)) {
                    continue;
                }
                if (client.currentScreen instanceof OdysseyJournalScreen) {
                    client.setScreen(null);
                } else {
                    ClientPlayNetworking.send(new OdysseyNetworking.RequestSyncPayload());
                    client.setScreen(new OdysseyJournalScreen(0));
                }
            }
            while (toggleHudKey.wasPressed()) {
                ClientState.toggleHud();
            }
        });

        HudRenderCallback.EVENT.register(OdysseyHudOverlay::render);
        WorldRenderEvents.AFTER_ENTITIES.register(SmartChunkPreview::render);
    }
}
