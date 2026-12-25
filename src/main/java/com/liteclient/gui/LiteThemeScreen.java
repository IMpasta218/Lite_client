package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public class LiteThemeScreen extends Screen {
    private static final int HEADER_H = 34;
    private static final String[] ACC_NAMES = {"Cobalt", "Emerald", "Amethyst", "Crimson", "Amber", "Rose", "Cyan", "Mono"};
    private static final int[] ACC_COLS = {0x3B6FF5, 0x2DD47E, 0x9B6DFF, 0xF0485C, 0xF5A524, 0xF472B6, 0x22D3EE, 0xE5E7EB};
    private static final String[] BG_NAMES = {"Midnight", "Obsidian", "AMOLED", "Slate", "Forest", "Plum"};
    private static final int[] BG_COLS = {0x0A0D14, 0x0F1014, 0x030305, 0x13161E, 0x09130F, 0x120B17};
    private static final String[] CH_NAMES = {"Red", "Green", "Blue"};
    private static final int[] CH_COLS = {0xFFEF4444, 0xFF22C55E, 0xFF3B82F6};
    private static final String[] SKIN_POS = {"Left", "Center", "Right"};
    private static final String[] BAR_POS = {"Top-Right", "Top-Left", "Bot-Right", "Bot-Left"};

    private final Screen parent;
    private int panelX, panelW, headerY, bodyY, bodyH;
    private int accY, accW, accGap = 5, bgY, bgW, bgGap = 5, rgbY, rgbW, rgbGap = 6, slH = 28, glowY;
    private int layY, row1Y, row2Y, offY, thirdW, halfW;
    private int dragId = -1; // 0..2 RGB, 3 SkinX, 4 SkinY, 5 QpX, 6 QpY
    private double scroll = 0.0, maxScroll = 0.0;
    private float glowKnob = 1.0f, glowHov = 0.0f;
    private long lastFrameNs = 0L;
    private String hexLabel = "#3B6FF5";

    private final PolyUI.Btn btnRandom = new PolyUI.Btn("Random", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnReset = new PolyUI.Btn("Reset", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);

    public LiteThemeScreen(Screen parent) {
        super(Component.literal("Theme & Colors"));
        this.parent = parent;
        this.glowKnob = LiteConfig.get().themeBackdropGlow ? 1.0f : 0.0f;
        syncHex();
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(30, this.width / 24));
        this.panelW = Math.min(500, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 8; this.bodyY = this.headerY + HEADER_H + 6;
        this.bodyH = Math.max(100, this.height - 8 - this.bodyY);
        this.btnDone.x = this.panelX + this.panelW - 62; this.btnDone.y = this.headerY + 6; this.btnDone.w = 54; this.btnDone.h = 22;
        this.btnReset.x = this.btnDone.x - 58; this.btnReset.y = this.headerY + 6; this.btnReset.w = 52; this.btnReset.h = 22;
        this.btnRandom.x = this.btnReset.x - 62; this.btnRandom.y = this.headerY + 6; this.btnRandom.w = 56; this.btnRandom.h = 22;

        int iw = this.panelW - 24;
        this.accW = (iw - this.accGap * 3) / 4; this.accY = this.bodyY + 20;
        this.bgW = (iw - this.bgGap * 2) / 3; this.bgY = this.accY + 44 + 18;
        this.rgbW = (iw - this.rgbGap * 2) / 3; this.rgbY = this.bgY + 44 + 18;
        this.glowY = this.rgbY + this.slH + 8;

        this.layY = this.glowY + 34;
        this.thirdW = (iw - 10) / 3;
        this.halfW = (iw - 6) / 2;
        this.row1Y = this.layY + 12;
        this.row2Y = this.row1Y + 27;
        this.offY = this.row2Y + 27;

        int contentH = (this.offY + 2 * 31 + 10) - this.bodyY;
        this.maxScroll = Math.max(0.0, contentH - this.bodyH);
        this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll));
        syncHex();
    }

    private void syncHex() { this.hexLabel = String.format(Locale.ROOT, "#%06X", LiteConfig.get().themeAccent & 0xFFFFFF); }
    private void applyLive() { LiteConfig c = LiteConfig.get(); PolyUI.applyTheme(c.themeAccent, c.themeBg, c.themeBackdropGlow); syncHex(); }
    private int rgbX(int ch) { return this.panelX + 12 + ch * (this.rgbW + this.rgbGap); }
    private int offX(int col) { return this.panelX + 12 + col * (this.halfW + 6); }
    private void randomizeTheme() {
        var rng = java.util.concurrent.ThreadLocalRandom.current();
        float hue = rng.nextFloat();
        float sat = 0.58f + rng.nextFloat() * 0.32f;
        float val = 0.84f + rng.nextFloat() * 0.16f;
        LiteConfig cfg = LiteConfig.get();
        cfg.themeAccent = hsvRgb(hue, sat, val);
        if (rng.nextInt(4) == 0) {
            cfg.themeBg = rng.nextBoolean() ? 0x05060A : 0x0A0D14;
        } else {
            float bgHue = (hue + (rng.nextBoolean() ? 0.0f : 0.08f)) % 1.0f;
            cfg.themeBg = hsvRgb(bgHue, 0.34f + rng.nextFloat() * 0.22f, 0.055f + rng.nextFloat() * 0.035f);
        }
        applyLive();
        LiteConfig.save();
    }

    private static int hsvRgb(float h, float s, float v) {
        float hh = (h - (float) Math.floor(h)) * 6.0f;
        int f = (int) hh;
        float rem = hh - f;
        float p = v * (1.0f - s), q = v * (1.0f - rem * s), t = v * (1.0f - (1.0f - rem) * s);
        float r, g, b;
        switch (f) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Math.round(r * 255.0f) << 16) | (Math.round(g * 255.0f) << 8) | Math.round(b * 255.0f);
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private void setDragValue(int id, double mx) {
        LiteConfig c = LiteConfig.get();
        if (id < 3) {
            int sx = rgbX(id);
            int v = (int) Math.round(clamp01((mx - (sx + 8)) / Math.max(1.0, this.rgbW - 16)) * 255.0);
            int r = (c.themeAccent >>> 16) & 0xFF, g = (c.themeAccent >>> 8) & 0xFF, b = c.themeAccent & 0xFF;
            if (id == 0) r = v; else if (id == 1) g = v; else b = v;
            c.themeAccent = (r << 16) | (g << 8) | b;
            applyLive();
            return;
        }
        int col = (id - 3) % 2;
        int sx = offX(col);
        double t = clamp01((mx - (sx + 8)) / Math.max(1.0, this.halfW - 16));
        if (id == 3) c.titleSkinOffsetX = (int) Math.round(-120 + t * 240);
        else if (id == 4) c.titleSkinOffsetY = (int) Math.round(-80 + t * 160);
        else if (id == 5) c.titleQpOffsetX = (int) Math.round(-120 + t * 240);
        else if (id == 6) c.titleQpOffsetY = (int) Math.round(-80 + t * 160);
    }

    private static double clamp01(double v) { return Math.max(0.0, Math.min(1.0, v)); }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float d) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1e9f);
        this.lastFrameNs = now;
        LiteConfig cfg = LiteConfig.get();
        if (cfg.lowSpecMode) g.fill(0, 0, this.width, this.height, PolyUI.BG_BASE);
        else PolyUI.drawBackdrop(g, this.width, this.height);

        PolyUI.drawCard(g, this.panelX, this.headerY, this.panelW, HEADER_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 14, PolyUI.ACCENT);
        g.text(this.font, "Theme & Colors", this.panelX + 22, this.headerY + 13, PolyUI.TEXT_PRIMARY, true);
        int hx = this.panelX + 22 + this.font.width("Theme & Colors") + 8;
        if (hx + 52 < this.btnRandom.x - 6) PolyUI.drawPill(g, this.font, hx, this.headerY + 9, 16, this.hexLabel, PolyUI.ACCENT_HOVER, PolyUI.ACCENT_SOFT, PolyUI.withAlpha(PolyUI.ACCENT, 0x70));
        this.btnRandom.draw(g, this.font, mx, my, true, dt);
        this.btnReset.draw(g, this.font, mx, my, true, dt);
        this.btnDone.draw(g, this.font, mx, my, true, dt);

        PolyUI.drawCard(g, this.panelX, this.bodyY, this.panelW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        int ix = this.panelX + 12, iw = this.panelW - 24, so = (int) this.scroll;
        g.enableScissor(this.panelX + 2, this.bodyY + 2, this.panelX + this.panelW - 2, this.bodyY + this.bodyH - 2);

        g.text(this.font, "Accent Presets", ix, this.accY - 11 - so, PolyUI.TEXT_MUTED, true);
        for (int i = 0; i < ACC_COLS.length; i++) {
            int cx = ix + (i % 4) * (this.accW + this.accGap), cy = this.accY + (i / 4) * 24 - so;
            boolean sel = (cfg.themeAccent & 0xFFFFFF) == ACC_COLS[i], hov = hit(mx, my, cx, cy, this.accW, 20);
            int col = 0xFF000000 | ACC_COLS[i];
            PolyUI.drawCard(g, cx, cy, this.accW, 20, 6, sel ? PolyUI.withAlpha(col, 0x33) : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), sel ? col : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), PolyUI.SHEEN, sel);
            PolyUI.drawGlowDot(g, cx + 8, cy + 7, col);
            g.text(this.font, this.font.plainSubstrByWidth(ACC_NAMES[i], this.accW - 22), cx + 18, cy + 6, sel ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, sel);
        }

        g.text(this.font, "Background Style", ix, this.bgY - 11 - so, PolyUI.TEXT_MUTED, true);
        for (int i = 0; i < BG_COLS.length; i++) {
            int cx = ix + (i % 3) * (this.bgW + this.bgGap), cy = this.bgY + (i / 3) * 24 - so;
            boolean sel = (cfg.themeBg & 0xFFFFFF) == BG_COLS[i], hov = hit(mx, my, cx, cy, this.bgW, 20);
            PolyUI.drawCard(g, cx, cy, this.bgW, 20, 6, 0xFF000000 | BG_COLS[i], sel ? PolyUI.ACCENT : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), PolyUI.SHEEN, sel);
            g.centeredText(this.font, BG_NAMES[i], cx + this.bgW / 2, cy + 6, sel ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
        }

        g.text(this.font, "Custom Accent RGB", ix, this.rgbY - 11 - so, PolyUI.TEXT_MUTED, true);
        int[] vals = {(cfg.themeAccent >>> 16) & 0xFF, (cfg.themeAccent >>> 8) & 0xFF, cfg.themeAccent & 0xFF};
        for (int i = 0; i < 3; i++) drawBar(g, rgbX(i), this.rgbY - so, this.rgbW, this.slH, CH_NAMES[i], String.valueOf(vals[i]), vals[i] / 255.0, CH_COLS[i], this.dragId == i);

        int gy = this.glowY - so;
        boolean on = cfg.themeBackdropGlow, gh = hit(mx, my, ix, gy, iw, 22);
        this.glowKnob += ((on ? 1.0f : 0.0f) - this.glowKnob) * Math.min(1.0f, dt * 15.0f);
        this.glowHov += ((gh ? 1.0f : 0.0f) - this.glowHov) * Math.min(1.0f, dt * 14.0f);
        PolyUI.drawCard(g, ix, gy, iw, 22, 6, PolyUI.lerpColor(on ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.glowHov * 0.7f), on ? PolyUI.ACCENT : PolyUI.BORDER, PolyUI.SHEEN, false);
        int swX = ix + iw - 30, swY = gy + 5;
        PolyUI.roundedFill(g, swX, swY, 24, 12, 6, PolyUI.lerpColor(PolyUI.INPUT_BG, PolyUI.ACCENT, this.glowKnob));
        PolyUI.roundedOutline(g, swX, swY, 24, 12, 6, on ? PolyUI.ACCENT : PolyUI.BORDER_HOVER);
        PolyUI.roundedFill(g, swX + 2 + Math.round(this.glowKnob * 12.0f), swY + 2, 8, 8, 4, on ? (PolyUI.isLightColor(PolyUI.ACCENT) ? 0xFF0A0D14 : PolyUI.TEXT_PRIMARY) : PolyUI.TEXT_MUTED);
        g.text(this.font, "Ambient Backdrop Glow (scroll down for Title Layout)", ix + 8, gy + 7, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);

        g.text(this.font, "Title Screen Layout", ix, this.layY - so, PolyUI.ACCENT_HOVER, true);
        int r1 = this.row1Y - so, r2 = this.row2Y - so;
        drawToggleChip(g, ix, r1, this.thirdW, 22, "Skin Preview", cfg.titleShowSkin, mx, my, PolyUI.GREEN);
        drawToggleChip(g, ix + this.thirdW + 5, r1, this.thirdW, 22, "Quickplay", cfg.titleShowQuickplay, mx, my, PolyUI.SKY);
        drawCycleChip(g, ix + (this.thirdW + 5) * 2, r1, iw - (this.thirdW + 5) * 2, 22, "Bar: " + (cfg.titleSidebarRight ? "Right" : "Left"), PolyUI.VIOLET, mx, my);
        drawCycleChip(g, ix, r2, this.halfW, 22, "Skin Side: " + SKIN_POS[Math.floorMod(cfg.titleSkinPos, 3)], PolyUI.GREEN, mx, my);
        drawCycleChip(g, ix + this.halfW + 6, r2, iw - this.halfW - 6, 22, "Accounts: " + BAR_POS[Math.floorMod(cfg.titleTopBarPos, 4)], PolyUI.AMBER, mx, my);

        int o1 = this.offY - so, o2 = o1 + 31;
        drawBar(g, offX(0), o1, this.halfW, 26, "Skin X", fmtOff(cfg.titleSkinOffsetX), (cfg.titleSkinOffsetX + 120) / 240.0, PolyUI.GREEN, this.dragId == 3);
        drawBar(g, offX(1), o1, this.halfW, 26, "Skin Y", fmtOff(cfg.titleSkinOffsetY), (cfg.titleSkinOffsetY + 80) / 160.0, PolyUI.GREEN, this.dragId == 4);
        drawBar(g, offX(0), o2, this.halfW, 26, "Quickplay X", fmtOff(cfg.titleQpOffsetX), (cfg.titleQpOffsetX + 120) / 240.0, PolyUI.SKY, this.dragId == 5);
        drawBar(g, offX(1), o2, this.halfW, 26, "Quickplay Y", fmtOff(cfg.titleQpOffsetY), (cfg.titleQpOffsetY + 80) / 160.0, PolyUI.SKY, this.dragId == 6);

        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 6, this.bodyY + 6, this.bodyY + this.bodyH - 6, this.scroll, this.maxScroll, this.bodyH + (int) this.maxScroll);
        super.extractRenderState(g, mx, my, d);
    }

    private void drawBar(GuiGraphicsExtractor g, int x, int y, int w, int h, String lbl, String vt, double norm, int col, boolean active) {
        PolyUI.drawCard(g, x, y, w, h, 6, PolyUI.CARD_BG, active ? col : PolyUI.BORDER, PolyUI.SHEEN, false);
        g.text(this.font, lbl, x + 8, y + 4, PolyUI.TEXT_PRIMARY, false);
        g.text(this.font, vt, x + w - this.font.width(vt) - 8, y + 4, col, false);
        int tx = x + 8, tw = w - 16, ty = y + h - 8;
        PolyUI.roundedFill(g, tx, ty, tw, 4, 2, PolyUI.INPUT_BG);
        int fw = norm <= 0.004 ? 0 : Math.max(4, (int) Math.round(tw * norm));
        if (fw > 0) PolyUI.roundedFill(g, tx, ty, fw, 4, 2, col);
        PolyUI.roundedFill(g, Math.max(tx, Math.min(tx + tw - 6, tx + fw - 3)), ty - 2, 6, 8, 3, PolyUI.TEXT_PRIMARY);
    }

    private void drawToggleChip(GuiGraphicsExtractor g, int x, int y, int w, int h, String lbl, boolean on, int mx, int my, int col) {
        boolean hov = hit(mx, my, x, y, w, h);
        PolyUI.drawCard(g, x, y, w, h, 6, on ? PolyUI.withAlpha(col, 0x26) : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), on ? col : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), PolyUI.SHEEN, false);
        PolyUI.drawGlowDot(g, x + 8, y + 8, on ? col : PolyUI.TEXT_DIM);
        g.text(this.font, this.font.plainSubstrByWidth(lbl, w - 22), x + 18, y + 7, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, on);
    }

    private void drawCycleChip(GuiGraphicsExtractor g, int x, int y, int w, int h, String lbl, int col, int mx, int my) {
        boolean hov = hit(mx, my, x, y, w, h);
        PolyUI.drawCard(g, x, y, w, h, 6, hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, hov ? col : PolyUI.BORDER, PolyUI.SHEEN, false);
        g.centeredText(this.font, this.font.plainSubstrByWidth(lbl, w - 10), x + w / 2, y + 7, hov ? PolyUI.TEXT_PRIMARY : col);
    }

    private static String fmtOff(int v) { return v > 0 ? "+" + v : String.valueOf(v); }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        double mx = e.x(), my = e.y(); int so = (int) this.scroll; LiteConfig cfg = LiteConfig.get();
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnRandom.hit(mx, my)) { randomizeTheme(); return true; }
        if (this.btnReset.hit(mx, my)) {
            cfg.themeAccent = 0x3B6FF5; cfg.themeBg = 0x0A0D14; cfg.themeBackdropGlow = true;
            cfg.titleShowSkin = true; cfg.titleShowQuickplay = true; cfg.titleSidebarRight = false;
            cfg.titleSkinPos = 2; cfg.titleTopBarPos = 0;
            cfg.titleSkinOffsetX = 0; cfg.titleSkinOffsetY = 0; cfg.titleQpOffsetX = 0; cfg.titleQpOffsetY = 0;
            applyLive(); LiteConfig.save(); return true;
        }
        if (my < this.bodyY || my >= this.bodyY + this.bodyH) return false;
        int ix = this.panelX + 12, iw = this.panelW - 24;
        for (int i = 0; i < ACC_COLS.length; i++) if (hit(mx, my, ix + (i % 4) * (this.accW + this.accGap), this.accY + (i / 4) * 24 - so, this.accW, 20)) { cfg.themeAccent = ACC_COLS[i]; applyLive(); LiteConfig.save(); return true; }
        for (int i = 0; i < BG_COLS.length; i++) if (hit(mx, my, ix + (i % 3) * (this.bgW + this.bgGap), this.bgY + (i / 3) * 24 - so, this.bgW, 20)) { cfg.themeBg = BG_COLS[i]; applyLive(); LiteConfig.save(); return true; }
        for (int i = 0; i < 3; i++) if (hit(mx, my, rgbX(i), this.rgbY - so, this.rgbW, this.slH)) { this.dragId = i; setDragValue(i, mx); return true; }
        if (hit(mx, my, ix, this.glowY - so, iw, 22)) { cfg.themeBackdropGlow = !cfg.themeBackdropGlow; applyLive(); LiteConfig.save(); return true; }
        int r1 = this.row1Y - so, r2 = this.row2Y - so, o1 = this.offY - so, o2 = o1 + 31;
        if (hit(mx, my, ix, r1, this.thirdW, 22)) { cfg.titleShowSkin = !cfg.titleShowSkin; LiteConfig.save(); return true; }
        if (hit(mx, my, ix + this.thirdW + 5, r1, this.thirdW, 22)) { cfg.titleShowQuickplay = !cfg.titleShowQuickplay; LiteConfig.save(); return true; }
        if (hit(mx, my, ix + (this.thirdW + 5) * 2, r1, iw - (this.thirdW + 5) * 2, 22)) { cfg.titleSidebarRight = !cfg.titleSidebarRight; LiteConfig.save(); return true; }
        if (hit(mx, my, ix, r2, this.halfW, 22)) { cfg.titleSkinPos = (cfg.titleSkinPos + 1) % 3; LiteConfig.save(); return true; }
        if (hit(mx, my, ix + this.halfW + 6, r2, iw - this.halfW - 6, 22)) { cfg.titleTopBarPos = (cfg.titleTopBarPos + 1) % 4; LiteConfig.save(); return true; }
        if (hit(mx, my, offX(0), o1, this.halfW, 26)) { this.dragId = 3; setDragValue(3, mx); return true; }
        if (hit(mx, my, offX(1), o1, this.halfW, 26)) { this.dragId = 4; setDragValue(4, mx); return true; }
        if (hit(mx, my, offX(0), o2, this.halfW, 26)) { this.dragId = 5; setDragValue(5, mx); return true; }
        if (hit(mx, my, offX(1), o2, this.halfW, 26)) { this.dragId = 6; setDragValue(6, mx); return true; }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (this.dragId >= 0 && e.button() == 0) { setDragValue(this.dragId, e.x()); return true; } return super.mouseDragged(e, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (this.dragId >= 0) { this.dragId = -1; LiteConfig.save(); return true; } return super.mouseReleased(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) { if (this.maxScroll > 0.0) { this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll - sy * 22.0)); return true; } return super.mouseScrolled(mx, my, sx, sy); }
    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { LiteConfig.save(); this.minecraft.gui.setScreen(this.parent); }
}
