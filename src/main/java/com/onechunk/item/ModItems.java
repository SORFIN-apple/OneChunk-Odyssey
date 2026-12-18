package com.onechunk.item;

import com.onechunk.OnechunkMod;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

public final class ModItems {
    public static final Item CHUNK_EXPANDER = register("chunk_expander",
            new ChunkExpanderItem(new Item.Settings().maxCount(64).rarity(Rarity.RARE)));

    public static final Item WORLD_CORE = register("world_core",
            new WorldCoreItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()));

    private ModItems() {
    }

    public static void register() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> {
            entries.add(CHUNK_EXPANDER);
            entries.add(WORLD_CORE);
        });
    }

    private static Item register(String name, Item item) {
        return Registry.register(Registries.ITEM, Identifier.of(OnechunkMod.MOD_ID, name), item);
    }
}
