package com.liteclient.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class PolyUI {
    public static int BG_BASE = 0xFF0A0D14;
    public static int SURFACE = 0xEE121622;
    public static int DOCK_BG = 0xF0111521;
    public static int CARD_BG = 0xFF141926;
    public static int CARD_HOVER = 0xFF192031;
    public static int CARD_SELECTED = 0xFF192542;
    public static int INPUT_BG = 0xFF0D111C;
    public static int BORDER = 0xFF232A3E;
    public static int BORDER_HOVER = 0xFF333F5E;
    public static int ACCENT = 0xFF3B6FF5;
    public static int ACCENT_HOVER = 0xFF5484FF;
    public static int ACCENT_SOFT = 0x293B6FF5;
    public static final int DANGER_BG = 0xFF2A161E;
    public static final int DANGER = 0xFFE04858;
    public static final int DANGER_BORDER = 0xFF5E2331;
    public static final int SHEEN = 0x16FFFFFF;
    public static final int SHEEN_BRIGHT = 0x2BFFFFFF;
    public static final int SHADOW = 0x42000000;
    public static final int TEXT_PRIMARY = 0xFFF4F6FB;
    public static final int TEXT_MUTED = 0xFF94A0B8;
    public static final int TEXT_DIM = 0xFF5E6B85;
    public static final int GREEN = 0xFF2DD47E;
    public static final int SKY = 0xFF38BDF8;
    public static final int AMBER = 0xFFF5B731;
    public static final int VIOLET = 0xFFA78BFA;

    private static final int[] R2 = {1};
    private static final int[] R4 = {2, 1};
    private static final int[] R5 = {3, 1, 1};
    private static final int[] R6 = {4, 2, 1, 1};
    private static final int[] R8 = {5, 3, 2, 1, 1};

    public static int GLOW_TOP = 0xFF28499C;
    public static int GLOW_BOT = 0xFF1E2F60;
    public static boolean BACKDROP_GLOW = true;

    public static void applyTheme(int accentRgb, int bgRgb, boolean glow) {
        int acc = accentRgb & 0x00FFFFFF;
        int bg = bgRgb & 0x00FFFFFF;
        BACKDROP_GLOW = glow;
        ACCENT = 0xFF000000 | acc;
        ACCENT_HOVER = lerpColor(ACCENT, 0xFFFFFFFF, 0.24f);
        ACCENT_SOFT = withAlpha(acc, 0x2A);
        BG_BASE = 0xFF000000 | bg;
        SURFACE = withAlpha(lerpColor(BG_BASE, 0xFFFFFFFF, 0.048f), 0xEE);
        DOCK_BG = withAlpha(lerpColor(BG_BASE, 0xFFFFFFFF, 0.036f), 0xF0);
        CARD_BG = lerpColor(BG_BASE, 0xFFFFFFFF, 0.058f);
        CARD_HOVER = lerpColor(BG_BASE, 0xFFFFFFFF, 0.098f);
        CARD_SELECTED = lerpColor(BG_BASE, ACCENT, 0.24f);
        INPUT_BG = lerpColor(BG_BASE, 0xFF000000, 0.22f);
        BORDER = lerpColor(BG_BASE, 0xFFFFFFFF, 0.135f);
        BORDER_HOVER = lerpColor(lerpColor(BG_BASE, 0xFFFFFFFF, 0.22f), ACCENT, 0.26f);
        GLOW_TOP = lerpColor(BG_BASE, ACCENT, 0.36f);
        GLOW_BOT = lerpColor(BG_BASE, ACCENT, 0.22f);
    }

    public static boolean isLightColor(int argb) {
        int r = (argb >>> 16) & 0xFF, g = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        return (r * 299 + g * 587 + b * 114) > 186000;
    }

    private PolyUI() {}

    private static int[] insets(int r) {
        if (r <= 2) return R2;
        if (r <= 4) return R4;
        if (r == 5) return R5;
        if (r <= 7) return R6;
        return R8;
    }

    public static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0x00FFFFFF);
    }

    public static int lerpColor(int a, int b, float t) {
        if (t <= 0.0f) return a;
        if (t >= 1.0f) return b;
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        int ra = aa + (int) ((ba - aa) * t);
        int rr = ar + (int) ((br - ar) * t);
        int rg = ag + (int) ((bg - ag) * t);
        int rb = ab + (int) ((bb - ab) * t);
        return (ra << 24) | (rr << 16) | (rg << 8) | rb;
    }

    public static void drawBackdrop(GuiGraphicsExtractor g, int w, int h) {
        g.fill(0, 0, w, h, BG_BASE);
        if (!BACKDROP_GLOW) return;
        int bandH = Math.max(12, h / 14);
        for (int i = 0; i < 6; i++) {
            float f = 1.0f - (float) i / 6;
            g.fill(0, i * bandH, w, Math.min(h, (i + 1) * bandH), withAlpha(GLOW_TOP, (int) (38.0f * f * f)));
        }
        for (int i = 0; i < 3; i++) {
            float f = 1.0f - (float) i / 3;
            int y2 = h - i * bandH;
            g.fill(0, Math.max(0, y2 - bandH), w, y2, withAlpha(GLOW_BOT, (int) (20.0f * f * f)));
        }
    }

    public static void roundedFill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        int cr = Math.min(r, Math.min(w, h) / 2);
        if (cr <= 1) { g.fill(x, y, x + w, y + h, color); return; }
        int[] ins = insets(cr);
        int k = ins.length;
        for (int i = 0; i < k; i++) {
            int in = ins[i];
            g.fill(x + in, y + i, x + w - in, y + i + 1, color);
        }
        g.fill(x, y + k, x + w, y + h - k, color);
        for (int i = 0; i < k; i++) {
            int in = ins[i];
            g.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, color);
        }
    }

    public static void roundedOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        int cr = Math.min(r, Math.min(w, h) / 2);
        if (cr <= 1) { g.outline(x, y, w, h, color); return; }
        int[] ins = insets(cr);
        int k = ins.length;
        g.fill(x + ins[0], y, x + w - ins[0], y + 1, color);
        g.fill(x + ins[0], y + h - 1, x + w - ins[0], y + h, color);
        for (int i = 1; i < k; i++) {
            int prev = ins[i - 1], curr = ins[i];
            int span = Math.max(1, prev - curr);
            g.fill(x + curr, y + i, x + curr + span, y + i + 1, color);
            g.fill(x + w - curr - span, y + i, x + w - curr, y + i + 1, color);
            g.fill(x + curr, y + h - 1 - i, x + curr + span, y + h - i, color);
            g.fill(x + w - curr - span, y + h - 1 - i, x + w - curr, y + h - i, color);
        }
        g.fill(x, y + k, x + 1, y + h - k, color);
        g.fill(x + w - 1, y + k, x + w, y + h - k, color);
    }

    public static void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int bg, int border, int sheen, boolean shadow) {
        if (shadow) roundedFill(g, x, y + 2, w, h, r, SHADOW);
        roundedFill(g, x, y, w, h, r, bg);
        if (sheen != 0 && h >= 4) {
            int cr = Math.min(r, Math.min(w, h) / 2);
            int in = cr <= 1 ? 1 : insets(cr)[0] + 1;
            if (w > in * 2) g.fill(x + in, y + 1, x + w - in, y + 2, sheen);
        }
        if (border != 0) roundedOutline(g, x, y, w, h, r, border);
    }

    public static void drawPill(GuiGraphicsExtractor g, Font font, int x, int y, int h, String text, int fg, int bg, int border) {
        int w = font.width(text) + 12;
        int r = Math.min(6, h / 2);
        roundedFill(g, x, y, w, h, r, bg);
        if (border != 0) roundedOutline(g, x, y, w, h, r, border);
        g.centeredText(font, text, x + w / 2, y + (h - 8) / 2, fg);
    }

    public static void drawGlowDot(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x - 1, y - 1, x + 6, y + 6, withAlpha(color, 0x38));
        g.fill(x, y + 1, x + 5, y + 4, color);
        g.fill(x + 1, y, x + 4, y + 5, color);
    }

    public static void drawSearchIcon(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 1, y, x + 5, y + 1, c);
        g.fill(x + 1, y + 5, x + 5, y + 6, c);
        g.fill(x, y + 1, x + 1, y + 5, c);
        g.fill(x + 5, y + 1, x + 6, y + 5, c);
        g.fill(x + 5, y + 5, x + 6, y + 6, c);
        g.fill(x + 6, y + 6, x + 7, y + 7, c);
        g.fill(x + 7, y + 7, x + 8, y + 8, c);
    }

    public static void drawChevronUp(GuiGraphicsExtractor g, int cx, int cy, int c) {
        g.fill(cx, cy, cx + 1, cy + 1, c);
        g.fill(cx - 1, cy + 1, cx, cy + 2, c);
        g.fill(cx + 1, cy + 1, cx + 2, cy + 2, c);
        g.fill(cx - 2, cy + 2, cx - 1, cy + 3, c);
        g.fill(cx + 2, cy + 2, cx + 3, cy + 3, c);
    }

    public static void drawChevronDown(GuiGraphicsExtractor g, int cx, int cy, int c) {
        g.fill(cx - 2, cy, cx - 1, cy + 1, c);
        g.fill(cx + 2, cy, cx + 3, cy + 1, c);
        g.fill(cx - 1, cy + 1, cx, cy + 2, c);
        g.fill(cx + 1, cy + 1, cx + 2, cy + 2, c);
        g.fill(cx, cy + 2, cx + 1, cy + 3, c);
    }

    public static void drawPlayTriangle(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x, y, x + 1, y + 7, c);
        g.fill(x + 1, y + 1, x + 2, y + 6, c);
        g.fill(x + 2, y + 2, x + 3, y + 5, c);
        g.fill(x + 3, y + 3, x + 4, y + 4, c);
    }

    public static void drawScrollbar(GuiGraphicsExtractor g, int x, int top, int bottom, double offset, double maxScroll, int contentH) {
        if (maxScroll <= 0.0) return;
        int trackH = bottom - top;
        roundedFill(g, x, top, 4, trackH, 2, 0xFF161C2B);
        int thumbH = Math.max(20, (int) ((double) trackH * trackH / Math.max(1, contentH)));
        int thumbY = top + (int) ((trackH - thumbH) * (offset / maxScroll));
        roundedFill(g, x, thumbY, 4, thumbH, 2, ACCENT);
    }

    public static final class Btn {
        public static final int GHOST = 0;
        public static final int PRIMARY = 1;
        public static final int DANGER_STYLE = 2;

        public final String label;
        public final int style;
        public int x, y, w, h;
        public boolean enabled = true;
        private float hover = 0.0f;

        public Btn(String label, int style) {
            this.label = label;
            this.style = style;
        }

        public boolean hit(double mx, double my) {
            return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
        }

        public void draw(GuiGraphicsExtractor g, Font font, int mx, int my, boolean allowHover, float dt) {
            float target = (allowHover && this.enabled && hit(mx, my)) ? 1.0f : 0.0f;
            float speed = Math.min(1.0f, dt * 14.0f);
            this.hover += (target - this.hover) * speed;
            int bg, border, sheen, txt;
            if (!this.enabled) {
                bg = 0xFF10141F; border = 0xFF1B2133; sheen = 0; txt = TEXT_DIM;
            } else if (this.style == PRIMARY) {
                bg = lerpColor(ACCENT, ACCENT_HOVER, this.hover);
                border = lerpColor(lerpColor(ACCENT, 0xFFFFFFFF, 0.16f), lerpColor(ACCENT, 0xFFFFFFFF, 0.42f), this.hover);
                sheen = SHEEN_BRIGHT;
                txt = isLightColor(bg) ? 0xFF0A0D14 : TEXT_PRIMARY;
            } else if (this.style == DANGER_STYLE) {
                bg = lerpColor(DANGER_BG, DANGER, this.hover);
                border = lerpColor(DANGER_BORDER, 0xFFF26D7B, this.hover);
                sheen = this.hover > 0.2f ? SHEEN_BRIGHT : SHEEN;
                txt = lerpColor(0xFFF3A1AA, TEXT_PRIMARY, this.hover);
            } else {
                bg = lerpColor(0xFF181E2E, 0xFF222B42, this.hover);
                border = lerpColor(BORDER, BORDER_HOVER, this.hover);
                sheen = SHEEN;
                txt = TEXT_PRIMARY;
            }
            drawCard(g, this.x, this.y, this.w, this.h, 6, bg, border, sheen, this.enabled && this.style == PRIMARY);
            String labelDraw = font.plainSubstrByWidth(this.label, Math.max(8, this.w - 10));
            g.centeredText(font, labelDraw, this.x + this.w / 2, this.y + (this.h - 8) / 2, txt);
        }
    }
}
