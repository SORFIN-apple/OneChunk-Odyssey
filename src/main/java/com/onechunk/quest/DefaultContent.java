package com.onechunk.quest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DefaultContent {
    private DefaultContent() {
    }

    public static List<Chapter> defaultChapters() {
        List<Chapter> chapters = new ArrayList<>();
        chapters.add(new Chapter("first_light", 1, "I. First Light", "chapter.onechunk.first_light", "minecraft:oak_log", 2, 0x38BDF8));
        chapters.add(new Chapter("iron_age", 2, "II. Iron Age", "chapter.onechunk.iron_age", "minecraft:iron_pickaxe", 3, 0x94A3B8));
        chapters.add(new Chapter("deep_earth", 3, "III. Deep Earth", "chapter.onechunk.deep_earth", "minecraft:diamond", 4, 0x22D3EE));
        chapters.add(new Chapter("the_nether", 4, "IV. The Nether", "chapter.onechunk.the_nether", "minecraft:blaze_rod", 5, 0xF97316));
        chapters.add(new Chapter("free_the_end", 5, "V. Free the End", "chapter.onechunk.free_the_end", "minecraft:ender_eye", 0, 0xC084FC));
        chapters.add(new Chapter("challenges", 6, "VI. Challenges", "chapter.onechunk.challenges", "minecraft:nether_star", 10, 0xF59E0B));
        return chapters;
    }

    public static List<Quest> defaultQuests() {
        List<Quest> q = new ArrayList<>();

        // Chapter 1: First Light
        q.add(Quest.mineBlockTag("collect_logs", "first_light", "Chop 8 logs", "minecraft:logs", 8, 1, "minecraft:oak_log"));
        q.add(Quest.craftItem("craft_crafting_table", "first_light", "Make a crafting table", "minecraft:crafting_table", 1, 1));
        q.add(Quest.craftItem("craft_wooden_pickaxe", "first_light", "Make a wooden pickaxe", "minecraft:wooden_pickaxe", 1, 1));
        q.add(Quest.mineBlockTag("collect_cobblestone", "first_light", "Mine 24 stone / rock", "minecraft:stone_ore_replaceables", 24, 1, "minecraft:cobblestone"));
        q.add(Quest.craftItem("craft_furnace", "first_light", "Craft a furnace", "minecraft:furnace", 1, 1));
        q.add(Quest.mineBlockTag("collect_coal", "first_light", "Mine 4 coal ore", "minecraft:coal_ores", 4, 1, "minecraft:coal"));
        q.add(Quest.collectItem("craft_torches", "first_light", "Craft 8 torches", "minecraft:torch", 8, 1));
        q.add(Quest.craftItem("craft_chest", "first_light", "Craft a chest", "minecraft:chest", 1, 1));
        q.add(Quest.collectItem("collect_bread", "first_light", "Craft 3 bread", "minecraft:bread", 3, 1));
        q.add(Quest.craftItemTag("craft_bed", "first_light", "Make a bed", "minecraft:beds", 1, 2, "minecraft:white_bed"));
        q.add(Quest.craftItem("craft_stone_pickaxe", "first_light", "Craft a stone pickaxe", "minecraft:stone_pickaxe", 1, 1));
        q.add(Quest.collectItem("collect_wheat", "first_light", "Collect 6 wheat", "minecraft:wheat", 6, 1));
        q.add(Quest.collectItem("collect_sand", "first_light", "Collect 12 sand", "minecraft:sand", 12, 1));
        q.add(Quest.craftItemTag("craft_wooden_door", "first_light", "Craft a wooden door", "minecraft:wooden_doors", 1, 1, "minecraft:oak_door"));

        // Chapter 2: Iron Age
        q.add(Quest.mineBlockTag("collect_raw_iron", "iron_age", "Mine 6 iron ore", "minecraft:iron_ores", 6, 1, "minecraft:raw_iron"));
        q.add(Quest.collectItem("collect_iron_ingots", "iron_age", "Smelt 8 iron ingots", "minecraft:iron_ingot", 8, 2));
        q.add(Quest.craftItem("craft_iron_pickaxe", "iron_age", "Make an iron pickaxe", "minecraft:iron_pickaxe", 1, 2));
        q.add(Quest.craftItem("craft_shield", "iron_age", "Make a shield", "minecraft:shield", 1, 1));
        q.add(Quest.collectItem("collect_water_bucket", "iron_age", "Fill a water bucket", "minecraft:water_bucket", 1, 1));
        q.add(Quest.craftItemTag("craft_boat", "iron_age", "Build a boat", "minecraft:boats", 1, 1, "minecraft:oak_boat"));
        q.add(Quest.craftItem("craft_fishing_rod", "iron_age", "Make a fishing rod", "minecraft:fishing_rod", 1, 1));
        q.add(Quest.craftItem("craft_smoker", "iron_age", "Make a smoker", "minecraft:smoker", 1, 1));
        q.add(Quest.craftItem("craft_blast_furnace", "iron_age", "Make a blast furnace", "minecraft:blast_furnace", 1, 2));
        q.add(Quest.killMob("kill_zombies", "iron_age", "Defeat 3 zombies", "minecraft:zombie", 3, 1, "minecraft:rotten_flesh"));
        q.add(Quest.killMob("kill_skeletons", "iron_age", "Defeat 2 skeletons", "minecraft:skeleton", 2, 1, "minecraft:bone"));
        q.add(Quest.killMob("kill_creeper", "iron_age", "Defeat a creeper", "minecraft:creeper", 1, 1, "minecraft:gunpowder"));
        q.add(Quest.killMob("kill_spider", "iron_age", "Defeat 2 spiders", "minecraft:spider", 2, 1, "minecraft:string"));
        q.add(Quest.craftItem("craft_shears", "iron_age", "Craft shears", "minecraft:shears", 1, 1));
        q.add(Quest.craftItem("craft_iron_chestplate", "iron_age", "Craft an iron chestplate", "minecraft:iron_chestplate", 1, 2));
        q.add(Quest.craftItem("craft_anvil", "iron_age", "Craft an anvil", "minecraft:anvil", 1, 2));

        // Chapter 3: Deep Earth
        q.add(Quest.mineBlockTag("collect_copper", "deep_earth", "Mine 6 copper ore", "minecraft:copper_ores", 6, 1, "minecraft:raw_copper"));
        q.add(Quest.mineBlock("mine_deepslate", "deep_earth", "Mine 16 deepslate", "minecraft:deepslate", 16, 1, "minecraft:deepslate"));
        q.add(Quest.collectItem("collect_redstone", "deep_earth", "Collect 12 redstone dust", "minecraft:redstone", 12, 1));
        q.add(Quest.collectItem("collect_lapis", "deep_earth", "Collect 6 lapis lazuli", "minecraft:lapis_lazuli", 6, 1));
        q.add(Quest.collectItem("collect_gold_ingots", "deep_earth", "Smelt 4 gold ingots", "minecraft:gold_ingot", 4, 1));
        q.add(Quest.collectItem("collect_glass", "deep_earth", "Smelt 16 glass", "minecraft:glass", 16, 1));
        q.add(Quest.craftItem("craft_lantern", "deep_earth", "Make a lantern", "minecraft:lantern", 1, 1));
        q.add(Quest.craftItem("craft_campfire", "deep_earth", "Make a campfire", "minecraft:campfire", 1, 1));
        q.add(Quest.collectItem("collect_amethyst_shard", "deep_earth", "Find an amethyst shard", "minecraft:amethyst_shard", 1, 2));
        q.add(Quest.collectItem("collect_diamond", "deep_earth", "Collect 3 diamonds", "minecraft:diamond", 3, 2));
        q.add(Quest.craftItem("craft_enchanting_table", "deep_earth", "Craft an enchanting table", "minecraft:enchanting_table", 1, 3));
        q.add(Quest.craftItem("craft_compass", "deep_earth", "Craft a compass", "minecraft:compass", 1, 2));
        q.add(Quest.craftItem("craft_spyglass", "deep_earth", "Craft a spyglass", "minecraft:spyglass", 1, 1));
        q.add(Quest.craftItem("craft_bookshelf", "deep_earth", "Craft 3 bookshelves", "minecraft:bookshelf", 3, 2));
        q.add(Quest.craftItem("craft_diamond_pickaxe", "deep_earth", "Craft a diamond pickaxe", "minecraft:diamond_pickaxe", 1, 3));

        // Chapter 4: The Nether
        q.add(Quest.collectItem("collect_obsidian", "the_nether", "Gather 10 obsidian", "minecraft:obsidian", 10, 2));
        q.add(Quest.visitBiomeTag("visit_nether", "the_nether", "Enter the Nether", "minecraft:is_nether", 3, "minecraft:netherrack"));
        q.add(Quest.collectItem("collect_netherrack", "the_nether", "Gather 24 netherrack", "minecraft:netherrack", 24, 1));
        q.add(Quest.collectItem("collect_quartz", "the_nether", "Collect 12 quartz", "minecraft:quartz", 12, 1));
        q.add(Quest.collectItem("collect_glowstone_dust", "the_nether", "Collect 8 glowstone dust", "minecraft:glowstone_dust", 8, 1));
        q.add(Quest.killMob("kill_blaze", "the_nether", "Defeat 2 blazes", "minecraft:blaze", 2, 2, "minecraft:blaze_rod"));
        q.add(Quest.killMob("kill_ghast", "the_nether", "Defeat a ghast", "minecraft:ghast", 1, 3, "minecraft:ghast_tear"));
        q.add(Quest.craftItem("craft_brewing_stand", "the_nether", "Craft a brewing stand", "minecraft:brewing_stand", 1, 2));
        q.add(Quest.collectItem("collect_crying_obsidian", "the_nether", "Find crying obsidian", "minecraft:crying_obsidian", 1, 2));
        q.add(Quest.collectItem("collect_ancient_debris", "the_nether", "Find ancient debris", "minecraft:ancient_debris", 1, 4));
        q.add(Quest.collectItem("collect_soul_sand", "the_nether", "Gather 16 soul sand", "minecraft:soul_sand", 16, 1));
        q.add(Quest.collectItem("collect_blackstone", "the_nether", "Gather 24 blackstone", "minecraft:blackstone", 24, 1));
        q.add(Quest.collectItem("collect_nether_wart", "the_nether", "Collect 6 nether wart", "minecraft:nether_wart", 6, 2));
        q.add(Quest.killMob("kill_wither_skeleton", "the_nether", "Defeat a wither skeleton", "minecraft:wither_skeleton", 1, 3, "minecraft:wither_skeleton_skull"));
        q.add(Quest.advancement("adv_find_bastion", "the_nether", "Find a bastion remnant", "minecraft:nether/find_bastion", 4, "minecraft:gilded_blackstone"));

        // Chapter 5: Free the End
        q.add(Quest.collectItem("collect_ender_pearls", "free_the_end", "Collect 6 ender pearls", "minecraft:ender_pearl", 6, 2));
        q.add(Quest.craftItem("craft_eyes_of_ender", "free_the_end", "Craft 6 eyes of ender", "minecraft:ender_eye", 6, 3));
        q.add(Quest.craftItem("craft_bow", "free_the_end", "Craft a bow", "minecraft:bow", 1, 1));
        q.add(Quest.collectItem("collect_arrows", "free_the_end", "Collect 16 arrows", "minecraft:arrow", 16, 1));
        q.add(Quest.craftItem("craft_golden_apple", "free_the_end", "Craft a golden apple", "minecraft:golden_apple", 1, 2));
        q.add(Quest.killMob("kill_enderman", "free_the_end", "Defeat 3 endermen", "minecraft:enderman", 3, 2, "minecraft:ender_pearl"));
        q.add(Quest.advancement("adv_follow_ender_eye", "free_the_end", "Find the stronghold", "minecraft:story/follow_ender_eye", 4, "minecraft:mossy_stone_bricks"));
        q.add(Quest.advancement("adv_enter_end", "free_the_end", "Enter The End", "minecraft:story/enter_the_end", 3, "minecraft:end_stone"));
        q.add(Quest.collectItem("collect_end_stone", "free_the_end", "Gather 32 end stone", "minecraft:end_stone", 32, 2));
        q.add(Quest.advancement("adv_kill_dragon", "free_the_end", "Free the End", "minecraft:end/kill_dragon", 0, "onechunk:world_core"));

        // Chapter 6: Challenges (optional high-reward endgame trials)
        q.add(Quest.advancement("adv_return_to_sender", "challenges", "Return to Sender", "minecraft:nether/return_to_sender", 6, "minecraft:fire_charge"));
        q.add(Quest.collectItem("collect_netherite_ingot", "challenges", "Forge a netherite ingot", "minecraft:netherite_ingot", 1, 6));
        q.add(Quest.craftItem("craft_netherite_pickaxe", "challenges", "Craft a netherite pickaxe", "minecraft:netherite_pickaxe", 1, 8));
        q.add(Quest.collectItem("collect_trident", "challenges", "Obtain a trident", "minecraft:trident", 1, 6));
        q.add(Quest.killMob("kill_elder_guardian", "challenges", "Defeat an elder guardian", "minecraft:elder_guardian", 1, 8, "minecraft:wet_sponge"));
        q.add(Quest.collectItem("collect_totem", "challenges", "Obtain a totem of undying", "minecraft:totem_of_undying", 1, 8));
        q.add(Quest.craftItem("craft_mace", "challenges", "Craft a mace", "minecraft:mace", 1, 10));
        q.add(Quest.killMob("kill_wither", "challenges", "Defeat the Wither", "minecraft:wither", 1, 10, "minecraft:nether_star"));
        q.add(Quest.craftItem("craft_beacon", "challenges", "Craft a beacon", "minecraft:beacon", 1, 8));
        q.add(Quest.killMob("kill_warden", "challenges", "Defeat a Warden", "minecraft:warden", 1, 12, "minecraft:sculk_catalyst"));

        return q;
    }

    public static List<Quest> defaultDailyQuests() {
        List<Quest> d = new ArrayList<>();
        d.add(Quest.dailyMineBlockTag("daily_chop_logs", "Chop 6 logs", "minecraft:logs", 6, 1, "minecraft:oak_log"));
        d.add(Quest.dailyMineBlockTag("daily_mine_stone", "Mine 20 stone / rock", "minecraft:stone_ore_replaceables", 20, 1, "minecraft:cobblestone"));
        d.add(Quest.dailyMineBlockTag("daily_mine_coal", "Mine 3 coal ore", "minecraft:coal_ores", 3, 1, "minecraft:coal"));
        d.add(Quest.dailyMineBlockTag("daily_mine_copper", "Mine 3 copper ore", "minecraft:copper_ores", 3, 1, "minecraft:raw_copper"));
        d.add(Quest.dailyMineBlock("daily_mine_deepslate", "Mine 8 deepslate", "minecraft:deepslate", 8, 1, "minecraft:deepslate"));
        d.add(Quest.dailyCollect("daily_make_torches", "Make 8 torches", "minecraft:torch", 8, 1));
        d.add(Quest.dailyCollect("daily_bake_bread", "Craft 2 bread", "minecraft:bread", 2, 1));
        d.add(Quest.dailyCollect("daily_collect_wheat", "Collect 6 wheat", "minecraft:wheat", 6, 1));
        d.add(Quest.dailyCollect("daily_collect_carrots", "Collect 6 carrots", "minecraft:carrot", 6, 1));
        d.add(Quest.dailyCollect("daily_collect_potatoes", "Collect 6 potatoes", "minecraft:potato", 6, 1));
        d.add(Quest.dailyCollect("daily_bake_potatoes", "Bake 3 potatoes", "minecraft:baked_potato", 3, 1));
        d.add(Quest.dailyCollect("daily_smelt_iron", "Smelt 3 iron ingots", "minecraft:iron_ingot", 3, 1));
        d.add(Quest.dailyCollect("daily_collect_gold", "Collect 2 gold ingots", "minecraft:gold_ingot", 2, 1));
        d.add(Quest.dailyCollect("daily_collect_redstone", "Collect 6 redstone dust", "minecraft:redstone", 6, 1));
        d.add(Quest.dailyCollect("daily_collect_lapis", "Collect 3 lapis lazuli", "minecraft:lapis_lazuli", 3, 1));
        d.add(Quest.dailyCollect("daily_collect_charcoal", "Collect 4 charcoal", "minecraft:charcoal", 4, 1));
        d.add(Quest.dailyCollect("daily_collect_glass", "Smelt 8 glass", "minecraft:glass", 8, 1));
        d.add(Quest.dailyCollect("daily_collect_bricks", "Smelt 8 brick items", "minecraft:brick", 8, 1));
        d.add(Quest.dailyCollect("daily_collect_dirt", "Collect 16 dirt", "minecraft:dirt", 16, 1));
        d.add(Quest.dailyCollect("daily_collect_cobblestone", "Collect 16 cobblestone", "minecraft:cobblestone", 16, 1));
        d.add(Quest.dailyCollect("daily_collect_apples", "Collect 4 apples", "minecraft:apple", 4, 1));
        d.add(Quest.dailyCollect("daily_collect_sticks", "Collect 16 sticks", "minecraft:stick", 16, 1));
        d.add(Quest.dailyCollect("daily_collect_white_wool", "Collect 6 white wool", "minecraft:white_wool", 6, 1));
        d.add(Quest.dailyCollect("daily_collect_eggs", "Collect 3 eggs", "minecraft:egg", 3, 1));
        d.add(Quest.dailyCollect("daily_collect_leather", "Collect 2 leather", "minecraft:leather", 2, 1));
        d.add(Quest.dailyCollect("daily_collect_feathers", "Collect 4 feathers", "minecraft:feather", 4, 1));
        d.add(Quest.dailyCollect("daily_collect_ink_sac", "Collect an ink sac", "minecraft:ink_sac", 1, 1));
        d.add(Quest.dailyCollect("daily_collect_sugar_cane", "Collect 6 sugar cane", "minecraft:sugar_cane", 6, 1));
        d.add(Quest.dailyCollect("daily_collect_clay_ball", "Collect 8 clay balls", "minecraft:clay_ball", 8, 1));
        d.add(Quest.dailyCollect("daily_collect_milk", "Fill a milk bucket", "minecraft:milk_bucket", 1, 1));
        d.add(Quest.dailyCollect("daily_collect_cod", "Catch 3 cod", "minecraft:cod", 3, 1));
        d.add(Quest.dailyCollect("daily_collect_salmon", "Catch 3 salmon", "minecraft:salmon", 3, 1));
        d.add(Quest.dailyCollect("daily_collect_bones", "Collect 4 bones", "minecraft:bone", 4, 1));
        d.add(Quest.dailyCollect("daily_collect_string", "Collect 4 string", "minecraft:string", 4, 1));
        d.add(Quest.dailyCollect("daily_collect_rotten_flesh", "Collect 4 rotten flesh", "minecraft:rotten_flesh", 4, 1));
        d.add(Quest.dailyCollect("daily_collect_amethyst", "Find an amethyst shard", "minecraft:amethyst_shard", 1, 2));
        d.add(Quest.dailyCollect("daily_collect_netherrack", "Collect 16 netherrack", "minecraft:netherrack", 16, 1));
        d.add(Quest.dailyCollect("daily_collect_quartz", "Collect 8 quartz", "minecraft:quartz", 8, 1));
        d.add(Quest.dailyCollect("daily_collect_glowstone", "Collect 4 glowstone dust", "minecraft:glowstone_dust", 4, 1));
        d.add(Quest.dailyCollect("daily_collect_blackstone", "Collect 12 blackstone", "minecraft:blackstone", 12, 1));
        d.add(Quest.dailyCollect("daily_collect_basalt", "Collect 12 basalt", "minecraft:basalt", 12, 1));
        d.add(Quest.dailyCollect("daily_collect_crying_obsidian", "Collect crying obsidian", "minecraft:crying_obsidian", 1, 2));
        d.add(Quest.dailyCollect("daily_collect_magma_cream", "Collect magma cream", "minecraft:magma_cream", 1, 2));
        d.add(Quest.dailyCraft("daily_craft_ladder", "Craft 3 ladders", "minecraft:ladder", 3, 1));
        d.add(Quest.dailyCraft("daily_craft_lantern", "Craft a lantern", "minecraft:lantern", 1, 1));
        d.add(Quest.dailyCraft("daily_craft_flower_pot", "Craft a flower pot", "minecraft:flower_pot", 1, 1));
        d.add(Quest.dailyCraft("daily_craft_painting", "Craft a painting", "minecraft:painting", 1, 1));
        d.add(Quest.dailyCraft("daily_craft_oak_sign", "Craft an oak sign", "minecraft:oak_sign", 1, 1));
        d.add(Quest.dailyCraft("daily_craft_stone_pickaxe", "Craft a stone pickaxe", "minecraft:stone_pickaxe", 1, 1));
        d.add(Quest.dailyCraft("daily_craft_stone_axe", "Craft a stone axe", "minecraft:stone_axe", 1, 1));
        d.add(Quest.dailyCraft("daily_craft_stone_shovel", "Craft a stone shovel", "minecraft:stone_shovel", 1, 1));
        d.add(Quest.dailyCraft("daily_craft_furnace", "Craft a furnace", "minecraft:furnace", 1, 1));
        d.add(Quest.dailyKill("daily_kill_zombies", "Defeat 2 zombies", "minecraft:zombie", 2, 1, "minecraft:rotten_flesh"));
        d.add(Quest.dailyKill("daily_kill_skeletons", "Defeat 2 skeletons", "minecraft:skeleton", 2, 1, "minecraft:bone"));
        d.add(Quest.dailyKill("daily_kill_spider", "Defeat a spider", "minecraft:spider", 1, 1, "minecraft:string"));
        d.add(Quest.dailyKill("daily_kill_creeper", "Defeat a creeper", "minecraft:creeper", 1, 1, "minecraft:gunpowder"));
        d.add(Quest.dailyKill("daily_kill_blaze", "Defeat a blaze", "minecraft:blaze", 1, 2, "minecraft:blaze_rod"));
        d.add(Quest.dailyKill("daily_kill_ghast", "Defeat a ghast", "minecraft:ghast", 1, 3, "minecraft:ghast_tear"));
        d.add(Quest.dailyMineBlock("daily_mine_sand", "Mine 16 sand", "minecraft:sand", 16, 1, "minecraft:sand"));
        d.add(Quest.dailyMineBlock("daily_mine_gravel", "Mine 16 gravel", "minecraft:gravel", 16, 1, "minecraft:gravel"));
        d.add(Quest.dailyMineBlockTag("daily_mine_iron", "Mine 3 iron ore", "minecraft:iron_ores", 3, 1, "minecraft:raw_iron"));
        d.add(Quest.dailyCraft("daily_craft_chest", "Craft 2 chests", "minecraft:chest", 2, 1));
        d.add(Quest.dailyCraft("daily_craft_fence", "Craft 6 oak fences", "minecraft:oak_fence", 6, 1));
        d.add(Quest.dailyCraft("daily_craft_bookshelf", "Craft a bookshelf", "minecraft:bookshelf", 1, 2));
        d.add(Quest.dailyCraft("daily_craft_campfire", "Craft a campfire", "minecraft:campfire", 1, 1));
        d.add(Quest.dailyCraft("daily_craft_shield", "Craft a shield", "minecraft:shield", 1, 1));
        d.add(Quest.dailyCollect("daily_collect_flint", "Collect 4 flint", "minecraft:flint", 4, 1));
        d.add(Quest.dailyCollect("daily_collect_kelp", "Collect 12 kelp", "minecraft:kelp", 12, 1));
        d.add(Quest.dailyCollect("daily_collect_pumpkin", "Collect 4 pumpkins", "minecraft:pumpkin", 4, 1));
        d.add(Quest.dailyKill("daily_kill_enderman", "Defeat an enderman", "minecraft:enderman", 1, 2, "minecraft:ender_pearl"));
        return d;
    }

    public static Map<String, Integer> defaultAdvancementRewards() {
        Map<String, Integer> rewards = new LinkedHashMap<>();
        rewards.put("minecraft:story/mine_stone", 1);
        rewards.put("minecraft:story/upgrade_tools", 1);
        rewards.put("minecraft:story/smelt_iron", 2);
        rewards.put("minecraft:story/iron_tools", 2);
        rewards.put("minecraft:story/mine_diamond", 4);
        rewards.put("minecraft:story/form_obsidian", 3);
        rewards.put("minecraft:story/enter_the_nether", 7);
        rewards.put("minecraft:nether/find_fortress", 3);
        rewards.put("minecraft:nether/obtain_blaze_rod", 4);
        rewards.put("minecraft:story/enchant_item", 2);
        rewards.put("minecraft:husbandry/breed_an_animal", 1);
        rewards.put("minecraft:husbandry/tame_an_animal", 1);
        rewards.put("minecraft:adventure/trade", 2);
        rewards.put("minecraft:nether/distract_piglin", 2);
        rewards.put("minecraft:nether/brew_potion", 2);
        return rewards;
    }
}
