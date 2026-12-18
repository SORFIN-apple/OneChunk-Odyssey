package com.onechunk.quest;

import com.google.gson.annotations.SerializedName;

public class Quest {
    public String id;

    @SerializedName("chapter-id")
    public String chapterId = "first_light";

    public QuestType type;
    public String title;

    @SerializedName("title-key")
    public String titleKey;

    public String block;

    @SerializedName("block-tag")
    public String blockTag;

    public String item;

    @SerializedName("item-tag")
    public String itemTag;

    public String entity;
    public String advancement;
    public String biome;

    @SerializedName("biome-tag")
    public String biomeTag;

    @SerializedName("icon-item")
    public String iconItem;

    public int amount = 1;

    @SerializedName("reward-chunks")
    public int rewardChunks = -1;

    public static Quest mineBlock(String id, String chapterId, String title, String block, int amount, int rewardChunks, String iconItem) {
        Quest q = new Quest();
        q.id = id;
        q.chapterId = chapterId;
        q.title = title;
        q.titleKey = "quest.onechunk." + id;
        q.type = QuestType.MINE_BLOCK;
        q.block = block;
        q.amount = amount;
        q.rewardChunks = rewardChunks;
        q.iconItem = iconItem;
        return q;
    }

    public static Quest mineBlockTag(String id, String chapterId, String title, String blockTag, int amount, int rewardChunks, String iconItem) {
        Quest q = mineBlock(id, chapterId, title, null, amount, rewardChunks, iconItem);
        q.blockTag = blockTag;
        return q;
    }

    public static Quest collectItem(String id, String chapterId, String title, String item, int amount, int rewardChunks) {
        Quest q = new Quest();
        q.id = id;
        q.chapterId = chapterId;
        q.title = title;
        q.titleKey = "quest.onechunk." + id;
        q.type = QuestType.COLLECT_ITEM;
        q.item = item;
        q.amount = amount;
        q.rewardChunks = rewardChunks;
        q.iconItem = item;
        return q;
    }

    public static Quest craftItem(String id, String chapterId, String title, String item, int amount, int rewardChunks) {
        Quest q = collectItem(id, chapterId, title, item, amount, rewardChunks);
        q.type = QuestType.CRAFT_ITEM;
        return q;
    }

    public static Quest craftItemTag(String id, String chapterId, String title, String itemTag, int amount, int rewardChunks, String iconItem) {
        Quest q = new Quest();
        q.id = id;
        q.chapterId = chapterId;
        q.title = title;
        q.titleKey = "quest.onechunk." + id;
        q.type = QuestType.CRAFT_ITEM;
        q.itemTag = itemTag;
        q.amount = amount;
        q.rewardChunks = rewardChunks;
        q.iconItem = iconItem;
        return q;
    }

    public static Quest killMob(String id, String chapterId, String title, String entity, int amount, int rewardChunks, String iconItem) {
        Quest q = new Quest();
        q.id = id;
        q.chapterId = chapterId;
        q.title = title;
        q.titleKey = "quest.onechunk." + id;
        q.type = QuestType.KILL_MOB;
        q.entity = entity;
        q.amount = amount;
        q.rewardChunks = rewardChunks;
        q.iconItem = iconItem;
        return q;
    }

    public static Quest advancement(String id, String chapterId, String title, String advancement, int rewardChunks, String iconItem) {
        Quest q = new Quest();
        q.id = id;
        q.chapterId = chapterId;
        q.title = title;
        q.titleKey = "quest.onechunk." + id;
        q.type = QuestType.ADVANCEMENT;
        q.advancement = advancement;
        q.amount = 1;
        q.rewardChunks = rewardChunks;
        q.iconItem = iconItem;
        return q;
    }

    public static Quest visitBiomeTag(String id, String chapterId, String title, String biomeTag, int rewardChunks, String iconItem) {
        Quest q = new Quest();
        q.id = id;
        q.chapterId = chapterId;
        q.title = title;
        q.titleKey = "quest.onechunk." + id;
        q.type = QuestType.VISIT_BIOME;
        q.biomeTag = biomeTag;
        q.amount = 1;
        q.rewardChunks = rewardChunks;
        q.iconItem = iconItem;
        return q;
    }

    public static Quest dailyMineBlock(String id, String title, String block, int amount, int rewardChunks, String iconItem) {
        return mineBlock(id, "daily", title, block, amount, rewardChunks, iconItem);
    }

    public static Quest dailyMineBlockTag(String id, String title, String blockTag, int amount, int rewardChunks, String iconItem) {
        return mineBlockTag(id, "daily", title, blockTag, amount, rewardChunks, iconItem);
    }

    public static Quest dailyCollect(String id, String title, String item, int amount, int rewardChunks) {
        return collectItem(id, "daily", title, item, amount, rewardChunks);
    }

    public static Quest dailyCraft(String id, String title, String item, int amount, int rewardChunks) {
        return craftItem(id, "daily", title, item, amount, rewardChunks);
    }

    public static Quest dailyKill(String id, String title, String entity, int amount, int rewardChunks, String iconItem) {
        return killMob(id, "daily", title, entity, amount, rewardChunks, iconItem);
    }

    public String displayName() {
        return title == null || title.isBlank() ? id : title;
    }

    public String resolvedTitleKey() {
        return titleKey == null || titleKey.isBlank() ? "quest.onechunk." + id : titleKey;
    }

    public String resolvedIconItem() {
        if (iconItem != null && !iconItem.isBlank()) {
            return iconItem;
        }
        if (item != null && !item.isBlank()) {
            return item;
        }
        if (block != null && !block.isBlank()) {
            return block;
        }
        return "onechunk:chunk_expander";
    }

    public int rewardChunksOrDefault(int fallback) {
        return rewardChunks >= 0 ? rewardChunks : fallback;
    }
}
