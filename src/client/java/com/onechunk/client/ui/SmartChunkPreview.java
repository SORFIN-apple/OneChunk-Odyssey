package com.onechunk.client.ui;

import com.onechunk.client.ClientState;
import com.onechunk.item.ModItems;
import com.onechunk.util.ChunkMath;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class SmartChunkPreview {
    private static final double PREVIEW_HEIGHT = 1.6D;

    private SmartChunkPreview() {
    }

    public static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || !ClientState.hasSnapshot() || !ClientState.get().enabled || ClientState.get().challengeCompleted) {
            return;
        }
        if (!isHoldingExpander(player)) {
            return;
        }
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (matrices == null || consumers == null) {
            return;
        }

        Target target = resolveTarget(player, context.tickCounter().getTickDelta(false));
        if (target == null) return;

        double minX;
        double maxX;
        double minZ;
        double maxZ;
        if (target.inNether()) {
            int[] start = ClientState.netherStartForOverworld(target.owChunkX(), target.owChunkZ());
            minX = start[0] * 16.0D;
            maxX = (start[0] + 2) * 16.0D;
            minZ = start[1] * 16.0D;
            maxZ = (start[1] + 2) * 16.0D;
        } else {
            minX = target.owChunkX() * 16.0D;
            maxX = minX + 16.0D;
            minZ = target.owChunkZ() * 16.0D;
            maxZ = minZ + 16.0D;
        }

        double minY = Math.floor(player.getY()) + 0.04D;
        double maxY = minY + PREVIEW_HEIGHT;
        Vec3d cam = context.camera().getPos();

        float r;
        float g;
        float b;
        if (target.canOpen()) {
            if (target.inNether()) {
                r = 0.96F; g = 0.62F; b = 0.04F;
            } else {
                r = 0.13F; g = 0.77F; b = 0.37F;
            }
        } else {
            r = 0.94F; g = 0.27F; b = 0.27F;
        }

        VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());
        WorldRenderer.drawBox(
                matrices,
                lines,
                minX - cam.x,
                minY - cam.y,
                minZ - cam.z,
                maxX - cam.x,
                maxY - cam.y,
                maxZ - cam.z,
                r, g, b, 0.92F
        );
    }

    public static boolean isHoldingExpander(ClientPlayerEntity player) {
        return player.getMainHandStack().isOf(ModItems.CHUNK_EXPANDER)
                || player.getOffHandStack().isOf(ModItems.CHUNK_EXPANDER);
    }

    public static Target resolveTarget(ClientPlayerEntity player, float tickDelta) {
        if (player.getWorld() == null) return null;
        var dim = player.getWorld().getRegistryKey();
        if (dim != World.OVERWORLD && dim != World.NETHER) return null;

        boolean inNether = dim == World.NETHER;
        Vec3d start = player.getCameraPosVec(tickDelta);
        Vec3d look = player.getRotationVec(tickDelta);
        var snap = ClientState.get();

        int[] hit = ChunkMath.raycastTarget(
                start.x, start.z, look.x, look.z, inNether,
                snap.centerChunkX, snap.centerChunkZ,
                snap.netherBaseChunkX, snap.netherBaseChunkZ,
                ClientState::isOpen, false
        );
        if (hit == null) return null;
        boolean canOpen = snap.pendingChunks > 0 && ClientState.isAdjacentToOpen(hit[0], hit[1]);
        return new Target(hit[0], hit[1], inNether, canOpen);
    }

    public record Target(int owChunkX, int owChunkZ, boolean inNether, boolean canOpen) {
    }
}
