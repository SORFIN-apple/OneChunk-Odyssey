package com.chunkbound.quest;

import com.google.gson.annotations.SerializedName;

public class Quest {
    public String id;
    public QuestType type;
    public String title;
    public String block;

    @SerializedName("block-tag")
    public String blockTag;

    public String item;

    @SerializedName("item-tag")
    public String itemTag;

    public String entity;
    public String advancement;
    public int amount;

    @SerializedName("reward-chunks")
    public int rewardChunks = 1;

    public static Quest mineBlock(String id, String title, String block, int amount, int rewardChunks) {
        Quest quest = new Quest();
        quest.id = id;
        quest.title = title;
        quest.type = QuestType.MINE_BLOCK;
        quest.block = block;
        quest.amount = amount;
        quest.rewardChunks = rewardChunks;
        return quest;
    }

    public static Quest mineBlockTag(String id, String title, String blockTag, int amount, int rewardChunks) {
        Quest quest = mineBlock(id, title, null, amount, rewardChunks);
        quest.blockTag = blockTag;
        return quest;
    }

    public static Quest collectItem(String id, String title, String item, int amount, int rewardChunks) {
        Quest quest = new Quest();
        quest.id = id;
        quest.title = title;
        quest.type = QuestType.COLLECT_ITEM;
        quest.item = item;
        quest.amount = amount;
        quest.rewardChunks = rewardChunks;
        return quest;
    }

    public static Quest collectItemTag(String id, String title, String itemTag, int amount, int rewardChunks) {
        Quest quest = collectItem(id, title, null, amount, rewardChunks);
        quest.itemTag = itemTag;
        return quest;
    }

    public static Quest craftItem(String id, String title, String item, int amount, int rewardChunks) {
        Quest quest = collectItem(id, title, item, amount, rewardChunks);
        quest.type = QuestType.CRAFT_ITEM;
        return quest;
    }

    public static Quest craftItemTag(String id, String title, String itemTag, int amount, int rewardChunks) {
        Quest quest = collectItemTag(id, title, itemTag, amount, rewardChunks);
        quest.type = QuestType.CRAFT_ITEM;
        return quest;
    }

    public static Quest killMob(String id, String title, String entity, int amount, int rewardChunks) {
        Quest quest = new Quest();
        quest.id = id;
        quest.title = title;
        quest.type = QuestType.KILL_MOB;
        quest.entity = entity;
        quest.amount = amount;
        quest.rewardChunks = rewardChunks;
        return quest;
    }

    public static Quest advancement(String id, String title, String advancement, int rewardChunks) {
        Quest quest = new Quest();
        quest.id = id;
        quest.title = title;
        quest.type = QuestType.ADVANCEMENT;
        quest.advancement = advancement;
        quest.amount = 1;
        quest.rewardChunks = rewardChunks;
        return quest;
    }

    public String displayName() {
        return title == null || title.isBlank() ? id : title;
    }

    public int rewardChunksOrDefault(int fallback) {
        return rewardChunks > 0 ? rewardChunks : fallback;
    }
}
