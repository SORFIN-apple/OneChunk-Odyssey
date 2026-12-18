package com.onechunk.item;

import com.onechunk.OnechunkMod;
import com.onechunk.quest.QuestManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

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

        QuestManager questManager = OnechunkMod.getQuestManager();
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

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.onechunk.chunk_expander.tooltip.1").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.onechunk.chunk_expander.tooltip.2").formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("item.onechunk.chunk_expander.tooltip.3").formatted(Formatting.DARK_GRAY));
        tooltip.add(Text.translatable("item.onechunk.chunk_expander.tooltip.4").formatted(Formatting.DARK_AQUA));
    }
}
