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

    private final Screen parent;
    private int panelX, panelW, headerY, bodyY, bodyH;
    private int accY, accW, accGap = 5, bgY, bgW, bgGap = 5, rgbY, rgbW, rgbGap = 6, slH = 28, glowY;
    private int dragCh = -1;
    private double scroll = 0.0, maxScroll = 0.0;
    private float glowKnob = 1.0f, glowHov = 0.0f;
    private long lastFrameNs = 0L;
    private String hexLabel = "#3B6FF5";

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

        int iw = this.panelW - 24;
        this.accW = (iw - this.accGap * 3) / 4;
        this.accY = this.bodyY + 20;
        this.bgW = (iw - this.bgGap * 2) / 3;
        this.bgY = this.accY + 44 + 18;
        this.rgbW = (iw - this.rgbGap * 2) / 3;
        this.rgbY = this.bgY + 44 + 18;
        this.glowY = this.rgbY + this.slH + 8;

        int contentH = (this.glowY + 22 + 10) - this.bodyY;
        this.maxScroll = Math.max(0.0, contentH - this.bodyH);
        this.scroll = Math.min(this.scroll, this.maxScroll);
        syncHex();
    }

    private void syncHex() { this.hexLabel = String.format(Locale.ROOT, "#%06X", LiteConfig.get().themeAccent & 0xFFFFFF); }
    private void applyLive() { LiteConfig c = LiteConfig.get(); PolyUI.applyTheme(c.themeAccent, c.themeBg, c.themeBackdropGlow); syncHex(); }
    private int rgbX(int ch) { return this.panelX + 12 + ch * (this.rgbW + this.rgbGap); }
    private void setChannelFromMouse(int ch, double mx) {
        int sx = rgbX(ch);
        double t = Math.max(0.0, Math.min(1.0, (mx - (sx + 8)) / Math.max(1.0, this.rgbW - 16)));
        int v = (int) Math.round(t * 255.0);
        LiteConfig c = LiteConfig.get();
        int r = (c.themeAccent >>> 16) & 0xFF, g = (c.themeAccent >>> 8) & 0xFF, b = c.themeAccent & 0xFF;
        if (ch == 0) r = v; else if (ch == 1) g = v; else b = v;
        c.themeAccent = (r << 16) | (g << 8) | b;
        applyLive();
    }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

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
        if (hx + 52 < this.btnReset.x - 6) PolyUI.drawPill(g, this.font, hx, this.headerY + 9, 16, this.hexLabel, PolyUI.ACCENT_HOVER, PolyUI.ACCENT_SOFT, PolyUI.withAlpha(PolyUI.ACCENT, 0x70));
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
        for (int i = 0; i < 3; i++) {
            int sx = rgbX(i), sy = this.rgbY - so;
            PolyUI.drawCard(g, sx, sy, this.rgbW, this.slH, 6, PolyUI.CARD_BG, this.dragCh == i ? CH_COLS[i] : PolyUI.BORDER, PolyUI.SHEEN, false);
            g.text(this.font, CH_NAMES[i], sx + 8, sy + 5, PolyUI.TEXT_PRIMARY, false);
            String vt = String.valueOf(vals[i]);
            g.text(this.font, vt, sx + this.rgbW - this.font.width(vt) - 8, sy + 5, CH_COLS[i], false);
            int tx = sx + 8, tw = this.rgbW - 16, ty = sy + 19;
            PolyUI.roundedFill(g, tx, ty, tw, 4, 2, PolyUI.INPUT_BG);
            int fw = vals[i] == 0 ? 0 : Math.max(4, (tw * vals[i]) / 255);
            if (fw > 0) PolyUI.roundedFill(g, tx, ty, fw, 4, 2, CH_COLS[i]);
            PolyUI.roundedFill(g, Math.max(tx, Math.min(tx + tw - 6, tx + fw - 3)), ty - 2, 6, 8, 3, PolyUI.TEXT_PRIMARY);
        }

        int gy = this.glowY - so;
        boolean on = cfg.themeBackdropGlow, gh = hit(mx, my, ix, gy, iw, 22);
        this.glowKnob += ((on ? 1.0f : 0.0f) - this.glowKnob) * Math.min(1.0f, dt * 15.0f);
        this.glowHov += ((gh ? 1.0f : 0.0f) - this.glowHov) * Math.min(1.0f, dt * 14.0f);
        PolyUI.drawCard(g, ix, gy, iw, 22, 6, PolyUI.lerpColor(on ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.glowHov * 0.7f), on ? PolyUI.ACCENT : PolyUI.BORDER, PolyUI.SHEEN, false);
        int swX = ix + iw - 30, swY = gy + 5;
        PolyUI.roundedFill(g, swX, swY, 24, 12, 6, PolyUI.lerpColor(PolyUI.INPUT_BG, PolyUI.ACCENT, this.glowKnob));
        PolyUI.roundedOutline(g, swX, swY, 24, 12, 6, on ? PolyUI.ACCENT : PolyUI.BORDER_HOVER);
        PolyUI.roundedFill(g, swX + 2 + Math.round(this.glowKnob * 12.0f), swY + 2, 8, 8, 4, on ? (PolyUI.isLightColor(PolyUI.ACCENT) ? 0xFF0A0D14 : PolyUI.TEXT_PRIMARY) : PolyUI.TEXT_MUTED);
        g.text(this.font, "Ambient Backdrop Glow (live preview across client)", ix + 8, gy + 7, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);

        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 6, this.bodyY + 6, this.bodyY + this.bodyH - 6, this.scroll, this.maxScroll, this.bodyH + (int) this.maxScroll);
        super.extractRenderState(g, mx, my, d);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        double mx = e.x(), my = e.y(); int so = (int) this.scroll;
        LiteConfig cfg = LiteConfig.get();
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnReset.hit(mx, my)) { cfg.themeAccent = 0x3B6FF5; cfg.themeBg = 0x0A0D14; cfg.themeBackdropGlow = true; applyLive(); LiteConfig.save(); return true; }
        if (my < this.bodyY || my >= this.bodyY + this.bodyH) return false;
        int ix = this.panelX + 12, iw = this.panelW - 24;
        for (int i = 0; i < ACC_COLS.length; i++) if (hit(mx, my, ix + (i % 4) * (this.accW + this.accGap), this.accY + (i / 4) * 24 - so, this.accW, 20)) { cfg.themeAccent = ACC_COLS[i]; applyLive(); LiteConfig.save(); return true; }
        for (int i = 0; i < BG_COLS.length; i++) if (hit(mx, my, ix + (i % 3) * (this.bgW + this.bgGap), this.bgY + (i / 3) * 24 - so, this.bgW, 20)) { cfg.themeBg = BG_COLS[i]; applyLive(); LiteConfig.save(); return true; }
        for (int i = 0; i < 3; i++) if (hit(mx, my, rgbX(i), this.rgbY - so, this.rgbW, this.slH)) { this.dragCh = i; setChannelFromMouse(i, mx); return true; }
        if (hit(mx, my, ix, this.glowY - so, iw, 22)) { cfg.themeBackdropGlow = !cfg.themeBackdropGlow; applyLive(); LiteConfig.save(); return true; }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (this.dragCh >= 0 && e.button() == 0) { setChannelFromMouse(this.dragCh, e.x()); return true; } return super.mouseDragged(e, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (this.dragCh >= 0) { this.dragCh = -1; LiteConfig.save(); return true; } return super.mouseReleased(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) { if (this.maxScroll > 0.0) { this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll - sy * 20.0)); return true; } return super.mouseScrolled(mx, my, sx, sy); }
    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { LiteConfig.save(); this.minecraft.gui.setScreen(this.parent); }
}
