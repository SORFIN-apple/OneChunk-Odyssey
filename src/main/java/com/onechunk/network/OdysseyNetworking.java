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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class OdysseyNetworking {
    private static final Gson GSON = new Gson();
    public static final int MAX_JSON_LENGTH = 262_144;
    private static final long SYNC_COOLDOWN_MS = 1000L;
    private static final long PIN_COOLDOWN_MS = 200L;
    private static final long EXPAND_COOLDOWN_MS = 250L;

    private static final Map<UUID, Long> lastSyncRequest = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastPinRequest = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastExpandRequest = new ConcurrentHashMap<>();
    private static boolean registered;

    private OdysseyNetworking() {
    }

    public static void onPlayerDisconnect(UUID uuid) {
        if (uuid == null) return;
        lastSyncRequest.remove(uuid);
        lastPinRequest.remove(uuid);
        lastExpandRequest.remove(uuid);
    }

    public static void clearRateLimits() {
        lastSyncRequest.clear();
        lastPinRequest.clear();
        lastExpandRequest.clear();
    }

    private static boolean allowRate(Map<UUID, Long> map, UUID uuid, long cooldownMs) {
        long now = System.currentTimeMillis();
        Long prev = map.get(uuid);
        if (prev != null && now - prev < cooldownMs) {
            return false;
        }
        map.put(uuid, now);
        return true;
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
        ServerPlayNetworking.registerGlobalReceiver(RequestSyncPayload.ID, (payload, context) -> {
            if (!allowRate(lastSyncRequest, context.player().getUuid(), SYNC_COOLDOWN_MS)) {
                return;
            }
            context.server().execute(() -> {
                var qm = OnechunkMod.getQuestManager();
                if (qm != null) {
                    sendState(context.player(), qm.buildSnapshot(context.player()));
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ExpandChunkPayload.ID, (payload, context) -> {
            if (!allowRate(lastExpandRequest, context.player().getUuid(), EXPAND_COOLDOWN_MS)) {
                return;
            }
            context.server().execute(() -> {
                var qm = OnechunkMod.getQuestManager();
                if (qm != null) {
                    qm.expandChunkFromMap(context.player(), payload.chunkX(), payload.chunkZ());
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(TogglePinPayload.ID, (payload, context) -> {
            if (!allowRate(lastPinRequest, context.player().getUuid(), PIN_COOLDOWN_MS)) {
                return;
            }
            context.server().execute(() -> {
                var qm = OnechunkMod.getQuestManager();
                if (qm != null) {
                    qm.togglePin(context.player(), payload.questId());
                }
            });
        });
    }

    public static void sendState(ServerPlayerEntity player, OdysseySnapshot snapshot) {
        if (player == null || snapshot == null || !ServerPlayNetworking.canSend(player, SyncStatePayload.ID)) {
            return;
        }
        String json = encodeWithTruncationFallback(snapshot);
        if (json.length() > MAX_JSON_LENGTH) {
            OnechunkMod.LOGGER.warn("Odyssey snapshot still exceeded max length ({}) after truncation; skipping chunk list.", json.length());
            snapshot.chunks = new ArrayList<>();
            snapshot.biomePalette = new ArrayList<>();
            snapshot.mapTruncated = true;
            json = GSON.toJson(snapshot);
            if (json.length() > MAX_JSON_LENGTH) {
                return;
            }
        }
        ServerPlayNetworking.send(player, new SyncStatePayload(json));
    }

    public static String encodeWithTruncationFallback(OdysseySnapshot snapshot) {
        String json = GSON.toJson(snapshot);
        if (json.length() <= MAX_JSON_LENGTH || snapshot.chunks == null || snapshot.chunks.isEmpty()) {
            return json;
        }
        // Keep frontier + closest open chunks around the player so HUD/Journal never freeze silently
        int px = snapshot.playerChunkX;
        int pz = snapshot.playerChunkZ;
        List<int[]> sorted = new ArrayList<>(snapshot.chunks);
        sorted.sort(Comparator.comparingInt((int[] c) -> (c.length > 4 && (c[4] & OdysseySnapshot.FLAG_OPEN) == 0) ? 0 : 1)
                .thenComparingLong(c -> {
                    long dx = c[0] - px;
                    long dz = c[1] - pz;
                    return dx * dx + dz * dz;
                }));
        int limit = sorted.size();
        while (limit > 0) {
            limit = (int) (limit * 0.7D);
            snapshot.chunks = new ArrayList<>(sorted.subList(0, limit));
            snapshot.mapTruncated = true;
            json = GSON.toJson(snapshot);
            if (json.length() <= MAX_JSON_LENGTH) {
                OnechunkMod.LOGGER.warn("Odyssey snapshot truncated to {} chunks ({} chars) to fit packet limit.", limit, json.length());
                return json;
            }
        }
        return json;
    }

    public static void sendOpenJournal(ServerPlayerEntity player, int tabIndex) {
        if (player == null || !ServerPlayNetworking.canSend(player, OpenJournalPayload.ID)) {
            return;
        }
        ServerPlayNetworking.send(player, new OpenJournalPayload(Math.max(0, Math.min(3, tabIndex))));
    }

    public static OdysseySnapshot parseSnapshot(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            OdysseySnapshot snap = GSON.fromJson(json, OdysseySnapshot.class);
            if (snap != null) {
                snap.normalize();
            }
            return snap;
        } catch (Exception exception) {
            OnechunkMod.LOGGER.error("Failed to parse Odyssey state snapshot.", exception);
            return null;
        }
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
