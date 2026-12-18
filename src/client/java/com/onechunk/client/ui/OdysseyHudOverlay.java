package com.onechunk.client.ui;

import com.onechunk.client.ClientState;
import com.onechunk.network.OdysseySnapshot;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.resource.language.I18n;

import java.util.List;

public final class OdysseyHudOverlay {
    private OdysseyHudOverlay() {
    }

    public static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden || !ClientState.hasSnapshot()) {
            return;
        }
        if (client.currentScreen instanceof OdysseyJournalScreen) {
            return;
        }
        if (!ClientState.get().enabled) {
            return;
        }

        TextRenderer tr = client.textRenderer;
        int sw = client.getWindow().getScaledWidth();
        int sh = client.getWindow().getScaledHeight();
        if (ClientState.isHudVisible()) {
            renderTracker(ctx, tr, sw);
        }
        if (SmartChunkPreview.isHoldingExpander(player)) {
            renderScoutChip(ctx, tr, player, tickCounter.getTickDelta(false), sw, sh);
        }
    }

    private static void renderTracker(DrawContext ctx, TextRenderer tr, int screenW) {
        OdysseySnapshot snap = ClientState.get();
        List<OdysseySnapshot.QuestEntry> tracked = ClientState.trackedQuests();

        int x = 8;
        int y = 8;
        int w = Math.min(156, Math.max(118, screenW - 16));
        int lineH = 22;
        boolean showFooter = snap.dailyEnabled && !snap.challengeCompleted;
        int h = 24 + tracked.size() * lineH + (showFooter ? 14 : 0);

        OdysseyTheme.drawBox(ctx, x, y, w, h, 0xB80F172A, snap.pendingChunks > 0 ? 0xAA38BDF8 : 0xAA334155);

        ctx.drawText(tr, "Onechunk", x + 7, y + 6, OdysseyTheme.ACCENT, true);
        String ready = I18n.translate("ui.onechunk.hud.ready", snap.pendingChunks);
        ctx.drawText(tr, ready, x + w - tr.getWidth(ready) - 7, y + 6, snap.pendingChunks > 0 ? OdysseyTheme.ACCENT : OdysseyTheme.TEXT_MUTED, false);

        int qy = y + 20;
        for (OdysseySnapshot.QuestEntry q : tracked) {
            String prog = q.completed ? I18n.translate("ui.onechunk.done_short") : (q.progress + "/" + q.amount);
            int progW = tr.getWidth(prog);
            String title = OdysseyTheme.trim(tr, ClientState.questTitle(q), w - progW - 20);
            ctx.drawText(tr, title, x + 7, qy, q.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);
            ctx.drawText(tr, prog, x + w - progW - 7, qy, q.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT_MUTED, false);
            float ratio = q.amount <= 0 ? 1.0F : (float) q.progress / q.amount;
            OdysseyTheme.drawProgressBar(ctx, x + 7, qy + 11, w - 14, 3, ratio, q.completed ? OdysseyTheme.SUCCESS : (q.daily ? OdysseyTheme.AMBER : OdysseyTheme.ACCENT));
            qy += lineH;
        }

        if (showFooter) {
            int done = ClientState.dailyDoneCount();
            int total = snap.dailyQuests == null ? 0 : snap.dailyQuests.size();
            String foot = OdysseyTheme.trim(tr, I18n.translate("ui.onechunk.hud.daily", done, total, ClientState.formatCountdown()), w - 42);
            ctx.drawText(tr, foot, x + 7, qy + 1, OdysseyTheme.AMBER, false);
            String keys = "[J][H]";
            ctx.drawText(tr, keys, x + w - tr.getWidth(keys) - 7, qy + 1, OdysseyTheme.TEXT_DIM, false);
        }
    }

    private static void renderScoutChip(DrawContext ctx, TextRenderer tr, ClientPlayerEntity player, float tickDelta, int screenW, int screenH) {
        SmartChunkPreview.Target target = SmartChunkPreview.resolveTarget(player, tickDelta);
        if (target == null) return;

        OdysseySnapshot.ChunkEntry info = ClientState.chunkInfo(target.owChunkX(), target.owChunkZ());
        String statusKey = target.canOpen()
                ? (target.inNether() ? "ui.onechunk.scout.open_nether" : "ui.onechunk.scout.open")
                : (ClientState.get().pendingChunks <= 0 ? "ui.onechunk.map.no_charges" : "ui.onechunk.scout.not_adjacent");
        int color = target.canOpen()
                ? (target.inNether() ? OdysseyTheme.AMBER : OdysseyTheme.SUCCESS)
                : OdysseyTheme.DANGER;

        String line1 = I18n.translate(statusKey) + "  [" + target.owChunkX() + ", " + target.owChunkZ() + "]";
        StringBuilder details = new StringBuilder();
        if (info == null || info.biomeId == null || info.biomeId.isBlank()) {
            details.append(I18n.translate("ui.onechunk.unknown_biome"));
        } else {
            if (target.inNether()) {
                details.append(I18n.translate("ui.onechunk.scout.overworld_prefix"));
            }
            details.append(ClientState.biomeLabel(info.biomeId));
            if (!info.unscouted) {
                details.append(" • Y~").append(info.surfaceY);
            }
            if (info.hasSurfaceWater) {
                details.append(" • ").append(I18n.translate("ui.onechunk.scout.water_surface"));
            }
            if (info.hasSurfaceLava) {
                details.append(" • ").append(I18n.translate("ui.onechunk.scout.lava_surface_short"));
            } else if (info.hasDeepLava) {
                String ly = info.lavaY > Integer.MIN_VALUE ? (" Y~" + info.lavaY) : "";
                details.append(" • ").append(I18n.translate("ui.onechunk.scout.lava_deep_short")).append(ly);
            }
            if (info.hasLootContainer) {
                details.append(" • ").append(I18n.translate("ui.onechunk.scout.loot"));
            } else if (info.hasBlockEntity) {
                details.append(" • ").append(I18n.translate("ui.onechunk.scout.container"));
            }
        }

        int maxBoxW = Math.max(120, screenW - 12);
        String line1Trim = OdysseyTheme.trim(tr, line1, maxBoxW - 18);
        String line2Trim = OdysseyTheme.trim(tr, details.toString(), maxBoxW - 18);
        int boxW = Math.min(maxBoxW, Math.max(tr.getWidth(line1Trim), tr.getWidth(line2Trim)) + 18);
        int boxH = 26;
        int bx = (screenW - boxW) / 2;
        int by = screenH / 2 + 16;
        OdysseyTheme.drawBox(ctx, bx, by, boxW, boxH, 0xCC0F172A, color);
        ctx.drawCenteredTextWithShadow(tr, line1Trim, bx + boxW / 2, by + 4, color);
        ctx.drawCenteredTextWithShadow(tr, line2Trim, bx + boxW / 2, by + 15, OdysseyTheme.TEXT_MUTED);
    }
}
