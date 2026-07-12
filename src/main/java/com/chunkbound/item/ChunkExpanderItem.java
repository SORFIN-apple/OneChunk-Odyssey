package com.chunkbound.item;

import com.chunkbound.ChunkboundMod;
import com.chunkbound.quest.QuestManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class ChunkExpanderItem extends Item {
    public ChunkExpanderItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient()) {
            return TypedActionResult.success(stack);
        }

        QuestManager questManager = ChunkboundMod.getQuestManager();
        if (!(user instanceof ServerPlayerEntity player) || questManager == null) {
            return TypedActionResult.fail(stack);
        }

        if (questManager.expandLookedChunk(player)) {
            if (!player.isCreative()) {
                stack.decrement(1);
            }
            return TypedActionResult.success(stack);
        }

        return TypedActionResult.fail(stack);
    }
}
