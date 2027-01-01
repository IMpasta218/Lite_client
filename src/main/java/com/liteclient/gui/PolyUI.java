package com.liteclient.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class PolyUI {
    public static int BG_BASE = 0xFF090C13;
    public static int SURFACE = 0xE2101522;
    public static int DOCK_BG = 0xEC0C101B;
    public static int CARD_BG = 0xFF141A29;
    public static int CARD_HOVER = 0xFF1B2438;
    public static int CARD_SELECTED = 0xFF18284B;
    public static int INPUT_BG = 0xFF0A0D16;
    public static int BORDER = 0xFF263048;
    public static int BORDER_HOVER = 0xFF42547D;
    public static int ACCENT = 0xFF3B6FF5;
    public static int ACCENT_HOVER = 0xFF6092FF;
    public static int ACCENT_SOFT = 0x303B6FF5;

    private static int BTN_GHOST = 0xD8171E30;
    private static int BTN_GHOST_HOVER = 0xEE222C47;
    private static int BTN_DISABLED = 0xFF0E121D;
    private static int BTN_DISABLED_BD = 0xFF1A2031;
    private static int SCROLL_TRACK = 0xFF111624;

    public static final int DANGER_BG = 0xFF2A151D;
    public static final int DANGER = 0xFFE64B5C;
    public static final int DANGER_BORDER = 0xFF692736;
    public static final int SHEEN = 0x20FFFFFF;
    public static final int SHEEN_BRIGHT = 0x3DFFFFFF;
    public static final int SHADOW = 0x45000000;
    public static final int TEXT_PRIMARY = 0xFFF5F8FD;
    public static final int TEXT_MUTED = 0xFF9BA8C2;
    public static final int TEXT_DIM = 0xFF61708C;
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
        ACCENT_HOVER = lerpColor(ACCENT, 0xFFFFFFFF, 0.28f);
        ACCENT_SOFT = withAlpha(acc, 0x30);
        BG_BASE = 0xFF000000 | bg;
        SURFACE = withAlpha(lerpColor(BG_BASE, 0xFFFFFFFF, 0.042f), 0xE2);
        DOCK_BG = withAlpha(lerpColor(BG_BASE, 0xFFFFFFFF, 0.028f), 0xEC);
        CARD_BG = lerpColor(BG_BASE, 0xFFFFFFFF, 0.064f);
        CARD_HOVER = lerpColor(lerpColor(BG_BASE, 0xFFFFFFFF, 0.11f), ACCENT, 0.08f);
        CARD_SELECTED = lerpColor(BG_BASE, ACCENT, 0.26f);
        INPUT_BG = lerpColor(BG_BASE, 0xFF000000, 0.28f);
        BORDER = lerpColor(BG_BASE, 0xFFFFFFFF, 0.14f);
        BORDER_HOVER = lerpColor(lerpColor(BG_BASE, 0xFFFFFFFF, 0.25f), ACCENT, 0.36f);
        GLOW_TOP = lerpColor(BG_BASE, ACCENT, 0.42f);
        GLOW_BOT = lerpColor(BG_BASE, ACCENT, 0.24f);

        BTN_GHOST = withAlpha(lerpColor(BG_BASE, 0xFFFFFFFF, 0.075f), 0xDC);
        BTN_GHOST_HOVER = withAlpha(lerpColor(lerpColor(BG_BASE, 0xFFFFFFFF, 0.14f), ACCENT, 0.16f), 0xF0);
        BTN_DISABLED = lerpColor(BG_BASE, 0xFFFFFFFF, 0.025f);
        BTN_DISABLED_BD = lerpColor(BG_BASE, 0xFFFFFFFF, 0.075f);
        SCROLL_TRACK = lerpColor(BG_BASE, 0xFFFFFFFF, 0.045f);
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

    public static int withAlpha(int rgb, int alpha) { return ((alpha & 0xFF) << 24) | (rgb & 0x00FFFFFF); }

    public static int lerpColor(int a, int b, float t) {
        if (t <= 0.0f) return a;
        if (t >= 1.0f) return b;
        int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        return ((aa + (int) ((ba - aa) * t)) << 24) | ((ar + (int) ((br - ar) * t)) << 16)
                | ((ag + (int) ((bg - ag) * t)) << 8) | (ab + (int) ((bb - ab) * t));
    }

    public static void drawBackdrop(GuiGraphicsExtractor g, int w, int h) {
        g.fill(0, 0, w, h, BG_BASE);
        if (!BACKDROP_GLOW) return;
        int bandH = Math.max(8, h / 22);
        for (int i = 0; i < 11; i++) {
            float f = 1.0f - (float) i / 11;
            g.fill(0, i * bandH, w, Math.min(h, (i + 1) * bandH), withAlpha(GLOW_TOP, (int) (48.0f * f * f)));
        }
        for (int i = 0; i < 5; i++) {
            float f = 1.0f - (float) i / 5;
            int y2 = h - i * bandH;
            g.fill(0, Math.max(0, y2 - bandH), w, y2, withAlpha(GLOW_BOT, (int) (26.0f * f * f)));
        }
        g.fill(0, 0, w, 1, withAlpha(ACCENT_HOVER, 0x38));
    }

    public static void roundedFill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        int cr = Math.min(r, Math.min(w, h) / 2);
        if (cr <= 1) { g.fill(x, y, x + w, y + h, color); return; }
        int[] ins = insets(cr); int k = ins.length;
        for (int i = 0; i < k; i++) { int in = ins[i]; g.fill(x + in, y + i, x + w - in, y + i + 1, color); }
        g.fill(x, y + k, x + w, y + h - k, color);
        for (int i = 0; i < k; i++) { int in = ins[i]; g.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, color); }
    }

    public static void roundedOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        int cr = Math.min(r, Math.min(w, h) / 2);
        if (cr <= 1) { g.outline(x, y, w, h, color); return; }
        int[] ins = insets(cr); int k = ins.length;
        g.fill(x + ins[0], y, x + w - ins[0], y + 1, color);
        g.fill(x + ins[0], y + h - 1, x + w - ins[0], y + h, color);
        for (int i = 1; i < k; i++) {
            int prev = ins[i - 1], curr = ins[i], span = Math.max(1, prev - curr);
            g.fill(x + curr, y + i, x + curr + span, y + i + 1, color);
            g.fill(x + w - curr - span, y + i, x + w - curr, y + i + 1, color);
            g.fill(x + curr, y + h - 1 - i, x + curr + span, y + h - i, color);
            g.fill(x + w - curr - span, y + h - 1 - i, x + w - curr, y + h - i, color);
        }
        g.fill(x, y + k, x + 1, y + h - k, color);
        g.fill(x + w - 1, y + k, x + w, y + h - k, color);
    }

    public static void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int bg, int border, int sheen, boolean shadow) {
        if (shadow) {
            roundedFill(g, x - 2, y + 1, w + 4, h + 3, Math.min(8, r + 2), 0x16000000);
            roundedFill(g, x - 1, y + 2, w + 2, h + 2, Math.min(8, r + 1), 0x22000000);
            roundedFill(g, x, y + 3, w, h, r, 0x36000000);
        }
        roundedFill(g, x, y, w, h, r, bg);
        if (h >= 6) {
            int cr = Math.min(r, Math.min(w, h) / 2);
            int in = cr <= 1 ? 1 : insets(cr)[0] + 1;
            if (w > in * 2) {
                if (sheen != 0) g.fill(x + in, y + 1, x + w - in, y + 2, sheen);
                if (h >= 16) g.fill(x + in, y + h - 2, x + w - in, y + h - 1, 0x1C000000);
            }
        }
        if (border != 0) roundedOutline(g, x, y, w, h, r, border);
    }

    public static void drawPill(GuiGraphicsExtractor g, Font font, int x, int y, int h, String text, int fg, int bg, int border) {
        int w = font.width(text) + 14;
        int r = Math.min(6, h / 2);
        roundedFill(g, x, y, w, h, r, bg);
        if (h >= 10 && w > 8) g.fill(x + 3, y + 1, x + w - 3, y + 2, 0x1EFFFFFF);
        if (border != 0) roundedOutline(g, x, y, w, h, r, border);
        g.centeredText(font, text, x + w / 2, y + (h - 8) / 2, fg);
    }

    public static void drawGlowDot(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x - 2, y - 2, x + 7, y + 7, withAlpha(color, 0x1E));
        g.fill(x - 1, y - 1, x + 6, y + 6, withAlpha(color, 0x44));
        g.fill(x, y + 1, x + 5, y + 4, color);
        g.fill(x + 1, y, x + 4, y + 5, color);
        g.fill(x + 1, y + 1, x + 3, y + 3, lerpColor(color, 0xFFFFFFFF, 0.55f));
    }

    public static void drawSearchIcon(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x + 1, y, x + 5, y + 1, c); g.fill(x + 1, y + 5, x + 5, y + 6, c);
        g.fill(x, y + 1, x + 1, y + 5, c); g.fill(x + 5, y + 1, x + 6, y + 5, c);
        g.fill(x + 5, y + 5, x + 6, y + 6, c); g.fill(x + 6, y + 6, x + 7, y + 7, c); g.fill(x + 7, y + 7, x + 8, y + 8, c);
    }

    public static void drawChevronUp(GuiGraphicsExtractor g, int cx, int cy, int c) {
        g.fill(cx, cy, cx + 1, cy + 1, c); g.fill(cx - 1, cy + 1, cx, cy + 2, c); g.fill(cx + 1, cy + 1, cx + 2, cy + 2, c);
        g.fill(cx - 2, cy + 2, cx - 1, cy + 3, c); g.fill(cx + 2, cy + 2, cx + 3, cy + 3, c);
    }

    public static void drawChevronDown(GuiGraphicsExtractor g, int cx, int cy, int c) {
        g.fill(cx - 2, cy, cx - 1, cy + 1, c); g.fill(cx + 2, cy, cx + 3, cy + 1, c);
        g.fill(cx - 1, cy + 1, cx, cy + 2, c); g.fill(cx + 1, cy + 1, cx + 2, cy + 2, c); g.fill(cx, cy + 2, cx + 1, cy + 3, c);
    }

    public static void drawPlayTriangle(GuiGraphicsExtractor g, int x, int y, int c) {
        g.fill(x, y, x + 1, y + 7, c); g.fill(x + 1, y + 1, x + 2, y + 6, c);
        g.fill(x + 2, y + 2, x + 3, y + 5, c); g.fill(x + 3, y + 3, x + 4, y + 4, c);
    }

    public static void drawScrollbar(GuiGraphicsExtractor g, int x, int top, int bottom, double offset, double maxScroll, int contentH) {
        if (maxScroll <= 0.0) return;
        int trackH = bottom - top;
        roundedFill(g, x, top, 4, trackH, 2, SCROLL_TRACK);
        int thumbH = Math.max(20, (int) ((double) trackH * trackH / Math.max(1, contentH)));
        int thumbY = top + (int) ((trackH - thumbH) * (offset / maxScroll));
        roundedFill(g, x, thumbY, 4, thumbH, 2, ACCENT);
        g.fill(x + 1, thumbY + 1, x + 3, Math.max(thumbY + 2, thumbY + thumbH - 1), ACCENT_HOVER);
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

        public Btn(String label, int style) { this.label = label; this.style = style; }
        public boolean hit(double mx, double my) { return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h; }

        public void draw(GuiGraphicsExtractor g, Font font, int mx, int my, boolean allowHover, float dt) {
            float target = (allowHover && this.enabled && hit(mx, my)) ? 1.0f : 0.0f;
            this.hover += (target - this.hover) * Math.min(1.0f, dt * 15.0f);
            int bg, border, sheen, txt;
            if (!this.enabled) {
                bg = BTN_DISABLED; border = BTN_DISABLED_BD; sheen = 0; txt = TEXT_DIM;
            } else if (this.style == PRIMARY) {
                bg = lerpColor(ACCENT, ACCENT_HOVER, this.hover);
                border = lerpColor(lerpColor(ACCENT, 0xFFFFFFFF, 0.24f), lerpColor(ACCENT, 0xFFFFFFFF, 0.55f), this.hover);
                sheen = SHEEN_BRIGHT;
                txt = isLightColor(bg) ? 0xFF0A0D14 : TEXT_PRIMARY;
            } else if (this.style == DANGER_STYLE) {
                bg = lerpColor(DANGER_BG, DANGER, this.hover);
                border = lerpColor(DANGER_BORDER, 0xFFF57684, this.hover);
                sheen = this.hover > 0.2f ? SHEEN_BRIGHT : SHEEN;
                txt = lerpColor(0xFFF3A1AA, TEXT_PRIMARY, this.hover);
            } else {
                bg = lerpColor(BTN_GHOST, BTN_GHOST_HOVER, this.hover);
                border = lerpColor(BORDER, BORDER_HOVER, this.hover);
                sheen = this.hover > 0.2f ? SHEEN_BRIGHT : SHEEN;
                txt = lerpColor(TEXT_MUTED, TEXT_PRIMARY, 0.55f + this.hover * 0.45f);
            }
            if (this.enabled && this.style == PRIMARY && this.hover > 0.05f) {
                roundedOutline(g, this.x - 1, this.y - 1, this.w + 2, this.h + 2, 7, withAlpha(ACCENT_HOVER, Math.round(this.hover * 90.0f)));
            }
            drawCard(g, this.x, this.y, this.w, this.h, 6, bg, border, sheen, this.enabled && this.style == PRIMARY);
            if (this.enabled && this.style == PRIMARY && this.h >= 14 && this.w > 12) {
                g.fill(this.x + 3, this.y + 2, this.x + this.w - 3, this.y + this.h / 2, 0x16FFFFFF);
            } else if (this.enabled && this.style == GHOST && this.hover > 0.12f && this.h >= 12) {
                roundedFill(g, this.x + 2, this.y + 4, 2, this.h - 8, 1, withAlpha(ACCENT_HOVER, Math.round(this.hover * 210.0f)));
            }
            String labelDraw = font.plainSubstrByWidth(this.label, Math.max(8, this.w - 10));
            g.centeredText(font, labelDraw, this.x + this.w / 2, this.y + (this.h - 8) / 2, txt);
        }
    }
}
