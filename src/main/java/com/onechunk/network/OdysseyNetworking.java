package com.onechunk.network;

import com.google.gson.Gson;
import com.onechunk.OnechunkMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class OdysseyNetworking {
    private static final Gson GSON = new Gson();
    private static final int MAX_JSON_LENGTH = 262_144;
    private static boolean registered;

    private OdysseyNetworking() {
    }

    public static void registerPayloads() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playS2C().register(SyncStatePayload.ID, SyncStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenJournalPayload.ID, OpenJournalPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RequestSyncPayload.ID, RequestSyncPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ExpandChunkPayload.ID, ExpandChunkPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(TogglePinPayload.ID, TogglePinPayload.CODEC);
    }

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(RequestSyncPayload.ID, (payload, context) ->
                context.server().execute(() -> {
                    var qm = OnechunkMod.getQuestManager();
                    if (qm != null) {
                        sendState(context.player(), qm.buildSnapshot(context.player()));
                    }
                }));

        ServerPlayNetworking.registerGlobalReceiver(ExpandChunkPayload.ID, (payload, context) ->
                context.server().execute(() -> {
                    var qm = OnechunkMod.getQuestManager();
                    if (qm != null) {
                        qm.expandChunkFromMap(context.player(), payload.chunkX(), payload.chunkZ());
                    }
                }));

        ServerPlayNetworking.registerGlobalReceiver(TogglePinPayload.ID, (payload, context) ->
                context.server().execute(() -> {
                    var qm = OnechunkMod.getQuestManager();
                    if (qm != null) {
                        qm.togglePin(context.player(), payload.questId());
                    }
                }));
    }

    public static void sendState(ServerPlayerEntity player, OdysseySnapshot snapshot) {
        if (player == null || snapshot == null) {
            return;
        }
        String json = GSON.toJson(snapshot);
        if (json.length() > MAX_JSON_LENGTH) {
            OnechunkMod.LOGGER.warn("Odyssey snapshot exceeded max length ({}), skipping sync.", json.length());
            return;
        }
        ServerPlayNetworking.send(player, new SyncStatePayload(json));
    }

    public static void sendOpenJournal(ServerPlayerEntity player, int tabIndex) {
        if (player == null) {
            return;
        }
        ServerPlayNetworking.send(player, new OpenJournalPayload(Math.max(0, Math.min(3, tabIndex))));
    }

    public static OdysseySnapshot parseSnapshot(String json) {
        return GSON.fromJson(json, OdysseySnapshot.class);
    }

    public record SyncStatePayload(String json) implements CustomPayload {
        public static final Id<SyncStatePayload> ID = new Id<>(Identifier.of(OnechunkMod.MOD_ID, "sync_state"));
        public static final PacketCodec<PacketByteBuf, SyncStatePayload> CODEC = PacketCodec.of(
                (value, buf) -> buf.writeString(value.json, MAX_JSON_LENGTH),
                buf -> new SyncStatePayload(buf.readString(MAX_JSON_LENGTH))
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record OpenJournalPayload(int tab) implements CustomPayload {
        public static final Id<OpenJournalPayload> ID = new Id<>(Identifier.of(OnechunkMod.MOD_ID, "open_journal"));
        public static final PacketCodec<PacketByteBuf, OpenJournalPayload> CODEC = PacketCodec.of(
                (value, buf) -> buf.writeVarInt(value.tab),
                buf -> new OpenJournalPayload(buf.readVarInt())
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record RequestSyncPayload() implements CustomPayload {
        public static final Id<RequestSyncPayload> ID = new Id<>(Identifier.of(OnechunkMod.MOD_ID, "request_sync"));
        public static final PacketCodec<PacketByteBuf, RequestSyncPayload> CODEC = PacketCodec.unit(new RequestSyncPayload());

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record ExpandChunkPayload(int chunkX, int chunkZ) implements CustomPayload {
        public static final Id<ExpandChunkPayload> ID = new Id<>(Identifier.of(OnechunkMod.MOD_ID, "expand_chunk"));
        public static final PacketCodec<PacketByteBuf, ExpandChunkPayload> CODEC = PacketCodec.of(
                (value, buf) -> {
                    buf.writeVarInt(value.chunkX);
                    buf.writeVarInt(value.chunkZ);
                },
                buf -> new ExpandChunkPayload(buf.readVarInt(), buf.readVarInt())
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record TogglePinPayload(String questId) implements CustomPayload {
        public static final Id<TogglePinPayload> ID = new Id<>(Identifier.of(OnechunkMod.MOD_ID, "toggle_pin"));
        public static final PacketCodec<PacketByteBuf, TogglePinPayload> CODEC = PacketCodec.of(
                (value, buf) -> buf.writeString(value.questId == null ? "" : value.questId, 128),
                buf -> new TogglePinPayload(buf.readString(128))
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }
}
