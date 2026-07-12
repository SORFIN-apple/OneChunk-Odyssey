package com.chunkbound.config;

import com.chunkbound.quest.Quest;
import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ChunkboundConfig {
    public boolean enabled = true;

    @SerializedName("starting-radius-chunks")
    public int startingRadiusChunks = 0;

    @SerializedName("chunks-per-quest")
    public int chunksPerQuest = 1;

    @SerializedName("questline-completion-reward-chunks")
    public int questlineCompletionRewardChunks = 0;

    @SerializedName("use-world-border")
    public boolean useWorldBorder = false;

    @SerializedName("void-chunk-mode")
    public boolean voidChunkMode = true;

    @SerializedName("void-work-blocks-per-tick")
    public int voidWorkBlocksPerTick = 1024;

    public AdvancementConfig advancements = new AdvancementConfig();
    public DailyConfig daily = new DailyConfig();
    public MessageConfig messages = new MessageConfig();
    public SoundConfig sounds = new SoundConfig();
    public List<Quest> quests = defaultQuests();

    public static List<Quest> defaultQuests() {
        List<Quest> quests = new ArrayList<>();
        quests.add(Quest.mineBlockTag("collect_logs", "Chop 8 logs", "minecraft:logs", 8, 1));
        quests.add(Quest.craftItem("craft_crafting_table", "Make a crafting table", "minecraft:crafting_table", 1, 1));
        quests.add(Quest.craftItem("craft_wooden_pickaxe", "Make a wooden pickaxe", "minecraft:wooden_pickaxe", 1, 1));
        quests.add(Quest.mineBlockTag("collect_cobblestone", "Mine 24 stone", "minecraft:stone_ore_replaceables", 24, 1));
        quests.add(Quest.craftItem("craft_furnace", "Craft a furnace", "minecraft:furnace", 1, 1));
        quests.add(Quest.mineBlockTag("collect_coal", "Mine 4 coal ore", "minecraft:coal_ores", 4, 1));
        quests.add(Quest.mineBlockTag("collect_raw_iron", "Mine 4 iron ore", "minecraft:iron_ores", 4, 1));
        quests.add(Quest.craftItem("craft_shield", "Make a shield", "minecraft:shield", 1, 1));
        quests.add(Quest.craftItem("craft_chest", "Build a chest", "minecraft:chest", 1, 1));
        quests.add(Quest.collectItem("craft_torches", "Make 8 torches", "minecraft:torch", 8, 1));
        quests.add(Quest.collectItem("collect_bread", "Bake 3 bread", "minecraft:bread", 3, 1));
        quests.add(Quest.collectItem("collect_iron_ingots", "Smelt 8 iron ingots", "minecraft:iron_ingot", 8, 2));
        quests.add(Quest.craftItem("craft_iron_pickaxe", "Make an iron pickaxe", "minecraft:iron_pickaxe", 1, 2));
        quests.add(Quest.craftItemTag("craft_bed", "Make a bed", "minecraft:beds", 1, 2));
        quests.add(Quest.craftItemTag("craft_boat", "Build a boat", "minecraft:boats", 1, 1));
        quests.add(Quest.craftItem("craft_fishing_rod", "Make a fishing rod", "minecraft:fishing_rod", 1, 1));
        quests.add(Quest.craftItem("craft_barrel", "Make a barrel", "minecraft:barrel", 1, 1));
        quests.add(Quest.craftItem("craft_item_frame", "Make an item frame", "minecraft:item_frame", 1, 1));
        quests.add(Quest.craftItem("craft_smoker", "Make a smoker", "minecraft:smoker", 1, 1));
        quests.add(Quest.craftItem("craft_blast_furnace", "Make a blast furnace", "minecraft:blast_furnace", 1, 2));
        quests.add(Quest.killMob("kill_zombies", "Clear out 2 zombies", "minecraft:zombie", 2, 1));
        quests.add(Quest.killMob("kill_skeletons", "Rattle 2 skeletons", "minecraft:skeleton", 2, 1));
        quests.add(Quest.killMob("kill_creeper", "Survive 1 creeper", "minecraft:creeper", 1, 1));
        quests.add(Quest.mineBlockTag("collect_copper", "Mine 4 copper ore", "minecraft:copper_ores", 4, 1));
        quests.add(Quest.collectItem("collect_redstone", "Collect 8 redstone dust", "minecraft:redstone", 8, 1));
        quests.add(Quest.collectItem("collect_lapis", "Collect 4 lapis lazuli", "minecraft:lapis_lazuli", 4, 1));
        quests.add(Quest.craftItem("craft_campfire", "Make a campfire", "minecraft:campfire", 1, 1));
        quests.add(Quest.collectItem("collect_gold_ingots", "Smelt 2 gold ingots", "minecraft:gold_ingot", 2, 1));
        quests.add(Quest.mineBlock("mine_deepslate", "Mine 8 deepslate", "minecraft:deepslate", 8, 1));
        quests.add(Quest.collectItem("collect_amethyst_shard", "Find an amethyst shard", "minecraft:amethyst_shard", 1, 2));
        quests.add(Quest.collectItem("collect_glass", "Smelt 16 glass", "minecraft:glass", 16, 1));
        quests.add(Quest.craftItem("craft_lantern", "Make a lantern", "minecraft:lantern", 1, 1));
        quests.add(Quest.craftItem("craft_flower_pot", "Make a flower pot", "minecraft:flower_pot", 1, 1));
        quests.add(Quest.craftItem("craft_painting", "Make a painting", "minecraft:painting", 1, 1));
        quests.add(Quest.collectItem("collect_netherrack", "Gather 16 netherrack", "minecraft:netherrack", 16, 1));
        quests.add(Quest.collectItem("collect_quartz", "Collect 8 quartz", "minecraft:quartz", 8, 1));
        quests.add(Quest.collectItem("collect_glowstone_dust", "Collect 4 glowstone dust", "minecraft:glowstone_dust", 4, 1));
        quests.add(Quest.killMob("kill_blaze", "Defeat a blaze", "minecraft:blaze", 1, 2));
        quests.add(Quest.killMob("kill_ghast", "Defeat a ghast", "minecraft:ghast", 1, 3));
        quests.add(Quest.collectItem("collect_crying_obsidian", "Find crying obsidian", "minecraft:crying_obsidian", 1, 2));
        quests.add(Quest.collectItem("collect_ancient_debris", "Find ancient debris", "minecraft:ancient_debris", 1, 5));
        return quests;
    }

    public static List<Quest> defaultDailyQuests() {
        List<Quest> quests = new ArrayList<>();
        quests.add(Quest.mineBlockTag("daily_chop_logs", "Chop 6 logs", "minecraft:logs", 6, 1));
        quests.add(Quest.mineBlockTag("daily_mine_stone", "Mine 20 stone", "minecraft:stone_ore_replaceables", 20, 1));
        quests.add(Quest.collectItem("daily_make_torches", "Make 8 torches", "minecraft:torch", 8, 1));
        quests.add(Quest.collectItem("daily_bake_bread", "Bake 2 bread", "minecraft:bread", 2, 1));
        quests.add(Quest.collectItem("daily_collect_wheat", "Collect 6 wheat", "minecraft:wheat", 6, 1));
        quests.add(Quest.collectItem("daily_collect_carrots", "Collect 6 carrots", "minecraft:carrot", 6, 1));
        quests.add(Quest.collectItem("daily_collect_potatoes", "Collect 6 potatoes", "minecraft:potato", 6, 1));
        quests.add(Quest.collectItem("daily_bake_potatoes", "Bake 3 potatoes", "minecraft:baked_potato", 3, 1));
        quests.add(Quest.collectItem("daily_smelt_iron", "Smelt 3 iron ingots", "minecraft:iron_ingot", 3, 1));
        quests.add(Quest.mineBlockTag("daily_mine_coal", "Mine 3 coal ore", "minecraft:coal_ores", 3, 1));
        quests.add(Quest.mineBlockTag("daily_mine_copper", "Mine 3 copper ore", "minecraft:copper_ores", 3, 1));
        quests.add(Quest.collectItem("daily_collect_redstone", "Collect 6 redstone dust", "minecraft:redstone", 6, 1));
        quests.add(Quest.collectItem("daily_collect_lapis", "Collect 3 lapis lazuli", "minecraft:lapis_lazuli", 3, 1));
        quests.add(Quest.craftItem("daily_craft_ladder", "Craft ladders", "minecraft:ladder", 3, 1));
        quests.add(Quest.craftItem("daily_craft_lantern", "Craft a lantern", "minecraft:lantern", 1, 1));
        quests.add(Quest.craftItem("daily_craft_flower_pot", "Craft a flower pot", "minecraft:flower_pot", 1, 1));
        quests.add(Quest.craftItem("daily_craft_painting", "Craft a painting", "minecraft:painting", 1, 1));
        quests.add(Quest.killMob("daily_kill_zombies", "Defeat 2 zombies", "minecraft:zombie", 2, 1));
        quests.add(Quest.killMob("daily_kill_skeletons", "Defeat 2 skeletons", "minecraft:skeleton", 2, 1));
        quests.add(Quest.killMob("daily_kill_spider", "Defeat a spider", "minecraft:spider", 1, 1));
        quests.add(Quest.killMob("daily_kill_creeper", "Defeat a creeper", "minecraft:creeper", 1, 1));
        quests.add(Quest.collectItem("daily_collect_bones", "Collect 4 bones", "minecraft:bone", 4, 1));
        quests.add(Quest.collectItem("daily_collect_string", "Collect 4 string", "minecraft:string", 4, 1));
        quests.add(Quest.collectItem("daily_collect_rotten_flesh", "Collect 4 rotten flesh", "minecraft:rotten_flesh", 4, 1));
        quests.add(Quest.collectItem("daily_collect_dirt", "Collect 16 dirt", "minecraft:dirt", 16, 1));
        quests.add(Quest.collectItem("daily_collect_cobblestone", "Collect 16 cobblestone", "minecraft:cobblestone", 16, 1));
        quests.add(Quest.collectItem("daily_collect_apples", "Collect 4 apples", "minecraft:apple", 4, 1));
        quests.add(Quest.collectItem("daily_collect_sticks", "Collect 16 sticks", "minecraft:stick", 16, 1));
        quests.add(Quest.collectItem("daily_collect_milk", "Fill a milk bucket", "minecraft:milk_bucket", 1, 1));
        quests.add(Quest.collectItem("daily_collect_cod", "Catch 3 cod", "minecraft:cod", 3, 1));
        quests.add(Quest.collectItem("daily_collect_salmon", "Catch 3 salmon", "minecraft:salmon", 3, 1));
        quests.add(Quest.collectItem("daily_collect_gold", "Collect 2 gold ingots", "minecraft:gold_ingot", 2, 1));
        quests.add(Quest.mineBlock("daily_mine_deepslate", "Mine 8 deepslate", "minecraft:deepslate", 8, 1));
        quests.add(Quest.collectItem("daily_collect_amethyst", "Find an amethyst shard", "minecraft:amethyst_shard", 1, 2));
        quests.add(Quest.collectItem("daily_collect_glass", "Smelt 8 glass", "minecraft:glass", 8, 1));
        quests.add(Quest.collectItem("daily_collect_bricks", "Make 8 bricks", "minecraft:brick", 8, 1));
        quests.add(Quest.craftItem("daily_craft_oak_sign", "Craft an oak sign", "minecraft:oak_sign", 1, 1));
        quests.add(Quest.craftItem("daily_craft_stone_pickaxe", "Craft a stone pickaxe", "minecraft:stone_pickaxe", 1, 1));
        quests.add(Quest.craftItem("daily_craft_stone_axe", "Craft a stone axe", "minecraft:stone_axe", 1, 1));
        quests.add(Quest.craftItem("daily_craft_stone_shovel", "Craft a stone shovel", "minecraft:stone_shovel", 1, 1));
        quests.add(Quest.craftItem("daily_craft_furnace", "Craft a furnace", "minecraft:furnace", 1, 1));
        quests.add(Quest.collectItem("daily_collect_charcoal", "Collect 4 charcoal", "minecraft:charcoal", 4, 1));
        quests.add(Quest.collectItem("daily_collect_white_wool", "Collect 6 white wool", "minecraft:white_wool", 6, 1));
        quests.add(Quest.collectItem("daily_collect_eggs", "Collect 3 eggs", "minecraft:egg", 3, 1));
        quests.add(Quest.collectItem("daily_collect_leather", "Collect 2 leather", "minecraft:leather", 2, 1));
        quests.add(Quest.collectItem("daily_collect_feathers", "Collect 4 feathers", "minecraft:feather", 4, 1));
        quests.add(Quest.collectItem("daily_collect_ink_sac", "Collect an ink sac", "minecraft:ink_sac", 1, 1));
        quests.add(Quest.collectItem("daily_collect_sugar_cane", "Collect 6 sugar cane", "minecraft:sugar_cane", 6, 1));
        quests.add(Quest.collectItem("daily_collect_clay_ball", "Collect 8 clay balls", "minecraft:clay_ball", 8, 1));
        quests.add(Quest.collectItem("daily_collect_netherrack", "Collect 16 netherrack", "minecraft:netherrack", 16, 1));
        quests.add(Quest.collectItem("daily_collect_quartz", "Collect 8 quartz", "minecraft:quartz", 8, 1));
        quests.add(Quest.collectItem("daily_collect_glowstone", "Collect 4 glowstone dust", "minecraft:glowstone_dust", 4, 1));
        quests.add(Quest.killMob("daily_kill_blaze", "Defeat a blaze", "minecraft:blaze", 1, 2));
        quests.add(Quest.killMob("daily_kill_ghast", "Defeat a ghast", "minecraft:ghast", 1, 3));
        quests.add(Quest.collectItem("daily_collect_crying_obsidian", "Collect crying obsidian", "minecraft:crying_obsidian", 1, 2));
        quests.add(Quest.collectItem("daily_collect_blackstone", "Collect 12 blackstone", "minecraft:blackstone", 12, 1));
        quests.add(Quest.collectItem("daily_collect_basalt", "Collect 12 basalt", "minecraft:basalt", 12, 1));
        quests.add(Quest.collectItem("daily_collect_magma_cream", "Collect magma cream", "minecraft:magma_cream", 1, 2));
        return quests;
    }

    public static class DailyConfig {
        public boolean enabled = true;

        @SerializedName("quests-per-day")
        public int questsPerDay = 5;

        @SerializedName("reward-chunks")
        public int rewardChunks = 1;

        public List<Quest> quests = defaultDailyQuests();
    }

    public static class MessageConfig {
        @SerializedName("quest-completed")
        public String questCompleted = "&aGoal complete! &f+{chunks} chunk ready";

        @SerializedName("completion-title")
        public String completionTitle = "&aQuest complete!";

        @SerializedName("completion-subtitle")
        public String completionSubtitle = "&b+{chunks} expansion chunk";

        @SerializedName("show-title-on-completion")
        public boolean showTitleOnCompletion = false;

        @SerializedName("all-quests-completed")
        public String allQuestsCompleted = "&dAll goals complete. &fBeautiful run!";

        @SerializedName("quest-progress")
        public String questProgress = "&bChunkbound &7| &f{quest}: &a{progress}&7/&a{amount}";

        @SerializedName("quest-started")
        public String questStarted = "&bNew goal: &f{quest}";

        @SerializedName("border-updated")
        public String borderUpdated = "&a* The world stretches wider. &b{chunks} chunks open.";

        @SerializedName("welcome-title")
        public String welcomeTitle = "&b&lChunkbound";

        @SerializedName("welcome-subtitle")
        public String welcomeSubtitle = "&fOne tiny chunk. &bA whole world waiting.";

        @SerializedName("welcome-chat")
        public String welcomeChat = "&b&lChunkbound &8>> &fWelcome! &7One chunk, cozy goals, big adventure.";

        @SerializedName("advancement-reward")
        public String advancementReward = "&dAdvancement: &f{advancement} &7-> &b+{chunks} chunk";

        @SerializedName("questline-completed")
        public String questlineCompleted = "&6&lFree the End! &fChallenge complete. &aThe whole world is open.";

        @SerializedName("chunks-added")
        public String chunksAdded = "&b+{chunks} Chunk Expander &7for &f{reason}&7. Hold it, aim at a locked chunk, right-click.";

        @SerializedName("expanded")
        public String expanded = "&aExpanded {direction}: &f{chunks} chunk. &7Ready: &b{pending}";

        @SerializedName("chunk-opened")
        public String chunkOpened = "&aChunk opened: &f{x}, {z} &7Ready: &b{pending}";

        @SerializedName("chunk-open-failed")
        public String chunkOpenFailed = "&cAim at a locked neighboring chunk.";

        @SerializedName("no-pending-chunks")
        public String noPendingChunks = "&cNo chunks ready yet. &7Complete a goal first.";

        @SerializedName("daily-started")
        public String dailyStarted = "&eDaily goals refreshed! &7Use &f/chunkbound quest &7to peek.";

        @SerializedName("daily-completed")
        public String dailyCompleted = "&eDaily goal complete: &f{quest} &7-> &b+{chunks} chunk";
    }

    public static class SoundConfig {
        public boolean enabled = true;

        public String welcome = "minecraft:block.beacon.activate";

        @SerializedName("quest-progress")
        public String questProgress = "minecraft:block.note_block.hat";

        @SerializedName("quest-completed")
        public String questCompleted = "minecraft:ui.toast.challenge_complete";

        @SerializedName("quest-started")
        public String questStarted = "minecraft:block.note_block.pling";

        @SerializedName("all-quests-completed")
        public String allQuestsCompleted = "minecraft:ui.toast.challenge_complete";

        @SerializedName("admin-action")
        public String adminAction = "minecraft:block.note_block.chime";

        @SerializedName("reload")
        public String reload = "minecraft:block.amethyst_block.chime";

        @SerializedName("advancement-reward")
        public String advancementReward = "minecraft:entity.player.levelup";

        @SerializedName("questline-completed")
        public String questlineCompleted = "minecraft:ui.toast.challenge_complete";

        public float volume = 0.8F;
        public float pitch = 1.0F;
    }

    public static class AdvancementConfig {
        public boolean enabled = true;

        @SerializedName("reward-chunks")
        public int rewardChunks = 0;

        @SerializedName("special-rewards")
        public Map<String, Integer> specialRewards = defaultSpecialRewards();

        private static Map<String, Integer> defaultSpecialRewards() {
            Map<String, Integer> rewards = new LinkedHashMap<>();
            rewards.put("minecraft:story/mine_stone", 1);
            rewards.put("minecraft:story/upgrade_tools", 1);
            rewards.put("minecraft:story/smelt_iron", 2);
            rewards.put("minecraft:story/iron_tools", 2);
            rewards.put("minecraft:story/mine_diamond", 4);
            rewards.put("minecraft:story/form_obsidian", 3);
            rewards.put("minecraft:story/enter_the_nether", 7);
            rewards.put("minecraft:nether/obtain_blaze_rod", 4);
            return rewards;
        }
    }
}
