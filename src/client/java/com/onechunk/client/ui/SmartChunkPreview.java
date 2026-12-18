package com.onechunk.client.ui;

import com.onechunk.client.ClientState;
import com.onechunk.item.ModItems;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class SmartChunkPreview {
    private static final double PREVIEW_DISTANCE = 96.0D;
    private static final double PREVIEW_STEP = 0.5D;
    private static final double PREVIEW_HEIGHT = 0.25D;

    private SmartChunkPreview() {
    }

    public static void render(WorldRenderContext context) {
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
                r = 0.96F; g = 0.62F; b = 0.04F; // Amber 2x2 Nether
            } else {
                r = 0.13F; g = 0.77F; b = 0.37F; // Emerald openable
            }
        } else {
            r = 0.94F; g = 0.27F; b = 0.27F; // Red invalid / no charges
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
                r, g, b, 0.95F
        );
    }

    public static boolean isHoldingExpander(ClientPlayerEntity player) {
        return player.getMainHandStack().isOf(ModItems.CHUNK_EXPANDER)
                || player.getOffHandStack().isOf(ModItems.CHUNK_EXPANDER);
    }

    public static Target resolveTarget(ClientPlayerEntity player, float tickDelta) {
        if (player.getWorld() == null) return null;
        Vec3d start = player.getCameraPosVec(tickDelta);
        Vec3d look = player.getRotationVec(tickDelta);
        double horiz = Math.sqrt(look.x * look.x + look.z * look.z);
        if (horiz < 0.05D) return null;

        boolean inNether = player.getWorld().getRegistryKey() == World.NETHER;
        double dx = look.x / horiz;
        double dz = look.z / horiz;
        int curX = ChunkSectionPos.getSectionCoord(start.x);
        int curZ = ChunkSectionPos.getSectionCoord(start.z);
        int[] startOw = inNether ? ClientState.overworldChunkForNether(curX, curZ) : new int[]{curX, curZ};
        Target firstDifferent = null;

        for (double dist = 0.0D; dist <= PREVIEW_DISTANCE; dist += PREVIEW_STEP) {
            int cx = ChunkSectionPos.getSectionCoord(start.x + dx * dist);
            int cz = ChunkSectionPos.getSectionCoord(start.z + dz * dist);
            int[] ow = inNether ? ClientState.overworldChunkForNether(cx, cz) : new int[]{cx, cz};
            if (ow[0] == startOw[0] && ow[1] == startOw[1]) continue;

            if (!ClientState.isOpen(ow[0], ow[1])) {
                boolean canOpen = ClientState.get().pendingChunks > 0 && ClientState.isAdjacentToOpen(ow[0], ow[1]);
                Target t = new Target(ow[0], ow[1], inNether, canOpen);
                if (canOpen) return t;
                if (firstDifferent == null) firstDifferent = t;
            }
        }
        return firstDifferent;
    }

    public record Target(int owChunkX, int owChunkZ, boolean inNether, boolean canOpen) {
    }
}
