package com.onechunk.client.ui;

import com.onechunk.client.ClientState;
import com.onechunk.network.OdysseyNetworking;
import com.onechunk.network.OdysseySnapshot;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

public class OdysseyJournalScreen extends Screen {
    private static final int TAB_QUESTS = 0;
    private static final int TAB_DAILY = 1;
    private static final int TAB_MAP = 2;
    private static final int TAB_MILESTONES = 3;

    private static final int FILTER_ACTIVE = 0;
    private static final int FILTER_ALL = 1;
    private static final int FILTER_DONE = 2;

    private int activeTab;
    private String selectedChapterId;
    private int questFilter = FILTER_ACTIVE;
    private double scrollOffset;
    private double maxScroll;

    // Map camera state (relative to centerChunk)
    private double mapPanX;
    private double mapPanZ;
    private int mapTileSize = 20;
    private boolean draggingMap;
    private double dragStartX;
    private double dragStartY;
    private boolean draggedMoved;

    // Computed layout
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    public OdysseyJournalScreen(int initialTab) {
        super(Text.translatable("ui.onechunk.title"));
        this.activeTab = MathHelper.clamp(initialTab, 0, 3);
    }

    @Override
    protected void init() {
        panelW = Math.min(this.width - 24, 520);
        panelH = Math.min(this.height - 24, 300);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        if (selectedChapterId == null && !ClientState.get().chapters.isEmpty()) {
            selectedChapterId = ClientState.get().chapters.get(0).id;
            for (OdysseySnapshot.ChapterEntry ch : ClientState.get().chapters) {
                if (!ch.completed && ch.doneCount < ch.totalCount) {
                    selectedChapterId = ch.id;
                    break;
                }
            }
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Rendered explicitly before the panel in render() so blur never covers the UI itself.
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.applyBlur(delta);
        ctx.fill(0, 0, this.width, this.height, OdysseyTheme.BACKDROP);

        OdysseyTheme.drawBox(ctx, panelX, panelY, panelW, panelH, OdysseyTheme.PANEL_BG, OdysseyTheme.BORDER);
        renderHeader(ctx, mouseX, mouseY);
        renderTabs(ctx, mouseX, mouseY);

        int contentX = panelX + 10;
        int contentY = panelY + 60;
        int contentW = panelW - 20;
        int contentH = panelH - 70;

        switch (activeTab) {
            case TAB_QUESTS -> renderQuestsTab(ctx, contentX, contentY, contentW, contentH, mouseX, mouseY);
            case TAB_DAILY -> renderDailyTab(ctx, contentX, contentY, contentW, contentH, mouseX, mouseY);
            case TAB_MAP -> renderMapTab(ctx, contentX, contentY, contentW, contentH, mouseX, mouseY);
            case TAB_MILESTONES -> renderMilestonesTab(ctx, contentX, contentY, contentW, contentH, mouseX, mouseY);
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    private void renderHeader(DrawContext ctx, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        ctx.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 30, OdysseyTheme.PANEL_HEADER);
        ctx.fill(panelX + 1, panelY + 30, panelX + panelW - 1, panelY + 31, OdysseyTheme.BORDER);

        String title = I18n.translate("ui.onechunk.title");
        ctx.drawText(this.textRenderer, title, panelX + 12, panelY + 11, OdysseyTheme.ACCENT, true);
        int badgeX = panelX + 18 + this.textRenderer.getWidth(title);
        String rebirth = I18n.translate("ui.onechunk.subtitle_tag");
        OdysseyTheme.drawPill(ctx, this.textRenderer, badgeX, panelY + 8, 14, rebirth, 0xFF1E3A5F, OdysseyTheme.ACCENT);

        // Close button
        int closeX = panelX + panelW - 24;
        int closeY = panelY + 7;
        boolean closeHover = inside(mouseX, mouseY, closeX, closeY, 18, 18);
        OdysseyTheme.drawBox(ctx, closeX, closeY, 18, 18, closeHover ? 0xFF3F1D24 : 0xFF1E293B, closeHover ? OdysseyTheme.DANGER : OdysseyTheme.BORDER);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "x", closeX + 9, closeY + 5, OdysseyTheme.TEXT);

        // Ready chunks & Streak pills
        String readyTxt = I18n.translate("ui.onechunk.ready_pill", snap.pendingChunks);
        String streakTxt = I18n.translate("ui.onechunk.streak_pill", snap.dailyStreak);
        int rx = closeX - 8 - OdysseyTheme.pillWidth(this.textRenderer, readyTxt);
        OdysseyTheme.drawPill(ctx, this.textRenderer, rx, panelY + 8, 14, readyTxt, snap.pendingChunks > 0 ? 0xFF0C4A6E : 0xFF1E293B, snap.pendingChunks > 0 ? OdysseyTheme.ACCENT : OdysseyTheme.TEXT_MUTED);
        int sx = rx - 6 - OdysseyTheme.pillWidth(this.textRenderer, streakTxt);
        OdysseyTheme.drawPill(ctx, this.textRenderer, sx, panelY + 8, 14, streakTxt, 0xFF451A03, OdysseyTheme.AMBER);
    }

    private void renderTabs(DrawContext ctx, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        String[] labels = {
                I18n.translate("ui.onechunk.tab.quests"),
                I18n.translate("ui.onechunk.tab.daily") + " (" + ClientState.dailyDoneCount() + "/" + (snap.dailyQuests == null ? 0 : snap.dailyQuests.size()) + ")",
                I18n.translate("ui.onechunk.tab.map") + " (" + snap.unlockedChunks + ")",
                I18n.translate("ui.onechunk.tab.milestones")
        };
        int tabX = panelX + 10;
        int tabY = panelY + 36;
        for (int i = 0; i < labels.length; i++) {
            int w = this.textRenderer.getWidth(labels[i]) + 18;
            boolean active = activeTab == i;
            boolean hover = inside(mouseX, mouseY, tabX, tabY, w, 18);
            int bg = active ? 0xFF1E3A5F : (hover ? OdysseyTheme.CARD_BG_HOVER : OdysseyTheme.CARD_BG);
            int border = active ? OdysseyTheme.BORDER_ACTIVE : OdysseyTheme.BORDER;
            OdysseyTheme.drawBox(ctx, tabX, tabY, w, 18, bg, border);
            ctx.drawCenteredTextWithShadow(this.textRenderer, labels[i], tabX + w / 2, tabY + 5, active ? OdysseyTheme.TEXT : OdysseyTheme.TEXT_MUTED);
            tabX += w + 6;
        }
    }

    private void renderQuestsTab(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        int sideW = Math.min(138, w / 3);
        int listX = x + sideW + 8;
        int listW = w - sideW - 8;

        // Chapter sidebar (dynamic height so all 5 chapters fit on compact GUI scales)
        int chCount = Math.max(1, snap.chapters.size());
        int chGap = 3;
        int chH = chapterSlotHeight(h, chCount, chGap);
        int cy = y;
        for (OdysseySnapshot.ChapterEntry ch : snap.chapters) {
            boolean selected = ch.id.equals(selectedChapterId);
            boolean hover = inside(mouseX, mouseY, x, cy, sideW, chH);
            int bg = selected ? 0xFF1E3A5F : (hover ? OdysseyTheme.CARD_BG_HOVER : OdysseyTheme.CARD_BG);
            int border = selected ? (0xFF000000 | ch.accentColor) : OdysseyTheme.BORDER;
            OdysseyTheme.drawBox(ctx, x, cy, sideW, chH, bg, border);
            ctx.fill(x + 1, cy + 1, x + 4, cy + chH - 1, 0xFF000000 | ch.accentColor);

            int iconY = cy + (chH - 16) / 2 - (chH >= 32 ? 2 : 0);
            ctx.drawItem(ClientState.resolveIcon(ch.iconItem), x + 7, iconY);
            String title = OdysseyTheme.trim(this.textRenderer, ClientState.chapterTitle(ch), sideW - 32);
            if (chH >= 32) {
                ctx.drawText(this.textRenderer, title, x + 27, cy + 5, ch.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);
                String meta = ch.doneCount + "/" + ch.totalCount + (ch.bonusChunks > 0 ? "  +" + ch.bonusChunks : "");
                ctx.drawText(this.textRenderer, meta, x + 27, cy + 16, ch.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT_MUTED, false);
            } else {
                String compact = title + " " + ch.doneCount + "/" + ch.totalCount;
                ctx.drawText(this.textRenderer, OdysseyTheme.trim(this.textRenderer, compact, sideW - 31), x + 26, cy + (chH - 10) / 2, ch.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);
            }

            float ratio = ch.totalCount == 0 ? 0.0F : (float) ch.doneCount / ch.totalCount;
            OdysseyTheme.drawProgressBar(ctx, x + 7, cy + chH - 5, sideW - 13, 3, ratio, ch.completed ? OdysseyTheme.SUCCESS : (0xFF000000 | ch.accentColor));
            cy += chH + chGap;
        }

        // Filter bar
        String[] filters = {
                I18n.translate("ui.onechunk.filter.active"),
                I18n.translate("ui.onechunk.filter.all"),
                I18n.translate("ui.onechunk.filter.done")
        };
        int fx = listX;
        for (int i = 0; i < filters.length; i++) {
            int fw = this.textRenderer.getWidth(filters[i]) + 14;
            boolean active = questFilter == i;
            OdysseyTheme.drawBox(ctx, fx, y, fw, 16, active ? 0xFF1E3A5F : OdysseyTheme.CARD_BG, active ? OdysseyTheme.ACCENT : OdysseyTheme.BORDER);
            ctx.drawCenteredTextWithShadow(this.textRenderer, filters[i], fx + fw / 2, y + 4, active ? OdysseyTheme.TEXT : OdysseyTheme.TEXT_MUTED);
            fx += fw + 5;
        }

        // Filtered quests list
        List<OdysseySnapshot.QuestEntry> filtered = filteredChapterQuests();
        renderQuestCardList(ctx, listX, y + 22, listW, h - 22, filtered, mouseX, mouseY, OdysseyTheme.ACCENT);
    }

    private void renderDailyTab(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        OdysseyTheme.drawBox(ctx, x, y, w, 30, OdysseyTheme.CARD_BG, OdysseyTheme.AMBER);
        int done = ClientState.dailyDoneCount();
        int total = snap.dailyQuests == null ? 0 : snap.dailyQuests.size();

        String dayLine = I18n.translate("ui.onechunk.daily.header", snap.dailyDay, ClientState.formatCountdown());
        ctx.drawText(this.textRenderer, dayLine, x + 10, y + 5, OdysseyTheme.AMBER, true);

        String sweepTxt = snap.dailySweepClaimed
                ? I18n.translate("ui.onechunk.daily.sweep_done")
                : I18n.translate("ui.onechunk.daily.sweep_progress", done, total, snap.dailySweepBonus);
        ctx.drawText(this.textRenderer, sweepTxt, x + 10, y + 17, snap.dailySweepClaimed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT_MUTED, false);

        int barW = Math.min(160, w / 3);
        OdysseyTheme.drawProgressBar(ctx, x + w - barW - 10, y + 11, barW, 8, total == 0 ? 0.0F : (float) done / total, snap.dailySweepClaimed ? OdysseyTheme.SUCCESS : OdysseyTheme.AMBER);

        if (!snap.dailyEnabled) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, I18n.translate("ui.onechunk.daily.disabled"), x + w / 2, y + h / 2, OdysseyTheme.TEXT_MUTED);
            return;
        }
        renderQuestCardList(ctx, x, y + 36, w, h - 36, snap.dailyQuests, mouseX, mouseY, OdysseyTheme.AMBER);
    }

    private void renderQuestCardList(DrawContext ctx, int x, int y, int w, int h, List<OdysseySnapshot.QuestEntry> quests, int mouseX, int mouseY, int accent) {
        if (quests == null || quests.isEmpty()) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, I18n.translate("ui.onechunk.quests.empty"), x + w / 2, y + h / 2 - 4, OdysseyTheme.TEXT_MUTED);
            maxScroll = 0;
            return;
        }

        int cardH = 34;
        int gap = 4;
        int listW = maxScrollNeeded(quests.size(), cardH, gap, h) ? w - 6 : w;
        int totalH = quests.size() * (cardH + gap);
        maxScroll = Math.max(0, totalH - h);
        scrollOffset = MathHelper.clamp(scrollOffset, 0, maxScroll);

        ctx.enableScissor(x, y, x + w, y + h);
        int qy = y - (int) scrollOffset;
        for (OdysseySnapshot.QuestEntry q : quests) {
            if (qy + cardH >= y && qy <= y + h) {
                boolean hover = inside(mouseX, mouseY, x, qy, listW, cardH) && inside(mouseX, mouseY, x, y, w, h);
                int bg = q.completed ? OdysseyTheme.CARD_DONE : (hover ? OdysseyTheme.CARD_BG_HOVER : OdysseyTheme.CARD_BG);
                int border = q.completed ? 0xFF1F6F4A : (ClientState.isPinned(q.id) ? OdysseyTheme.ACCENT : OdysseyTheme.BORDER);
                OdysseyTheme.drawBox(ctx, x, qy, listW, cardH, bg, border);

                ctx.drawItem(ClientState.resolveIcon(q.iconItem), x + 7, qy + 9);

                boolean showPin = !q.completed || ClientState.isPinned(q.id);
                String pinLbl = ClientState.isPinned(q.id) ? I18n.translate("ui.onechunk.pinned") : I18n.translate("ui.onechunk.pin");
                int pinW = showPin ? OdysseyTheme.pillWidth(this.textRenderer, pinLbl) : 0;
                int pinX = x + listW - (showPin ? pinW + 6 : 6);
                int pinY = qy + 5;
                if (showPin) {
                    OdysseyTheme.drawPill(ctx, this.textRenderer, pinX, pinY, 13, pinLbl,
                            ClientState.isPinned(q.id) ? 0xFF0C4A6E : 0xFF0F172A,
                            ClientState.isPinned(q.id) ? OdysseyTheme.ACCENT : OdysseyTheme.TEXT_MUTED);
                }

                String reward = "+" + q.rewardChunks;
                int rwW = OdysseyTheme.pillWidth(this.textRenderer, reward);
                OdysseyTheme.drawPill(ctx, this.textRenderer, pinX - rwW - (showPin ? 4 : 0), pinY, 13, reward,
                        q.completed ? 0xFF14532D : 0xFF172554, q.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.ACCENT);

                int textMaxW = Math.max(40, (pinX - rwW - 8) - (x + 28));
                String title = OdysseyTheme.trim(this.textRenderer, ClientState.questTitle(q), textMaxW);
                ctx.drawText(this.textRenderer, title, x + 28, qy + 6, q.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);

                float ratio = q.amount <= 0 ? 1.0F : (float) q.progress / q.amount;
                int barW = Math.max(40, listW - 92);
                OdysseyTheme.drawProgressBar(ctx, x + 28, qy + 22, barW, 5, ratio, q.completed ? OdysseyTheme.SUCCESS : accent);

                String prog = q.completed ? I18n.translate("ui.onechunk.done") : (q.progress + "/" + q.amount);
                ctx.drawText(this.textRenderer, prog, x + 32 + barW, qy + 20, q.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT_MUTED, false);
            }
            qy += cardH + gap;
        }
        ctx.disableScissor();
        drawScrollbar(ctx, x + w - 3, y, h, totalH);
    }

    private void renderMapTab(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        OdysseyTheme.drawBox(ctx, x, y, w, h, 0xFF090F1C, OdysseyTheme.BORDER);

        int centerScreenX = x + w / 2 + (int) mapPanX;
        int centerScreenY = y + h / 2 + (int) mapPanZ;

        ctx.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);

        // Subtle grid lines
        int tile = mapTileSize;
        int gridColor = 0x1A64748B;
        for (int gx = ((centerScreenX - x) % tile) + x; gx < x + w; gx += tile) {
            ctx.fill(gx, y, gx + 1, y + h, gridColor);
        }
        for (int gy = ((centerScreenY - y) % tile) + y; gy < y + h; gy += tile) {
            ctx.fill(x, gy, x + w, gy + 1, gridColor);
        }

        OdysseySnapshot.ChunkEntry hovered = null;

        // Draw frontier (adjacent locked) chunks
        for (OdysseySnapshot.ChunkEntry ch : snap.frontierChunks) {
            int tx = centerScreenX + (ch.x - snap.centerChunkX) * tile - tile / 2;
            int ty = centerScreenY + (ch.z - snap.centerChunkZ) * tile - tile / 2;
            if (tx + tile < x || tx > x + w || ty + tile < y || ty > y + h) continue;

            boolean isHover = inside(mouseX, mouseY, tx, ty, tile, tile) && inside(mouseX, mouseY, x, y, w, h);
            int baseColor = ClientState.biomeColor(ch.biomeId);
            int tinted = (0x55 << 24) | (baseColor & 0x00FFFFFF);
            int border = snap.pendingChunks > 0 ? (isHover ? 0xFFFFFFFF : OdysseyTheme.ACCENT) : 0xFF475569;
            OdysseyTheme.drawBox(ctx, tx + 1, ty + 1, tile - 2, tile - 2, tinted, border);
            drawScoutPips(ctx, ch, tx, ty, tile);
            if (isHover) hovered = ch;
        }

        // Draw open chunks
        for (OdysseySnapshot.ChunkEntry ch : snap.openChunks) {
            int tx = centerScreenX + (ch.x - snap.centerChunkX) * tile - tile / 2;
            int ty = centerScreenY + (ch.z - snap.centerChunkZ) * tile - tile / 2;
            if (tx + tile < x || tx > x + w || ty + tile < y || ty > y + h) continue;

            boolean isHover = inside(mouseX, mouseY, tx, ty, tile, tile) && inside(mouseX, mouseY, x, y, w, h);
            boolean isCenter = ch.x == snap.centerChunkX && ch.z == snap.centerChunkZ;
            boolean isPlayer = "overworld".equals(snap.playerDimension) && ch.x == snap.playerChunkX && ch.z == snap.playerChunkZ;
            int color = ClientState.biomeColor(ch.biomeId);
            int border = isCenter ? OdysseyTheme.AMBER : (isPlayer ? 0xFFFFFFFF : 0xFF0F172A);
            OdysseyTheme.drawBox(ctx, tx, ty, tile, tile, color, border);
            if (isPlayer && tile >= 10) {
                int dot = Math.max(3, tile / 4);
                ctx.fill(tx + (tile - dot) / 2, ty + (tile - dot) / 2, tx + (tile + dot) / 2, ty + (tile + dot) / 2, 0xFFFFFFFF);
            }
            if (isHover) hovered = ch;
        }

        ctx.disableScissor();

        // Top-left map legend
        String hint = I18n.translate("ui.onechunk.map.hint");
        OdysseyTheme.drawPill(ctx, this.textRenderer, x + 6, y + 6, 14, hint, 0xCC0F172A, OdysseyTheme.TEXT_MUTED);

        // Top-right reset view button
        String resetLbl = I18n.translate("ui.onechunk.map.center");
        int rw = OdysseyTheme.pillWidth(this.textRenderer, resetLbl);
        OdysseyTheme.drawBox(ctx, x + w - rw - 6, y + 6, rw, 15, 0xDD1E293B, OdysseyTheme.BORDER);
        ctx.drawCenteredTextWithShadow(this.textRenderer, resetLbl, x + w - rw / 2 - 6, y + 9, OdysseyTheme.TEXT);

        // Bottom info strip
        String netherHint = I18n.translate("ui.onechunk.map.nether_note");
        ctx.drawText(this.textRenderer, netherHint, x + 8, y + h - 13, OdysseyTheme.TEXT_DIM, false);

        if (hovered != null) {
            List<Text> tooltip = new ArrayList<>();
            String stateTag = hovered.open ? I18n.translate("ui.onechunk.map.open") : I18n.translate("ui.onechunk.map.frontier");
            tooltip.add(Text.literal("[" + hovered.x + ", " + hovered.z + "] • " + stateTag)
                    .withColor(hovered.open ? 0x22C55E : 0x38BDF8));
            tooltip.add(Text.literal(ClientState.biomeLabel(hovered.biomeId) + " • Y~" + hovered.surfaceY)
                    .withColor(0xF1F5F9));
            StringBuilder clues = new StringBuilder();
            if (hovered.hasWater) clues.append(I18n.translate("ui.onechunk.scout.water")).append("  ");
            if (hovered.hasLava) clues.append(I18n.translate("ui.onechunk.scout.lava")).append("  ");
            if (hovered.hasBlockEntity) clues.append(I18n.translate("ui.onechunk.scout.container"));
            if (!clues.isEmpty()) {
                tooltip.add(Text.literal(clues.toString().trim()).withColor(0xF59E0B));
            }
            if (!hovered.open) {
                tooltip.add(Text.translatable(snap.pendingChunks > 0 ? "ui.onechunk.map.click_expand" : "ui.onechunk.map.no_charges")
                        .withColor(snap.pendingChunks > 0 ? 0x38BDF8 : 0xEF4444));
            }
            ctx.drawTooltip(this.textRenderer, tooltip, mouseX, mouseY);
        }
    }

    private void drawScoutPips(DrawContext ctx, OdysseySnapshot.ChunkEntry ch, int tx, int ty, int tile) {
        if (tile < 14) return;
        int px = tx + 3;
        int py = ty + tile - 6;
        if (ch.hasWater) {
            ctx.fill(px, py, px + 3, py + 3, 0xFF38BDF8);
            px += 4;
        }
        if (ch.hasLava) {
            ctx.fill(px, py, px + 3, py + 3, 0xFFF97316);
            px += 4;
        }
        if (ch.hasBlockEntity) {
            ctx.fill(px, py, px + 3, py + 3, 0xFFFACC15);
        }
    }

    private void renderMilestonesTab(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();

        // Controls card
        OdysseyTheme.drawBox(ctx, x, y, w, 34, 0xFF132238, OdysseyTheme.ACCENT);
        ctx.drawText(this.textRenderer, I18n.translate("ui.onechunk.controls.title"), x + 10, y + 6, OdysseyTheme.ACCENT, true);
        ctx.drawText(this.textRenderer, I18n.translate("ui.onechunk.controls.body"), x + 10, y + 18, OdysseyTheme.TEXT_MUTED, false);

        int gridY = y + 42;
        int cols = 2;
        int gap = 6;
        int cardW = (w - gap) / cols;
        int cardH = 26;

        List<OdysseySnapshot.AdvancementEntryDto> list = snap.advancements == null ? List.of() : snap.advancements;
        int rows = (list.size() + 1) / 2;
        maxScroll = Math.max(0, rows * (cardH + gap) - (h - 46));
        scrollOffset = MathHelper.clamp(scrollOffset, 0, maxScroll);

        ctx.enableScissor(x, gridY, x + w, y + h);
        for (int i = 0; i < list.size(); i++) {
            OdysseySnapshot.AdvancementEntryDto adv = list.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = x + col * (cardW + gap);
            int cy = gridY + row * (cardH + gap) - (int) scrollOffset;
            if (cy + cardH < gridY || cy > y + h) continue;

            OdysseyTheme.drawBox(ctx, cx, cy, cardW, cardH, adv.rewarded ? OdysseyTheme.CARD_DONE : OdysseyTheme.CARD_BG, adv.rewarded ? 0xFF1F6F4A : OdysseyTheme.BORDER);
            String rawAdvTitle = (adv.titleKey != null && I18n.hasTranslation(adv.titleKey)) ? I18n.translate(adv.titleKey) : adv.title;
            String title = OdysseyTheme.trim(this.textRenderer, rawAdvTitle, cardW - 56);
            ctx.drawText(this.textRenderer, title, cx + 8, cy + 9, adv.rewarded ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);
            String pill = adv.rewarded ? I18n.translate("ui.onechunk.done") : ("+" + adv.rewardChunks);
            int pw = OdysseyTheme.pillWidth(this.textRenderer, pill);
            OdysseyTheme.drawPill(ctx, this.textRenderer, cx + cardW - pw - 6, cy + 6, 14, pill,
                    adv.rewarded ? 0xFF14532D : 0xFF172554, adv.rewarded ? OdysseyTheme.SUCCESS : OdysseyTheme.PURPLE);
        }
        ctx.disableScissor();
        drawScrollbar(ctx, x + w - 3, gridY, h - 42, rows * (cardH + gap));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        // Close button
        if (inside(mouseX, mouseY, panelX + panelW - 24, panelY + 7, 18, 18)) {
            this.close();
            return true;
        }

        // Tabs
        OdysseySnapshot snap = ClientState.get();
        String[] labels = {
                I18n.translate("ui.onechunk.tab.quests"),
                I18n.translate("ui.onechunk.tab.daily") + " (" + ClientState.dailyDoneCount() + "/" + (snap.dailyQuests == null ? 0 : snap.dailyQuests.size()) + ")",
                I18n.translate("ui.onechunk.tab.map") + " (" + snap.unlockedChunks + ")",
                I18n.translate("ui.onechunk.tab.milestones")
        };
        int tabX = panelX + 10;
        int tabY = panelY + 36;
        for (int i = 0; i < labels.length; i++) {
            int w = this.textRenderer.getWidth(labels[i]) + 18;
            if (inside(mouseX, mouseY, tabX, tabY, w, 18)) {
                activeTab = i;
                scrollOffset = 0;
                return true;
            }
            tabX += w + 6;
        }

        int cx = panelX + 10;
        int cy = panelY + 60;
        int cw = panelW - 20;
        int ch = panelH - 70;

        if (activeTab == TAB_QUESTS) {
            int sideW = Math.min(138, cw / 3);
            int listX = cx + sideW + 8;
            int listW = cw - sideW - 8;

            int chCount = Math.max(1, snap.chapters.size());
            int chGap = 3;
            int chH = chapterSlotHeight(ch, chCount, chGap);
            int chapY = cy;
            for (OdysseySnapshot.ChapterEntry chapter : snap.chapters) {
                if (inside(mouseX, mouseY, cx, chapY, sideW, chH)) {
                    selectedChapterId = chapter.id;
                    scrollOffset = 0;
                    return true;
                }
                chapY += chH + chGap;
            }

            String[] filters = {
                    I18n.translate("ui.onechunk.filter.active"),
                    I18n.translate("ui.onechunk.filter.all"),
                    I18n.translate("ui.onechunk.filter.done")
            };
            int fx = listX;
            for (int i = 0; i < filters.length; i++) {
                int fw = this.textRenderer.getWidth(filters[i]) + 14;
                if (inside(mouseX, mouseY, fx, cy, fw, 16)) {
                    questFilter = i;
                    scrollOffset = 0;
                    return true;
                }
                fx += fw + 5;
            }
            if (handleQuestCardClick(mouseX, mouseY, listX, cy + 22, listW, ch - 22, filteredChapterQuests())) {
                return true;
            }
        } else if (activeTab == TAB_DAILY) {
            if (handleQuestCardClick(mouseX, mouseY, cx, cy + 36, cw, ch - 36, snap.dailyQuests)) {
                return true;
            }
        } else if (activeTab == TAB_MAP) {
            // Reset view button
            String resetLbl = I18n.translate("ui.onechunk.map.center");
            int rw = OdysseyTheme.pillWidth(this.textRenderer, resetLbl);
            if (inside(mouseX, mouseY, cx + cw - rw - 6, cy + 6, rw, 15)) {
                mapPanX = 0;
                mapPanZ = 0;
                mapTileSize = 20;
                return true;
            }
            if (inside(mouseX, mouseY, cx, cy, cw, ch)) {
                draggingMap = true;
                dragStartX = mouseX;
                dragStartY = mouseY;
                draggedMoved = false;
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingMap && activeTab == TAB_MAP) {
            mapPanX += deltaX;
            mapPanZ += deltaY;
            if (Math.abs(mouseX - dragStartX) + Math.abs(mouseY - dragStartY) > 4) {
                draggedMoved = true;
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingMap && activeTab == TAB_MAP) {
            draggingMap = false;
            if (!draggedMoved) {
                tryExpandAtMapPosition(mouseX, mouseY);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void tryExpandAtMapPosition(double mouseX, double mouseY) {
        OdysseySnapshot snap = ClientState.get();
        if (snap.pendingChunks <= 0) return;

        int x = panelX + 10;
        int y = panelY + 60;
        int w = panelW - 20;
        int h = panelH - 70;
        int centerScreenX = x + w / 2 + (int) mapPanX;
        int centerScreenY = y + h / 2 + (int) mapPanZ;
        int tile = mapTileSize;

        for (OdysseySnapshot.ChunkEntry ch : snap.frontierChunks) {
            int tx = centerScreenX + (ch.x - snap.centerChunkX) * tile - tile / 2;
            int ty = centerScreenY + (ch.z - snap.centerChunkZ) * tile - tile / 2;
            if (inside(mouseX, mouseY, tx, ty, tile, tile) && inside(mouseX, mouseY, x, y, w, h)) {
                ClientPlayNetworking.send(new OdysseyNetworking.ExpandChunkPayload(ch.x, ch.z));
                return;
            }
        }
    }

    private boolean handleQuestCardClick(double mouseX, double mouseY, int x, int y, int w, int h, List<OdysseySnapshot.QuestEntry> quests) {
        if (quests == null || !inside(mouseX, mouseY, x, y, w, h)) return false;
        int cardH = 34;
        int gap = 4;
        int qy = y - (int) scrollOffset;
        for (OdysseySnapshot.QuestEntry q : quests) {
            if (inside(mouseX, mouseY, x, qy, w, cardH)) {
                ClientPlayNetworking.send(new OdysseyNetworking.TogglePinPayload(q.id));
                return true;
            }
            qy += cardH + gap;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeTab == TAB_MAP) {
            mapTileSize = MathHelper.clamp(mapTileSize + (verticalAmount > 0 ? 4 : -4), 10, 40);
            return true;
        }
        scrollOffset = MathHelper.clamp(scrollOffset - verticalAmount * 22.0, 0, maxScroll);
        return true;
    }

    private List<OdysseySnapshot.QuestEntry> filteredChapterQuests() {
        List<OdysseySnapshot.QuestEntry> out = new ArrayList<>();
        List<OdysseySnapshot.QuestEntry> all = ClientState.get().mainQuests;
        if (all == null) return out;
        for (OdysseySnapshot.QuestEntry q : all) {
            if (selectedChapterId != null && !selectedChapterId.equals(q.chapterId)) continue;
            if (questFilter == FILTER_ACTIVE && q.completed) continue;
            if (questFilter == FILTER_DONE && !q.completed) continue;
            out.add(q);
        }
        return out;
    }

    private int chapterSlotHeight(int totalH, int count, int gap) {
        return Math.min(38, Math.max(22, (totalH - (count - 1) * gap) / count));
    }

    private boolean maxScrollNeeded(int count, int cardH, int gap, int viewH) {
        return count * (cardH + gap) > viewH;
    }

    private void drawScrollbar(DrawContext ctx, int barX, int barY, int viewH, int totalH) {
        if (totalH <= viewH || viewH <= 0) return;
        ctx.fill(barX, barY, barX + 2, barY + viewH, 0x33475569);
        int thumbH = Math.max(14, Math.round((float) viewH * viewH / totalH));
        int track = Math.max(1, viewH - thumbH);
        int thumbY = barY + (maxScroll <= 0 ? 0 : Math.round((float) (scrollOffset / maxScroll) * track));
        ctx.fill(barX, thumbY, barX + 2, thumbY + thumbH, OdysseyTheme.ACCENT);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(null);
    }
}
