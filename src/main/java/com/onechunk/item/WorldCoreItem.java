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

public class WorldCoreItem extends Item {
    public WorldCoreItem(Settings settings) {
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

        if (!player.isSneaking()) {
            player.sendMessage(Text.translatable("item.onechunk.world_core.confirm").formatted(Formatting.LIGHT_PURPLE), true);
            return TypedActionResult.pass(stack);
        }

        if (questManager.unbindWorld(player)) {
            if (!player.isCreative()) {
                stack.decrement(1);
            }
            return TypedActionResult.success(stack);
        }
        return TypedActionResult.fail(stack);
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return true;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.onechunk.world_core.tooltip.1").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.onechunk.world_core.tooltip.2").formatted(Formatting.LIGHT_PURPLE));
        tooltip.add(Text.translatable("item.onechunk.world_core.tooltip.3").formatted(Formatting.DARK_GRAY));
    }
}
