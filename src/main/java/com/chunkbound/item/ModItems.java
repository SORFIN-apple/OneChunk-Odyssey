package com.chunkbound.item;

import com.chunkbound.ChunkboundMod;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

public final class ModItems {
    public static final Item CHUNK_EXPANDER = register("chunk_expander", new ChunkExpanderItem(new Item.Settings()
            .maxCount(64)
            .rarity(Rarity.UNCOMMON)));

    private ModItems() {
    }

    public static void register() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(CHUNK_EXPANDER));
    }

    private static Item register(String path, Item item) {
        return Registry.register(Registries.ITEM, Identifier.of(ChunkboundMod.MOD_ID, path), item);
    }
}
