package com.chunkbound.client;

import com.chunkbound.item.ModItems;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class ChunkboundClient implements ClientModInitializer {
    private static final double PREVIEW_DISTANCE = 96.0D;
    private static final double PREVIEW_STEP = 0.5D;
    private static final double PREVIEW_HEIGHT = 0.12D;

    @Override
    public void onInitializeClient() {
        WorldRenderEvents.AFTER_ENTITIES.register(ChunkboundClient::renderChunkPreview);
    }

    private static void renderChunkPreview(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || !isHoldingExpander(player)) {
            return;
        }

        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (matrices == null || consumers == null) {
            return;
        }

        float tickDelta = context.tickCounter().getTickDelta(false);
        PreviewTarget target = previewTarget(player, tickDelta);
        if (target == null) {
            return;
        }

        int chunkX = target.chunkX();
        int chunkZ = target.chunkZ();

        double minX = chunkX * 16.0D;
        double maxX = minX + 16.0D;
        double minZ = chunkZ * 16.0D;
        double maxZ = minZ + 16.0D;
        double minY = target.y();
        double maxY = minY + PREVIEW_HEIGHT;

        Vec3d camera = context.camera().getPos();
        VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());
        WorldRenderer.drawBox(
                matrices,
                lines,
                minX - camera.x,
                minY - camera.y,
                minZ - camera.z,
                maxX - camera.x,
                maxY - camera.y,
                maxZ - camera.z,
                0.1F,
                0.65F,
                1.0F,
                0.95F
        );
    }

    private static boolean isHoldingExpander(ClientPlayerEntity player) {
        return player.getMainHandStack().isOf(ModItems.CHUNK_EXPANDER)
                || player.getOffHandStack().isOf(ModItems.CHUNK_EXPANDER);
    }

    private static PreviewTarget previewTarget(ClientPlayerEntity player, float tickDelta) {
        Vec3d start = player.getCameraPosVec(tickDelta);
        Vec3d look = player.getRotationVec(tickDelta);
        double horizontalLength = Math.sqrt(look.x * look.x + look.z * look.z);
        if (horizontalLength < 0.05D) {
            return null;
        }

        double directionX = look.x / horizontalLength;
        double directionZ = look.z / horizontalLength;
        int currentChunkX = ChunkSectionPos.getSectionCoord(player.getX());
        int currentChunkZ = ChunkSectionPos.getSectionCoord(player.getZ());
        PreviewTarget firstDifferentChunk = null;

        for (double distance = 0.0D; distance <= PREVIEW_DISTANCE; distance += PREVIEW_STEP) {
            int chunkX = ChunkSectionPos.getSectionCoord(start.x + directionX * distance);
            int chunkZ = ChunkSectionPos.getSectionCoord(start.z + directionZ * distance);
            if (chunkX == currentChunkX && chunkZ == currentChunkZ) {
                continue;
            }

            PreviewTarget target = new PreviewTarget(chunkX, chunkZ, Math.floor(player.getY()) + 0.03D);
            if (firstDifferentChunk == null) {
                firstDifferentChunk = target;
            }
            if (isLikelyVoidChunk(player, chunkX, chunkZ)) {
                return target;
            }
        }

        return firstDifferentChunk;
    }

    private static boolean isLikelyVoidChunk(ClientPlayerEntity player, int chunkX, int chunkZ) {
        if (MinecraftClient.getInstance().world == null) {
            return false;
        }

        int minY = Math.max(MinecraftClient.getInstance().world.getBottomY(), MathHelper.floor(player.getY()) - 24);
        int maxY = Math.min(MinecraftClient.getInstance().world.getBottomY() + MinecraftClient.getInstance().world.getHeight() - 1, MathHelper.floor(player.getY()) + 8);
        int startX = chunkX * 16;
        int startZ = chunkZ * 16;
        int[][] samples = {
                {startX + 4, startZ + 4},
                {startX + 8, startZ + 8},
                {startX + 12, startZ + 4},
                {startX + 4, startZ + 12},
                {startX + 12, startZ + 12}
        };

        BlockPos.Mutable mutable = new BlockPos.Mutable();
        for (int[] sample : samples) {
            for (int y = minY; y <= maxY; y++) {
                mutable.set(sample[0], y, sample[1]);
                if (!MinecraftClient.getInstance().world.getBlockState(mutable).isAir()) {
                    return false;
                }
            }
        }
        return true;
    }

    private record PreviewTarget(int chunkX, int chunkZ, double y) {
    }
}
