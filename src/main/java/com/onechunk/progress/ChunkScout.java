package com.onechunk.progress;

import com.google.gson.annotations.SerializedName;

public class ChunkScout {
    public static final int CURRENT_SCOUT_VERSION = 2;

    @SerializedName("biome-id")
    public String biomeId = "minecraft:plains";

    @SerializedName("surface-y")
    public int surfaceY = 64;

    @SerializedName("has-water")
    public boolean hasWater;

    @SerializedName("has-lava")
    public boolean hasLava;

    @SerializedName("has-block-entity")
    public boolean hasBlockEntity;

    @SerializedName("has-surface-water")
    public boolean hasSurfaceWater;

    @SerializedName("has-deep-water")
    public boolean hasDeepWater;

    @SerializedName("has-surface-lava")
    public boolean hasSurfaceLava;

    @SerializedName("has-deep-lava")
    public boolean hasDeepLava;

    @SerializedName("lava-y")
    public int lavaY = Integer.MIN_VALUE;

    @SerializedName("has-loot-container")
    public boolean hasLootContainer;

    @SerializedName("scout-version")
    public int scoutVersion;

    // Packed chunk-local (localX << 4) | localZ (0..255), or -1 if unknown
    @SerializedName("water-pos")
    public int waterPos = -1;

    @SerializedName("lava-pos")
    public int lavaPos = -1;

    @SerializedName("loot-pos")
    public int lootPos = -1;

    public ChunkScout() {
    }

    public ChunkScout(
            String biomeId,
            int surfaceY,
            boolean hasSurfaceWater,
            boolean hasDeepWater,
            boolean hasSurfaceLava,
            boolean hasDeepLava,
            int lavaY,
            boolean hasBlockEntity,
            boolean hasLootContainer,
            int scoutVersion,
            int waterPos,
            int lavaPos,
            int lootPos
    ) {
        this.biomeId = biomeId == null || biomeId.isBlank() ? "" : biomeId;
        this.surfaceY = surfaceY;
        this.hasSurfaceWater = hasSurfaceWater;
        this.hasDeepWater = hasDeepWater;
        this.hasSurfaceLava = hasSurfaceLava;
        this.hasDeepLava = hasDeepLava;
        this.lavaY = lavaY;
        this.hasWater = hasSurfaceWater;
        this.hasLava = hasSurfaceLava;
        this.hasBlockEntity = hasBlockEntity;
        this.hasLootContainer = hasLootContainer;
        this.scoutVersion = scoutVersion;
        this.waterPos = waterPos;
        this.lavaPos = lavaPos;
        this.lootPos = lootPos;
    }

    public static int packLocalXZ(int localX, int localZ) {
        int lx = Math.max(0, Math.min(15, localX));
        int lz = Math.max(0, Math.min(15, localZ));
        return (lx << 4) | lz;
    }

    public boolean isLegacyOrPlaceholder() {
        return scoutVersion < CURRENT_SCOUT_VERSION;
    }

    public boolean isRealScan() {
        return scoutVersion >= CURRENT_SCOUT_VERSION;
    }

    public static ChunkScout legacyFromFlags(String biomeId, int surfaceY, boolean legacyWater, boolean legacyLava, boolean hasBlockEntity) {
        ChunkScout s = new ChunkScout();
        s.biomeId = biomeId == null || biomeId.isBlank() ? "" : biomeId;
        s.surfaceY = surfaceY;
        s.hasWater = legacyWater;
        s.hasLava = legacyLava;
        s.hasSurfaceWater = false;
        s.hasDeepWater = legacyWater;
        s.hasSurfaceLava = false;
        s.hasDeepLava = legacyLava;
        s.lavaY = Integer.MIN_VALUE;
        s.hasBlockEntity = hasBlockEntity;
        s.hasLootContainer = false;
        s.scoutVersion = 1; // legacy snapshot without surface/deep distinction
        return s;
    }

    public static ChunkScout placeholder(String biomeId, int surfaceY) {
        ChunkScout s = new ChunkScout();
        s.biomeId = biomeId == null || biomeId.isBlank() ? "" : biomeId;
        s.surfaceY = surfaceY;
        s.scoutVersion = 0; // unscouted fallback
        return s;
    }
}
