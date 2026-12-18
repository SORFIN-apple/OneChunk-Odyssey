package com.onechunk.quest;

import com.google.gson.annotations.SerializedName;

public class Chapter {
    public String id;
    public int order;
    public String title;

    @SerializedName("title-key")
    public String titleKey;

    @SerializedName("icon-item")
    public String iconItem = "minecraft:grass_block";

    @SerializedName("bonus-chunks")
    public int bonusChunks = 2;

    @SerializedName("accent-color")
    public int accentColor = 0x38BDF8;

    public Chapter() {
    }

    public Chapter(String id, int order, String title, String titleKey, String iconItem, int bonusChunks, int accentColor) {
        this.id = id;
        this.order = order;
        this.title = title;
        this.titleKey = titleKey;
        this.iconItem = iconItem;
        this.bonusChunks = bonusChunks;
        this.accentColor = accentColor;
    }

    public String displayName() {
        return title == null || title.isBlank() ? id : title;
    }
}
