package com.onechunk.client.ui;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public final class OdysseyTheme {
    public static final int BACKDROP = 0xAA020617;
    public static final int PANEL_BG = 0xF00F172A;
    public static final int PANEL_HEADER = 0xFF131E33;
    public static final int CARD_BG = 0xFF1E293B;
    public static final int CARD_BG_HOVER = 0xFF263549;
    public static final int CARD_DONE = 0xFF142B22;
    public static final int BORDER = 0xFF334155;
    public static final int BORDER_ACTIVE = 0xFF38BDF8;

    public static final int TEXT = 0xFFF1F5F9;
    public static final int TEXT_MUTED = 0xFF94A3B8;
    public static final int TEXT_DIM = 0xFF64748B;

    public static final int ACCENT = 0xFF38BDF8;
    public static final int SUCCESS = 0xFF22C55E;
    public static final int AMBER = 0xFFF59E0B;
    public static final int DANGER = 0xFFEF4444;
    public static final int PURPLE = 0xFFC084FC;

    private OdysseyTheme() {
    }

    public static void drawBox(DrawContext ctx, int x, int y, int w, int h, int bg, int border) {
        ctx.fill(x, y, x + w, y + h, bg);
        ctx.drawBorder(x, y, w, h, border);
    }

    public static void drawProgressBar(DrawContext ctx, int x, int y, int w, int h, float ratio, int fillColor) {
        float clamped = Math.max(0.0F, Math.min(1.0F, ratio));
        ctx.fill(x, y, x + w, y + h, 0xFF0B1220);
        int fillW = Math.round(w * clamped);
        if (fillW > 0) {
            ctx.fill(x, y, x + fillW, y + h, fillColor);
        }
    }

    public static void drawPill(DrawContext ctx, TextRenderer tr, int x, int y, int h, String label, int bg, int fg) {
        int w = tr.getWidth(label) + 10;
        ctx.fill(x, y, x + w, y + h, bg);
        ctx.drawText(tr, label, x + 5, y + (h - 8) / 2, fg, false);
    }

    public static int pillWidth(TextRenderer tr, String label) {
        return tr.getWidth(label) + 10;
    }

    public static String trim(TextRenderer tr, String text, int maxWidth) {
        if (text == null) return "";
        if (tr.getWidth(text) <= maxWidth) return text;
        return tr.trimToWidth(text, Math.max(8, maxWidth - tr.getWidth("..."))) + "...";
    }
}
