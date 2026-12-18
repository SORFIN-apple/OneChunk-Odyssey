package com.onechunk.progress;

import com.google.gson.annotations.SerializedName;

public class ChunkScout {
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

    public String dimension = "overworld";

    public ChunkScout() {
    }

    public ChunkScout(String biomeId, int surfaceY, boolean hasWater, boolean hasLava, boolean hasBlockEntity, String dimension) {
        this.biomeId = biomeId == null || biomeId.isBlank() ? "minecraft:plains" : biomeId;
        this.surfaceY = surfaceY;
        this.hasWater = hasWater;
        this.hasLava = hasLava;
        this.hasBlockEntity = hasBlockEntity;
        this.dimension = dimension == null || dimension.isBlank() ? "overworld" : dimension;
    }
}
