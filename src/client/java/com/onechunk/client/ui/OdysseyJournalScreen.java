package com.onechunk.client.ui;

import com.onechunk.client.ClientState;
import com.onechunk.client.OnechunkClient;
import com.onechunk.network.OdysseyNetworking;
import com.onechunk.network.OdysseySnapshot;
import com.onechunk.util.ChunkMath;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class OdysseyJournalScreen extends Screen {
    private static final int TAB_QUESTS = 0;
    private static final int TAB_DAILY = 1;
    private static final int TAB_MAP = 2;
    private static final int TAB_MILESTONES = 3;

    private static final int FILTER_ACTIVE = 0;
    private static final int FILTER_ALL = 1;
    private static final int FILTER_DONE = 2;

    private static final long UNLOCK_ANIM_MS = 650L;
    private static final double MIN_TILE = 10.0D;
    private static final double MAX_TILE = 42.0D;
    private static final double MAX_PAN_CHUNKS_MARGIN = 12.0D;

    private int activeTab;
    private String selectedChapterId;
    private int questFilter = FILTER_ACTIVE;
    private double scrollOffset;
    private double maxScroll;
    private double chapterScrollOffset;
    private double chapterMaxScroll;

    // Map camera target + smoothed render state
    private double targetPanX;
    private double targetPanZ;
    private double targetTileSize = 22.0D;
    private double renderPanX;
    private double renderPanZ;
    private double renderTileSize = 22.0D;
    private long lastFrameMs;

    private boolean draggingMap;
    private double dragStartX;
    private double dragStartY;
    private boolean draggedMoved;

    // Per-chunk unlock ripple animations (packed chunk key -> startMs)
    private final Map<Long, Long> unlockAnims = new HashMap<>();

    // Clickable hit targets collected during render so hitboxes always match pixels
    private final List<HitRect> hitTargets = new ArrayList<>();
    private final List<Rect> mapBlockedRects = new ArrayList<>();
    private Rect mapViewport = new Rect(0, 0, 0, 0);
    private Rect chapterSidebarViewport = new Rect(0, 0, 0, 0);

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
        panelW = Math.min(this.width - 20, 540);
        panelH = Math.min(this.height - 20, 316);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        lastFrameMs = Util.getMeasuringTimeMs();

        List<OdysseySnapshot.ChapterEntry> chapters = ClientState.get().chapters;
        if (selectedChapterId == null && chapters != null && !chapters.isEmpty()) {
            selectedChapterId = chapters.get(0).id;
            for (OdysseySnapshot.ChapterEntry ch : chapters) {
                if (ch.id != null && !ch.completed && ch.doneCount < ch.totalCount) {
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (OnechunkClient.getOpenJournalKey() != null && OnechunkClient.getOpenJournalKey().matchesKey(keyCode, scanCode)) {
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Rendered explicitly before the panel in render() so blur never covers the UI itself.
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        long now = Util.getMeasuringTimeMs();
        double dt = Math.min(0.1D, Math.max(0.001D, (now - lastFrameMs) / 1000.0D));
        lastFrameMs = now;
        updateMapSmoothing(dt, now);

        this.applyBlur(delta);
        ctx.fill(0, 0, this.width, this.height, OdysseyTheme.BACKDROP);

        hitTargets.clear();
        mapBlockedRects.clear();

        OdysseyTheme.drawBox(ctx, panelX, panelY, panelW, panelH, OdysseyTheme.PANEL_BG, OdysseyTheme.BORDER);
        renderHeader(ctx, mouseX, mouseY);
        renderTabs(ctx, mouseX, mouseY);

        int contentX = panelX + 10;
        int contentY = panelY + 58;
        int contentW = panelW - 20;
        int contentH = panelH - 68;

        switch (activeTab) {
            case TAB_QUESTS -> renderQuestsTab(ctx, contentX, contentY, contentW, contentH, mouseX, mouseY);
            case TAB_DAILY -> renderDailyTab(ctx, contentX, contentY, contentW, contentH, mouseX, mouseY);
            case TAB_MAP -> renderMapTab(ctx, contentX, contentY, contentW, contentH, mouseX, mouseY, now);
            case TAB_MILESTONES -> renderMilestonesTab(ctx, contentX, contentY, contentW, contentH, mouseX, mouseY);
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    private void updateMapSmoothing(double dt, long now) {
        double smooth = 1.0D - Math.exp(-dt * 14.0D);
        renderPanX += (targetPanX - renderPanX) * smooth;
        renderPanZ += (targetPanZ - renderPanZ) * smooth;
        renderTileSize += (targetTileSize - renderTileSize) * smooth;
        if (Math.abs(targetPanX - renderPanX) < 0.05D) renderPanX = targetPanX;
        if (Math.abs(targetPanZ - renderPanZ) < 0.05D) renderPanZ = targetPanZ;
        if (Math.abs(targetTileSize - renderTileSize) < 0.05D) renderTileSize = targetTileSize;

        for (Long key : ClientState.consumeNewlyOpenedChunks()) {
            unlockAnims.put(key, now);
        }
        Iterator<Map.Entry<Long, Long>> it = unlockAnims.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() > UNLOCK_ANIM_MS) {
                it.remove();
            }
        }
    }

    private void renderHeader(DrawContext ctx, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        ctx.fill(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 30, OdysseyTheme.PANEL_HEADER);
        ctx.fill(panelX + 1, panelY + 30, panelX + panelW - 1, panelY + 31, OdysseyTheme.BORDER);

        String title = I18n.translate("ui.onechunk.title");
        int titleX = panelX + 10;
        int closeX = panelX + panelW - 24;
        int closeY = panelY + 7;
        boolean closeHover = inside(mouseX, mouseY, closeX, closeY, 18, 18);
        OdysseyTheme.drawBox(ctx, closeX, closeY, 18, 18, closeHover ? 0xFF3F1D24 : 0xFF1E293B, closeHover ? OdysseyTheme.DANGER : OdysseyTheme.BORDER);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "×", closeX + 9, closeY + 5, OdysseyTheme.TEXT);
        hitTargets.add(new HitRect(closeX, closeY, 18, 18, this::close));

        String readyTxt = panelW < 340
                ? String.valueOf(snap.pendingChunks)
                : I18n.translate("ui.onechunk.ready_pill", snap.pendingChunks);
        int rw = OdysseyTheme.pillWidth(this.textRenderer, readyTxt);
        int rx = closeX - 6 - rw;
        OdysseyTheme.drawPill(ctx, this.textRenderer, rx, panelY + 8, 14, readyTxt,
                snap.pendingChunks > 0 ? 0xFF0C4A6E : 0xFF1E293B,
                snap.pendingChunks > 0 ? OdysseyTheme.ACCENT : OdysseyTheme.TEXT_MUTED);

        int leftLimit = rx - 6;
        if (panelW >= 340) {
            String streakTxt = I18n.translate("ui.onechunk.streak_pill", snap.dailyStreak);
            int sw = OdysseyTheme.pillWidth(this.textRenderer, streakTxt);
            int sx = rx - 5 - sw;
            OdysseyTheme.drawPill(ctx, this.textRenderer, sx, panelY + 8, 14, streakTxt, 0xFF451A03, OdysseyTheme.AMBER);
            leftLimit = sx - 6;
        }

        String titleTrim = OdysseyTheme.trim(this.textRenderer, title, Math.max(40, leftLimit - titleX));
        ctx.drawText(this.textRenderer, titleTrim, titleX, panelY + 11, OdysseyTheme.ACCENT, true);

        if (panelW >= 400) {
            int badgeX = titleX + this.textRenderer.getWidth(titleTrim) + 6;
            String rebirth = I18n.translate("ui.onechunk.subtitle_tag");
            int bw = OdysseyTheme.pillWidth(this.textRenderer, rebirth);
            if (badgeX + bw <= leftLimit) {
                OdysseyTheme.drawPill(ctx, this.textRenderer, badgeX, panelY + 8, 14, rebirth, 0xFF1E3A5F, OdysseyTheme.ACCENT);
            }
        }
    }

    private void renderTabs(DrawContext ctx, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        int dailyTotal = snap.dailyQuests == null ? 0 : snap.dailyQuests.size();
        String[] fullLabels = {
                I18n.translate("ui.onechunk.tab.quests"),
                I18n.translate("ui.onechunk.tab.daily") + " (" + ClientState.dailyDoneCount() + "/" + dailyTotal + ")",
                I18n.translate("ui.onechunk.tab.map") + " (" + snap.unlockedChunks + ")",
                I18n.translate("ui.onechunk.tab.milestones")
        };
        String[] shortLabels = {
                I18n.translate("ui.onechunk.tab.quests"),
                I18n.translate("ui.onechunk.tab.daily"),
                I18n.translate("ui.onechunk.tab.map"),
                I18n.translate("ui.onechunk.tab.milestones")
        };

        int maxTabsW = panelW - 20;
        int gap = 5;
        int fullTotal = -gap;
        for (String l : fullLabels) fullTotal += this.textRenderer.getWidth(l) + 16 + gap;
        String[] labels = fullTotal <= maxTabsW ? fullLabels : shortLabels;

        int pad = fullTotal <= maxTabsW ? 16 : 10;
        int totalW = -gap;
        for (String l : labels) totalW += this.textRenderer.getWidth(l) + pad + gap;
        boolean overflow = totalW > maxTabsW;

        int tabX = panelX + 10;
        int tabY = panelY + 35;
        for (int i = 0; i < labels.length; i++) {
            int w = overflow ? (maxTabsW - gap * (labels.length - 1)) / labels.length : (this.textRenderer.getWidth(labels[i]) + pad);
            String label = overflow ? OdysseyTheme.trim(this.textRenderer, labels[i], w - 6) : labels[i];
            boolean active = activeTab == i;
            boolean hover = inside(mouseX, mouseY, tabX, tabY, w, 18);
            int bg = active ? 0xFF1E3A5F : (hover ? OdysseyTheme.CARD_BG_HOVER : OdysseyTheme.CARD_BG);
            int border = active ? OdysseyTheme.BORDER_ACTIVE : OdysseyTheme.BORDER;
            OdysseyTheme.drawBox(ctx, tabX, tabY, w, 18, bg, border);
            ctx.drawCenteredTextWithShadow(this.textRenderer, label, tabX + w / 2, tabY + 5, active ? OdysseyTheme.TEXT : OdysseyTheme.TEXT_MUTED);
            final int tabIndex = i;
            hitTargets.add(new HitRect(tabX, tabY, w, 18, () -> {
                activeTab = tabIndex;
                scrollOffset = 0;
            }));
            tabX += w + gap;
        }
    }

    private void renderQuestsTab(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        List<OdysseySnapshot.ChapterEntry> chapters = snap.chapters == null ? List.of() : snap.chapters;
        int sideW = Math.min(138, Math.max(88, w / 3));
        int listX = x + sideW + 8;
        int listW = w - sideW - 8;

        // Scrollable + scissored chapter sidebar so compact GUI scales or >5 chapters never overflow
        chapterSidebarViewport = new Rect(x, y, sideW, h);
        int chCount = Math.max(1, chapters.size());
        int chGap = 3;
        int chH = Math.min(38, Math.max(24, (h - (chCount - 1) * chGap) / chCount));
        int chTotalH = chCount * chH + Math.max(0, chCount - 1) * chGap;
        chapterMaxScroll = Math.max(0, chTotalH - h);
        chapterScrollOffset = MathHelper.clamp(chapterScrollOffset, 0, chapterMaxScroll);

        ctx.enableScissor(x, y, x + sideW, y + h);
        int cy = y - (int) chapterScrollOffset;
        for (OdysseySnapshot.ChapterEntry ch : chapters) {
            boolean selected = ch.id != null && ch.id.equals(selectedChapterId);
            boolean hover = inside(mouseX, mouseY, x, cy, sideW, chH) && inside(mouseX, mouseY, x, y, sideW, h);
            int bg = selected ? 0xFF1E3A5F : (hover ? OdysseyTheme.CARD_BG_HOVER : OdysseyTheme.CARD_BG);
            int border = selected ? (0xFF000000 | ch.accentColor) : OdysseyTheme.BORDER;
            OdysseyTheme.drawBox(ctx, x, cy, sideW, chH, bg, border);
            ctx.fill(x + 1, cy + 1, x + 4, cy + chH - 1, 0xFF000000 | ch.accentColor);

            if (chH >= 30) {
                ctx.drawItem(ClientState.resolveIcon(ch.iconItem), x + 7, cy + (chH - 19) / 2);
                String title = OdysseyTheme.trim(this.textRenderer, ClientState.chapterTitle(ch), sideW - 32);
                ctx.drawText(this.textRenderer, title, x + 27, cy + 5, ch.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);
                String meta = ch.doneCount + "/" + ch.totalCount + (ch.bonusChunks > 0 ? "  +" + ch.bonusChunks : "");
                ctx.drawText(this.textRenderer, meta, x + 27, cy + 16, ch.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT_MUTED, false);
            } else {
                String compact = ClientState.chapterTitle(ch) + " " + ch.doneCount + "/" + ch.totalCount;
                ctx.drawText(this.textRenderer, OdysseyTheme.trim(this.textRenderer, compact, sideW - 14), x + 8, cy + 6, ch.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);
            }

            float ratio = ch.totalCount == 0 ? 0.0F : (float) ch.doneCount / ch.totalCount;
            OdysseyTheme.drawProgressBar(ctx, x + 7, cy + chH - 5, sideW - 13, 3, ratio, ch.completed ? OdysseyTheme.SUCCESS : (0xFF000000 | ch.accentColor));

            if (ch.id != null && cy + chH > y && cy < y + h) {
                int hitTop = Math.max(y, cy);
                int hitBot = Math.min(y + h, cy + chH);
                final String targetId = ch.id;
                hitTargets.add(new HitRect(x, hitTop, sideW, hitBot - hitTop, () -> {
                    selectedChapterId = targetId;
                    scrollOffset = 0;
                }));
            }
            cy += chH + chGap;
        }
        ctx.disableScissor();

        // Filter bar + pin discovery hint
        String[] filters = {
                I18n.translate("ui.onechunk.filter.active"),
                I18n.translate("ui.onechunk.filter.all"),
                I18n.translate("ui.onechunk.filter.done")
        };
        int fx = listX;
        for (int i = 0; i < filters.length; i++) {
            int fw = this.textRenderer.getWidth(filters[i]) + 12;
            boolean active = questFilter == i;
            OdysseyTheme.drawBox(ctx, fx, y, fw, 16, active ? 0xFF1E3A5F : OdysseyTheme.CARD_BG, active ? OdysseyTheme.ACCENT : OdysseyTheme.BORDER);
            ctx.drawCenteredTextWithShadow(this.textRenderer, filters[i], fx + fw / 2, y + 4, active ? OdysseyTheme.TEXT : OdysseyTheme.TEXT_MUTED);
            final int fIdx = i;
            hitTargets.add(new HitRect(fx, y, fw, 16, () -> {
                questFilter = fIdx;
                scrollOffset = 0;
            }));
            fx += fw + 4;
        }
        String pinHint = I18n.translate("ui.onechunk.pin_hint");
        int hintAvail = (listX + listW) - fx - 4;
        if (hintAvail >= 60) {
            String trimmedHint = OdysseyTheme.trim(this.textRenderer, pinHint, hintAvail);
            ctx.drawText(this.textRenderer, trimmedHint, listX + listW - this.textRenderer.getWidth(trimmedHint), y + 4, OdysseyTheme.TEXT_DIM, false);
        }

        List<OdysseySnapshot.QuestEntry> filtered = filteredChapterQuests();
        renderQuestCardList(ctx, listX, y + 22, listW, h - 22, filtered, mouseX, mouseY, OdysseyTheme.ACCENT);
    }

    private void renderDailyTab(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();
        OdysseyTheme.drawBox(ctx, x, y, w, 32, OdysseyTheme.CARD_BG, snap.challengeCompleted ? OdysseyTheme.SUCCESS : OdysseyTheme.AMBER);

        int done = ClientState.dailyDoneCount();
        int total = snap.dailyQuests == null ? 0 : snap.dailyQuests.size();
        int barW = Math.min(140, Math.max(54, w / 3 - 10));
        int barX = x + w - barW - 10;
        int textMaxW = Math.max(60, barX - (x + 10) - 10);

        String dayLine = snap.challengeCompleted
                ? I18n.translate("ui.onechunk.daily.world_open")
                : I18n.translate("ui.onechunk.daily.header", Math.max(0L, snap.dailyDay), ClientState.formatCountdown());
        ctx.drawText(this.textRenderer, OdysseyTheme.trim(this.textRenderer, dayLine, textMaxW), x + 10, y + 5,
                snap.challengeCompleted ? OdysseyTheme.SUCCESS : OdysseyTheme.AMBER, true);

        String sweepTxt = snap.challengeCompleted
                ? I18n.translate("ui.onechunk.daily.world_open_sub")
                : (snap.dailySweepClaimed
                        ? I18n.translate("ui.onechunk.daily.sweep_done")
                        : I18n.translate("ui.onechunk.daily.sweep_progress", done, total, snap.dailySweepBonus));
        ctx.drawText(this.textRenderer, OdysseyTheme.trim(this.textRenderer, sweepTxt, textMaxW), x + 10, y + 18,
                (snap.challengeCompleted || snap.dailySweepClaimed) ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT_MUTED, false);

        OdysseyTheme.drawProgressBar(ctx, barX, y + 12, barW, 8,
                total == 0 ? 0.0F : (float) done / total,
                (snap.challengeCompleted || snap.dailySweepClaimed) ? OdysseyTheme.SUCCESS : OdysseyTheme.AMBER);

        if (snap.challengeCompleted) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, I18n.translate("ui.onechunk.daily.world_open"), x + w / 2, y + h / 2, OdysseyTheme.SUCCESS);
            return;
        }
        if (!snap.dailyEnabled) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, I18n.translate("ui.onechunk.daily.disabled"), x + w / 2, y + h / 2, OdysseyTheme.TEXT_MUTED);
            return;
        }
        renderQuestCardList(ctx, x, y + 38, w, h - 38, snap.dailyQuests, mouseX, mouseY, OdysseyTheme.AMBER);
    }

    private void renderQuestCardList(DrawContext ctx, int x, int y, int w, int h, List<OdysseySnapshot.QuestEntry> quests, int mouseX, int mouseY, int accent) {
        if (quests == null || quests.isEmpty()) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, I18n.translate("ui.onechunk.quests.empty"), x + w / 2, y + h / 2 - 4, OdysseyTheme.TEXT_MUTED);
            maxScroll = 0;
            return;
        }

        int cardH = 34;
        int gap = 4;
        int totalH = quests.size() * cardH + Math.max(0, quests.size() - 1) * gap;
        boolean needsScroll = totalH > h;
        int listW = needsScroll ? w - 6 : w;
        maxScroll = Math.max(0, totalH - h);
        scrollOffset = MathHelper.clamp(scrollOffset, 0, maxScroll);

        ctx.enableScissor(x, y, x + w, y + h);
        int qy = y - (int) scrollOffset;
        for (OdysseySnapshot.QuestEntry q : quests) {
            if (qy + cardH >= y && qy <= y + h) {
                boolean hover = inside(mouseX, mouseY, x, qy, listW, cardH) && inside(mouseX, mouseY, x, y, listW, h);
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

                boolean isDragon = "adv_kill_dragon".equals(q.id);
                String reward = isDragon ? I18n.translate("item.onechunk.world_core") : ("+" + q.rewardChunks);
                int rwW = OdysseyTheme.pillWidth(this.textRenderer, reward);
                int rwX = pinX - rwW - (showPin ? 4 : 0);
                OdysseyTheme.drawPill(ctx, this.textRenderer, rwX, pinY, 13, reward,
                        q.completed ? 0xFF14532D : (isDragon ? 0xFF3B0764 : 0xFF172554),
                        q.completed ? OdysseyTheme.SUCCESS : (isDragon ? OdysseyTheme.PURPLE : OdysseyTheme.ACCENT));

                int textMaxW = Math.max(36, (rwX - 6) - (x + 28));
                String title = OdysseyTheme.trim(this.textRenderer, ClientState.questTitle(q), textMaxW);
                ctx.drawText(this.textRenderer, title, x + 28, qy + 6, q.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);

                String prog = q.completed ? I18n.translate("ui.onechunk.done") : (q.progress + "/" + q.amount);
                int progW = this.textRenderer.getWidth(prog);
                int barW = Math.max(24, listW - 38 - progW);
                float ratio = q.amount <= 0 ? 1.0F : (float) q.progress / q.amount;
                OdysseyTheme.drawProgressBar(ctx, x + 28, qy + 22, barW, 5, ratio, q.completed ? OdysseyTheme.SUCCESS : accent);
                ctx.drawText(this.textRenderer, prog, x + 32 + barW, qy + 20, q.completed ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT_MUTED, false);

                if (q.id != null) {
                    int hitTop = Math.max(y, qy);
                    int hitBot = Math.min(y + h, qy + cardH);
                    final String questId = q.id;
                    hitTargets.add(new HitRect(x, hitTop, listW, hitBot - hitTop, () -> {
                        if (ClientPlayNetworking.canSend(OdysseyNetworking.TogglePinPayload.ID)) {
                            ClientPlayNetworking.send(new OdysseyNetworking.TogglePinPayload(questId));
                        }
                    }));
                }
            }
            qy += cardH + gap;
        }
        ctx.disableScissor();
        drawScrollbar(ctx, x + w - 3, y, h, totalH);
    }

    private void renderMapTab(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY, long now) {
        OdysseySnapshot snap = ClientState.get();
        mapViewport = new Rect(x, y, w, h);
        OdysseyTheme.drawBox(ctx, x, y, w, h, 0xFF070D19, OdysseyTheme.BORDER);

        double centerScreenX = x + w / 2.0D + renderPanX;
        double centerScreenY = y + h / 2.0D + renderPanZ;
        double tileF = renderTileSize;
        int tile = Math.max(8, (int) Math.round(tileF));

        // Animated pulse factor [0..1] for living borders and surface lava twinkle
        double pulse = 0.5D + 0.5D * Math.sin(now * 0.0045D);
        double fastPulse = 0.5D + 0.5D * Math.sin(now * 0.009D);

        ctx.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);

        // Subtle grid lines aligned with chunk coordinates
        int gridColor = 0x1864748B;
        int startGX = (int) Math.floor((x - centerScreenX + tileF / 2.0D) / tileF);
        int endGX = (int) Math.ceil((x + w - centerScreenX + tileF / 2.0D) / tileF);
        for (int i = startGX; i <= endGX; i++) {
            int gx = (int) Math.round(centerScreenX + i * tileF - tileF / 2.0D);
            ctx.fill(gx, y, gx + 1, y + h, gridColor);
        }
        int startGZ = (int) Math.floor((y - centerScreenY + tileF / 2.0D) / tileF);
        int endGZ = (int) Math.ceil((y + h - centerScreenY + tileF / 2.0D) / tileF);
        for (int i = startGZ; i <= endGZ; i++) {
            int gy = (int) Math.round(centerScreenY + i * tileF - tileF / 2.0D);
            ctx.fill(x, gy, x + w, gy + 1, gridColor);
        }

        // Convert Nether/Overworld player coords to Overworld chunk coords so player arrow stays visible in Nether
        int playerOwX = "the_nether".equals(snap.playerDimension)
                ? ClientState.overworldChunkForNether(snap.playerChunkX, snap.playerChunkZ)[0]
                : snap.playerChunkX;
        int playerOwZ = "the_nether".equals(snap.playerDimension)
                ? ClientState.overworldChunkForNether(snap.playerChunkX, snap.playerChunkZ)[1]
                : snap.playerChunkZ;
        boolean showPlayer = !"the_end".equals(snap.playerDimension);

        boolean mouseOverOverlay = isInsideBlocked(mouseX, mouseY);
        OdysseySnapshot.ChunkEntry hovered = null;

        // Check exact sub-chunk positions for every online player (local + teammates)
        OdysseySnapshot.PlayerMarker hoveredPlayer = null;
        for (OdysseySnapshot.PlayerMarker pm : snap.players) {
            if ("the_end".equals(pm.dim)) continue;
            double owChunkPosX = "the_nether".equals(pm.dim) ? (pm.x / 16.0D - snap.netherBaseChunkX) * 0.5D + snap.centerChunkX : pm.x / 16.0D;
            double owChunkPosZ = "the_nether".equals(pm.dim) ? (pm.z / 16.0D - snap.netherBaseChunkZ) * 0.5D + snap.centerChunkZ : pm.z / 16.0D;
            int px = (int) Math.round(centerScreenX + (owChunkPosX - snap.centerChunkX - 0.5D) * tileF);
            int py = (int) Math.round(centerScreenY + (owChunkPosZ - snap.centerChunkZ - 0.5D) * tileF);
            if (px < x - 8 || px > x + w + 8 || py < y - 8 || py > y + h + 8) continue;
            if (!mouseOverOverlay && Math.abs(mouseX - px) <= 6 && Math.abs(mouseY - py) <= 6) {
                hoveredPlayer = pm;
            }
        }

        // 1) Draw frontier (adjacent locked) chunks with animated pulse
        int frontierBorder = snap.pendingChunks > 0
                ? blendColor(0xFF0E7490, 0xFF38BDF8, pulse)
                : 0xFF3F4C5E;
        for (OdysseySnapshot.ChunkEntry ch : ClientState.frontierChunks()) {
            int tx = (int) Math.round(centerScreenX + (ch.x - snap.centerChunkX) * tileF - tileF / 2.0D);
            int ty = (int) Math.round(centerScreenY + (ch.z - snap.centerChunkZ) * tileF - tileF / 2.0D);
            if (tx + tile < x || tx > x + w || ty + tile < y || ty > y + h) continue;

            boolean isHover = !mouseOverOverlay && inside(mouseX, mouseY, tx, ty, tile, tile) && inside(mouseX, mouseY, x, y, w, h);
            int baseColor = ClientState.shadeByHeight(ClientState.biomeColor(ch.biomeId), ch.surfaceY);
            int tinted = ((isHover ? 0x99 : 0x52) << 24) | (baseColor & 0x00FFFFFF);
            int border = isHover ? (snap.pendingChunks > 0 ? 0xFFFFFFFF : OdysseyTheme.DANGER) : frontierBorder;
            OdysseyTheme.drawBox(ctx, tx + 1, ty + 1, Math.max(2, tile - 2), Math.max(2, tile - 2), tinted, border);

            if (isHover && tile >= 14) {
                String glyph = snap.pendingChunks > 0 ? "+" : "×";
                ctx.drawCenteredTextWithShadow(this.textRenderer, glyph, tx + tile / 2, ty + (tile - 8) / 2,
                        snap.pendingChunks > 0 ? 0xFFFFFFFF : OdysseyTheme.DANGER);
            }
            drawScoutPips(ctx, ch, tx, ty, tile, fastPulse);
            if (isHover) hovered = ch;
        }

        // 2) Draw open chunks with relief shading, outer island rim highlight, center amber glow, and unlock ripple
        for (OdysseySnapshot.ChunkEntry ch : ClientState.openChunks()) {
            int tx = (int) Math.round(centerScreenX + (ch.x - snap.centerChunkX) * tileF - tileF / 2.0D);
            int ty = (int) Math.round(centerScreenY + (ch.z - snap.centerChunkZ) * tileF - tileF / 2.0D);
            if (tx + tile < x || tx > x + w || ty + tile < y || ty > y + h) continue;

            boolean isHover = !mouseOverOverlay && inside(mouseX, mouseY, tx, ty, tile, tile) && inside(mouseX, mouseY, x, y, w, h);
            boolean isCenter = ch.x == snap.centerChunkX && ch.z == snap.centerChunkZ;
            int color = ch.unscouted
                    ? ClientState.biomeColor(ch.biomeId)
                    : ClientState.shadeByHeight(ClientState.biomeColor(ch.biomeId), ch.surfaceY);

            Long animStart = unlockAnims.get(ChunkMath.pack(ch.x, ch.z));
            if (animStart != null) {
                float progress = Math.min(1.0F, (now - animStart) / (float) UNLOCK_ANIM_MS);
                color = blendColor(0xFF86EFAC, color, progress);
            }

            ctx.fill(tx, ty, tx + tile, ty + tile, color);
            // Subtle inner grid line
            ctx.drawBorder(tx, ty, tile, tile, 0x22000000);

            // Crisp outer island coastline/rim where open borders locked void
            int rimColor = 0xAA0F172A;
            if (!ClientState.isOpen(ch.x, ch.z - 1)) ctx.fill(tx, ty, tx + tile, ty + 1, rimColor);
            if (!ClientState.isOpen(ch.x, ch.z + 1)) ctx.fill(tx, ty + tile - 1, tx + tile, ty + tile, rimColor);
            if (!ClientState.isOpen(ch.x - 1, ch.z)) ctx.fill(tx, ty, tx + 1, ty + tile, rimColor);
            if (!ClientState.isOpen(ch.x + 1, ch.z)) ctx.fill(tx + tile - 1, ty, tx + tile, ty + tile, rimColor);

            // Surface lava/loot tiny marker on open chunks too when zoomed in
            if (tile >= 18 && (ch.hasSurfaceLava || ch.hasLootContainer)) {
                drawScoutPips(ctx, ch, tx, ty, tile, fastPulse);
            }

            if (isCenter) {
                int centerBorder = blendColor(0xFFB45309, 0xFFFBBF24, pulse);
                ctx.drawBorder(tx, ty, tile, tile, centerBorder);
            }
            if (isHover) {
                ctx.drawBorder(tx, ty, tile, tile, 0xCCFFFFFF);
                hovered = ch;
            }

            if (animStart != null) {
                float progress = Math.min(1.0F, (now - animStart) / (float) UNLOCK_ANIM_MS);
                int pad = Math.round(progress * 6.0F);
                int alpha = Math.max(0, Math.round((1.0F - progress) * 230.0F));
                int waveColor = (alpha << 24) | 0x38BDF8;
                ctx.drawBorder(tx - pad, ty - pad, tile + pad * 2, tile + pad * 2, waveColor);
            }
        }

        // 3) Draw vanilla-map-style directional player arrows on top of all chunks (teammates first, self on top)
        if (!snap.players.isEmpty()) {
            for (OdysseySnapshot.PlayerMarker pm : snap.players) {
                if (pm.self || "the_end".equals(pm.dim)) continue;
                drawMapPlayerArrow(ctx, pm, snap, centerScreenX, centerScreenY, tileF, pulse, 0xFF38BDF8, false);
            }
            for (OdysseySnapshot.PlayerMarker pm : snap.players) {
                if (!pm.self || "the_end".equals(pm.dim)) continue;
                drawMapPlayerArrow(ctx, pm, snap, centerScreenX, centerScreenY, tileF, pulse, 0xFFFFFFFF, true);
            }
        } else if (showPlayer) {
            int ptx = (int) Math.round(centerScreenX + (playerOwX - snap.centerChunkX) * tileF - tileF / 2.0D);
            int pty = (int) Math.round(centerScreenY + (playerOwZ - snap.centerChunkZ) * tileF - tileF / 2.0D);
            drawArrowShape(ctx, ptx + tileF / 2.0D, pty + tileF / 2.0D, snap.playerYaw, 0xFFFFFFFF, true, pulse);
        }

        // Compass labels pinned neatly inside the viewport
        int compassColor = 0xAA94A3B8;
        ctx.drawCenteredTextWithShadow(this.textRenderer, "N", x + w / 2, y + 23, compassColor);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "S", x + w / 2, y + h - 12, compassColor);
        ctx.drawText(this.textRenderer, "W", x + 5, y + h / 2 - 4, compassColor, true);
        ctx.drawText(this.textRenderer, "E", x + w - 10, y + h / 2 - 4, compassColor, true);

        ctx.disableScissor();

        // Top-right Center button
        String resetLbl = I18n.translate("ui.onechunk.map.center");
        int rw = OdysseyTheme.pillWidth(this.textRenderer, resetLbl);
        int rx = x + w - rw - 6;
        int ry = y + 5;
        boolean centerHover = inside(mouseX, mouseY, rx, ry, rw, 15);
        OdysseyTheme.drawBox(ctx, rx, ry, rw, 15, centerHover ? 0xEE334155 : 0xDD1E293B, centerHover ? OdysseyTheme.ACCENT : OdysseyTheme.BORDER);
        ctx.drawCenteredTextWithShadow(this.textRenderer, resetLbl, rx + rw / 2, ry + 4, OdysseyTheme.TEXT);
        mapBlockedRects.add(new Rect(rx, ry, rw, 15));
        hitTargets.add(new HitRect(rx, ry, rw, 15, () -> {
            targetPanX = 0;
            targetPanZ = 0;
            targetTileSize = 22.0D;
        }));

        // Top-left hint / coordinates pill (strictly clipped so it never touches Center button)
        int hintMaxW = Math.max(40, rx - (x + 6) - 6);
        String hintRaw = snap.mapTruncated
                ? I18n.translate("ui.onechunk.map.truncated")
                : (hovered != null
                        ? ("[" + hovered.x + ", " + hovered.z + "]  X:" + (hovered.x * 16) + " Z:" + (hovered.z * 16))
                        : ("the_nether".equals(snap.playerDimension)
                                ? I18n.translate("ui.onechunk.map.overworld_view_nether")
                                : I18n.translate("ui.onechunk.map.hint")));
        String hint = OdysseyTheme.trim(this.textRenderer, hintRaw, hintMaxW - 10);
        int hw = OdysseyTheme.pillWidth(this.textRenderer, hint);
        OdysseyTheme.drawPill(ctx, this.textRenderer, x + 6, y + 5, 15, hint,
                snap.mapTruncated ? 0xCC7C2D12 : 0xCC0F172A,
                snap.mapTruncated ? OdysseyTheme.AMBER : OdysseyTheme.TEXT_MUTED);
        mapBlockedRects.add(new Rect(x + 6, y + 5, hw, 15));

        if (hoveredPlayer != null && hoveredPlayer.name != null) {
            List<Text> tip = new ArrayList<>();
            tip.add(Text.literal(hoveredPlayer.name).withColor(hoveredPlayer.self ? 0xFFFFFF : 0x38BDF8));
            tip.add(Text.literal("X:" + Math.round(hoveredPlayer.x) + "  Z:" + Math.round(hoveredPlayer.z)).withColor(0x94A3B8));
            ctx.drawTooltip(this.textRenderer, tip, mouseX, mouseY);
        } else if (hovered != null) {
            List<Text> tooltip = new ArrayList<>();
            String stateTag = hovered.open ? I18n.translate("ui.onechunk.map.open") : I18n.translate("ui.onechunk.map.frontier");
            tooltip.add(Text.literal("[" + hovered.x + ", " + hovered.z + "] • " + stateTag)
                    .withColor(hovered.open ? 0x22C55E : 0x38BDF8));
            String yInfo = hovered.unscouted ? "" : (" • Y~" + hovered.surfaceY);
            tooltip.add(Text.literal(ClientState.biomeLabel(hovered.biomeId) + yInfo)
                    .withColor(0xF1F5F9));

            if (hovered.hasSurfaceWater) {
                tooltip.add(Text.literal(I18n.translate("ui.onechunk.scout.water_surface") + formatMarkerCoords(hovered.x, hovered.z, hovered.waterPos, hovered.surfaceY)).withColor(0x38BDF8));
            } else if (hovered.hasDeepWater && !hovered.legacyScout) {
                tooltip.add(Text.translatable("ui.onechunk.scout.water_deep").withColor(0x60A5FA));
            }
            if (hovered.hasSurfaceLava) {
                tooltip.add(Text.literal(I18n.translate("ui.onechunk.scout.lava_surface") + formatMarkerCoords(hovered.x, hovered.z, hovered.lavaPos, hovered.lavaY)).withColor(0xFB923C));
            } else if (hovered.hasDeepLava && !hovered.legacyScout) {
                tooltip.add(Text.literal(I18n.translate("ui.onechunk.scout.lava_deep") + formatMarkerCoords(hovered.x, hovered.z, hovered.lavaPos, hovered.lavaY)).withColor(0xB45309));
            }
            if (hovered.hasLootContainer) {
                tooltip.add(Text.literal(I18n.translate("ui.onechunk.scout.loot") + formatMarkerCoords(hovered.x, hovered.z, hovered.lootPos, Integer.MIN_VALUE)).withColor(0xFACC15));
            } else if (hovered.hasBlockEntity) {
                tooltip.add(Text.literal(I18n.translate("ui.onechunk.scout.container") + formatMarkerCoords(hovered.x, hovered.z, hovered.lootPos, Integer.MIN_VALUE)).withColor(0xCBD5E1));
            }
            if (hovered.legacyScout) {
                tooltip.add(Text.translatable("ui.onechunk.scout.legacy_note").withColor(0x94A3B8));
            }
            if (!hovered.open) {
                tooltip.add(Text.translatable(snap.pendingChunks > 0 ? "ui.onechunk.map.click_expand" : "ui.onechunk.map.no_charges")
                        .withColor(snap.pendingChunks > 0 ? 0x38BDF8 : 0xEF4444));
            }
            ctx.drawTooltip(this.textRenderer, tooltip, mouseX, mouseY);
        }
    }

    private String formatMarkerCoords(int chunkX, int chunkZ, int packedXZ, int y) {
        StringBuilder sb = new StringBuilder();
        if (packedXZ >= 0) {
            int wx = chunkX * 16 + ((packedXZ >>> 4) & 15);
            int wz = chunkZ * 16 + (packedXZ & 15);
            sb.append(" (").append(wx).append(", ");
            if (y > Integer.MIN_VALUE) sb.append(y).append(", ");
            sb.append(wz).append(")");
        } else if (y > Integer.MIN_VALUE) {
            sb.append(" (Y~").append(y).append(")");
        }
        return sb.toString();
    }

    private void drawMapPlayerArrow(DrawContext ctx, OdysseySnapshot.PlayerMarker pm, OdysseySnapshot snap, double centerScreenX, double centerScreenY, double tileF, double pulse, int fillColor, boolean self) {
        double owChunkPosX = "the_nether".equals(pm.dim) ? (pm.x / 16.0D - snap.netherBaseChunkX) * 0.5D + snap.centerChunkX : pm.x / 16.0D;
        double owChunkPosZ = "the_nether".equals(pm.dim) ? (pm.z / 16.0D - snap.netherBaseChunkZ) * 0.5D + snap.centerChunkZ : pm.z / 16.0D;
        double sx = centerScreenX + (owChunkPosX - snap.centerChunkX - 0.5D) * tileF;
        double sy = centerScreenY + (owChunkPosZ - snap.centerChunkZ - 0.5D) * tileF;
        drawArrowShape(ctx, sx, sy, pm.yaw, fillColor, self, pulse);
    }

    /**
     * Draws a crisp handheld-map-style rotated triangular player arrow (tip points along Minecraft yaw).
     */
    private void drawArrowShape(DrawContext ctx, double cx, double cy, float yaw, int fillColor, boolean self, double pulse) {
        if (self) {
            int ringPad = (int) Math.round(5 + pulse * 3);
            int ringAlpha = (int) Math.round((1.0D - pulse) * 140.0D);
            ctx.drawBorder((int) Math.round(cx) - ringPad, (int) Math.round(cy) - ringPad, ringPad * 2, ringPad * 2, (ringAlpha << 24) | 0xFFFFFF);
        }

        // In MC yaw=0 faces +Z (down on map), yaw=90 faces -X (left), so angle = yaw * PI/180
        double rad = Math.toRadians(yaw);
        double fwdX = -Math.sin(rad);
        double fwdY = Math.cos(rad);
        double rightX = -fwdY;
        double rightY = fwdX;

        // Rasterize tiny crisp chevron arrow with dark 1px outline (like vanilla filled_map player cursor)
        double tipLen = self ? 5.0D : 4.2D;
        double backLen = self ? 3.5D : 3.0D;
        double halfW = self ? 3.2D : 2.7D;

        int ix = (int) Math.round(cx);
        int iy = (int) Math.round(cy);
        for (int dy = -6; dy <= 6; dy++) {
            for (int dx = -6; dx <= 6; dx++) {
                double along = dx * fwdX + dy * fwdY;
                double side = Math.abs(dx * rightX + dy * rightY);
                if (isInsideMapArrow(along, side, tipLen, backLen, halfW)) {
                    ctx.fill(ix + dx, iy + dy, ix + dx + 1, iy + dy + 1, fillColor);
                } else if (isInsideMapArrow(along, side, tipLen + 1.1D, backLen + 1.0D, halfW + 1.0D)) {
                    ctx.fill(ix + dx, iy + dy, ix + dx + 1, iy + dy + 1, 0xFF090F1C);
                }
            }
        }
    }

    private static boolean isInsideMapArrow(double along, double side, double tipLen, double backLen, double halfW) {
        if (along > tipLen || along < -backLen) return false;
        double t = (tipLen - along) / (tipLen + backLen); // 0 at tip, 1 at tail
        double outerWidth = t * halfW;
        if (side > outerWidth) return false;
        // Subtle inward tail notch just like Minecraft's handheld map cursor
        if (along < -backLen * 0.35D) {
            double notchHalf = ((-backLen * 0.35D) - along) / (backLen * 0.65D) * (halfW * 0.55D);
            if (side < notchHalf) return false;
        }
        return true;
    }

    private void drawScoutPips(DrawContext ctx, OdysseySnapshot.ChunkEntry ch, int tx, int ty, int tile, double fastPulse) {
        if (tile < 13) return;
        double scale = tile / 16.0D;
        if (ch.hasSurfaceWater) {
            int px = exactPipCoord(tx, tile, ch.waterPos, true, scale, 3);
            int py = exactPipCoord(ty, tile, ch.waterPos, false, scale, 3);
            ctx.fill(px - 1, py - 1, px + 2, py + 2, 0xFF38BDF8);
        }
        if (ch.hasSurfaceLava) {
            int lavaColor = blendColor(0xFFF97316, 0xFFFDE047, fastPulse);
            int px = exactPipCoord(tx, tile, ch.lavaPos, true, scale, 4);
            int py = exactPipCoord(ty, tile, ch.lavaPos, false, scale, 4);
            ctx.fill(px - 2, py - 2, px + 2, py + 2, lavaColor);
        } else if (ch.hasDeepLava && !ch.legacyScout) {
            int px = exactPipCoord(tx, tile, ch.lavaPos, true, scale, 2);
            int py = exactPipCoord(ty, tile, ch.lavaPos, false, scale, 2);
            ctx.fill(px - 1, py - 1, px + 1, py + 1, 0xFF9A3412);
        }
        if (ch.hasLootContainer) {
            int px = exactPipCoord(tx, tile, ch.lootPos, true, scale, 3);
            int py = exactPipCoord(ty, tile, ch.lootPos, false, scale, 3);
            ctx.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFACC15);
        } else if (ch.hasBlockEntity && tile >= 18) {
            int px = exactPipCoord(tx, tile, ch.lootPos, true, scale, 2);
            int py = exactPipCoord(ty, tile, ch.lootPos, false, scale, 2);
            ctx.fill(px - 1, py - 1, px + 1, py + 1, 0xFFCBD5E1);
        }
    }

    private static int exactPipCoord(int origin, int tile, int packedXZ, boolean isX, double scale, int size) {
        int local = packedXZ >= 0 ? (isX ? ((packedXZ >>> 4) & 15) : (packedXZ & 15)) : 8;
        int pos = origin + (int) Math.round((local + 0.5D) * scale);
        int pad = Math.max(2, size / 2 + 1);
        return Math.max(origin + pad, Math.min(origin + tile - pad, pos));
    }

    private void renderMilestonesTab(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        OdysseySnapshot snap = ClientState.get();

        // Wrapped controls card so long EN/RU text never clips on GUI Scale 3–4
        List<OrderedText> lines = this.textRenderer.wrapLines(Text.translatable("ui.onechunk.controls.body"), Math.max(80, w - 20));
        int ctrlH = 22 + Math.min(3, lines.size()) * 10;
        OdysseyTheme.drawBox(ctx, x, y, w, ctrlH, 0xFF132238, OdysseyTheme.ACCENT);
        ctx.drawText(this.textRenderer, OdysseyTheme.trim(this.textRenderer, I18n.translate("ui.onechunk.controls.title"), w - 20), x + 10, y + 6, OdysseyTheme.ACCENT, true);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            ctx.drawText(this.textRenderer, lines.get(i), x + 10, y + 18 + i * 10, OdysseyTheme.TEXT_MUTED, false);
        }

        int gridY = y + ctrlH + 8;
        int gridH = Math.max(20, h - (ctrlH + 8));
        int cols = w < 290 ? 1 : 2;
        int gap = 6;
        int cardW = (w - gap * (cols - 1)) / cols;
        int cardH = 26;

        List<OdysseySnapshot.AdvancementEntryDto> list = snap.advancements == null ? List.of() : snap.advancements;
        int rows = (list.size() + cols - 1) / cols;
        int totalH = rows * cardH + Math.max(0, rows - 1) * gap;
        maxScroll = Math.max(0, totalH - gridH);
        scrollOffset = MathHelper.clamp(scrollOffset, 0, maxScroll);

        String hoveredFullTitle = null;
        ctx.enableScissor(x, gridY, x + w, gridY + gridH);
        for (int i = 0; i < list.size(); i++) {
            OdysseySnapshot.AdvancementEntryDto adv = list.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = x + col * (cardW + gap);
            int cy = gridY + row * (cardH + gap) - (int) scrollOffset;
            if (cy + cardH < gridY || cy > gridY + gridH) continue;

            OdysseyTheme.drawBox(ctx, cx, cy, cardW, cardH, adv.rewarded ? OdysseyTheme.CARD_DONE : OdysseyTheme.CARD_BG, adv.rewarded ? 0xFF1F6F4A : OdysseyTheme.BORDER);
            String rawAdvTitle = (adv.titleKey != null && I18n.hasTranslation(adv.titleKey)) ? I18n.translate(adv.titleKey) : adv.title;
            String pill = adv.rewarded ? I18n.translate("ui.onechunk.done") : ("+" + adv.rewardChunks);
            int pw = OdysseyTheme.pillWidth(this.textRenderer, pill);
            int titleMax = Math.max(30, cardW - pw - 20);
            String title = OdysseyTheme.trim(this.textRenderer, rawAdvTitle, titleMax);
            ctx.drawText(this.textRenderer, title, cx + 8, cy + 9, adv.rewarded ? OdysseyTheme.SUCCESS : OdysseyTheme.TEXT, false);
            OdysseyTheme.drawPill(ctx, this.textRenderer, cx + cardW - pw - 6, cy + 6, 14, pill,
                    adv.rewarded ? 0xFF14532D : 0xFF172554, adv.rewarded ? OdysseyTheme.SUCCESS : OdysseyTheme.PURPLE);
            if (!title.equals(rawAdvTitle) && inside(mouseX, mouseY, cx, cy, cardW, cardH) && inside(mouseX, mouseY, x, gridY, w, gridH)) {
                hoveredFullTitle = rawAdvTitle;
            }
        }
        ctx.disableScissor();
        drawScrollbar(ctx, x + w - 3, gridY, gridH, totalH);
        if (hoveredFullTitle != null) {
            ctx.drawTooltip(this.textRenderer, Text.literal(hoveredFullTitle), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        for (int i = hitTargets.size() - 1; i >= 0; i--) {
            HitRect hr = hitTargets.get(i);
            if (inside(mouseX, mouseY, hr.x, hr.y, hr.w, hr.h)) {
                hr.action.run();
                return true;
            }
        }

        if (activeTab == TAB_MAP && inside(mouseX, mouseY, mapViewport.x, mapViewport.y, mapViewport.w, mapViewport.h)
                && !isInsideBlocked(mouseX, mouseY)) {
            draggingMap = true;
            dragStartX = mouseX;
            dragStartY = mouseY;
            draggedMoved = false;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == 0 && draggingMap && activeTab == TAB_MAP) {
            targetPanX += deltaX;
            targetPanZ += deltaY;
            clampMapPan();
            renderPanX = targetPanX;
            renderPanZ = targetPanZ;
            if (Math.abs(mouseX - dragStartX) + Math.abs(mouseY - dragStartY) > 4) {
                draggedMoved = true;
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingMap && activeTab == TAB_MAP) {
            draggingMap = false;
            if (!draggedMoved && !isInsideBlocked(mouseX, mouseY)) {
                tryExpandAtMapPosition(mouseX, mouseY);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void clampMapPan() {
        OdysseySnapshot snap = ClientState.get();
        int maxDist = 8;
        for (OdysseySnapshot.ChunkEntry ch : ClientState.openChunks()) {
            maxDist = Math.max(maxDist, Math.abs(ch.x - snap.centerChunkX));
            maxDist = Math.max(maxDist, Math.abs(ch.z - snap.centerChunkZ));
        }
        double limit = (maxDist + MAX_PAN_CHUNKS_MARGIN) * targetTileSize;
        targetPanX = MathHelper.clamp(targetPanX, -limit, limit);
        targetPanZ = MathHelper.clamp(targetPanZ, -limit, limit);
    }

    private void tryExpandAtMapPosition(double mouseX, double mouseY) {
        OdysseySnapshot snap = ClientState.get();
        if (snap.pendingChunks <= 0 || !ClientPlayNetworking.canSend(OdysseyNetworking.ExpandChunkPayload.ID)) return;

        double centerScreenX = mapViewport.x + mapViewport.w / 2.0D + renderPanX;
        double centerScreenY = mapViewport.y + mapViewport.h / 2.0D + renderPanZ;
        double tileF = renderTileSize;
        int tile = Math.max(8, (int) Math.round(tileF));

        for (OdysseySnapshot.ChunkEntry ch : ClientState.frontierChunks()) {
            int tx = (int) Math.round(centerScreenX + (ch.x - snap.centerChunkX) * tileF - tileF / 2.0D);
            int ty = (int) Math.round(centerScreenY + (ch.z - snap.centerChunkZ) * tileF - tileF / 2.0D);
            if (inside(mouseX, mouseY, tx, ty, tile, tile) && inside(mouseX, mouseY, mapViewport.x, mapViewport.y, mapViewport.w, mapViewport.h)) {
                ClientPlayNetworking.send(new OdysseyNetworking.ExpandChunkPayload(ch.x, ch.z));
                return;
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeTab == TAB_MAP && inside(mouseX, mouseY, mapViewport.x, mapViewport.y, mapViewport.w, mapViewport.h)) {
            targetTileSize = MathHelper.clamp(targetTileSize + (verticalAmount > 0 ? 4.0D : -4.0D), MIN_TILE, MAX_TILE);
            clampMapPan();
            return true;
        }
        if (activeTab == TAB_QUESTS && inside(mouseX, mouseY, chapterSidebarViewport.x, chapterSidebarViewport.y, chapterSidebarViewport.w, chapterSidebarViewport.h)) {
            chapterScrollOffset = MathHelper.clamp(chapterScrollOffset - verticalAmount * 18.0D, 0, chapterMaxScroll);
            return true;
        }
        if (inside(mouseX, mouseY, panelX, panelY + 56, panelW, panelH - 60)) {
            scrollOffset = MathHelper.clamp(scrollOffset - verticalAmount * 22.0D, 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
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

    private void drawScrollbar(DrawContext ctx, int barX, int barY, int viewH, int totalH) {
        if (totalH <= viewH || viewH <= 0) return;
        ctx.fill(barX, barY, barX + 2, barY + viewH, 0x33475569);
        int thumbH = Math.max(14, Math.round((float) viewH * viewH / totalH));
        int track = Math.max(1, viewH - thumbH);
        int thumbY = barY + (maxScroll <= 0 ? 0 : Math.round((float) (scrollOffset / maxScroll) * track));
        ctx.fill(barX, thumbY, barX + 2, thumbY + thumbH, OdysseyTheme.ACCENT);
    }

    private boolean isInsideBlocked(double mx, double my) {
        for (Rect r : mapBlockedRects) {
            if (inside(mx, my, r.x, r.y, r.w, r.h)) return true;
        }
        return false;
    }

    private static int blendColor(int c1, int c2, double t) {
        double clamped = Math.max(0.0D, Math.min(1.0D, t));
        int a = (int) Math.round(((c1 >>> 24) & 0xFF) * (1.0D - clamped) + ((c2 >>> 24) & 0xFF) * clamped);
        int r = (int) Math.round(((c1 >>> 16) & 0xFF) * (1.0D - clamped) + ((c2 >>> 16) & 0xFF) * clamped);
        int g = (int) Math.round(((c1 >>> 8) & 0xFF) * (1.0D - clamped) + ((c2 >>> 8) & 0xFF) * clamped);
        int b = (int) Math.round((c1 & 0xFF) * (1.0D - clamped) + (c2 & 0xFF) * clamped);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(null);
    }

    private record Rect(int x, int y, int w, int h) {}
    private record HitRect(int x, int y, int w, int h, Runnable action) {}
}
