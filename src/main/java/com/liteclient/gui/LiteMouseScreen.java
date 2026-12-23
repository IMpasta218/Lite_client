package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.MouseSettingsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public class LiteMouseScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38;

    private final Screen parent;
    private final Options options;
    private int dragIdx = -1;
    private long lastFrameNs = 0L;
    private boolean dirty = false;

    private int panelX, panelW, headerY, bodyY, bodyH, dockY, dockW, dockX;
    private int sX, sW, s0Y, s1Y, sH = 34;
    private double sensNorm, wheelNorm, lastSens = -1, lastWheel = -1;
    private String sensText = "", wheelText = "";
    private final float[] sHov = new float[2];
    private final ToggleRow[] toggles = new ToggleRow[4];

    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);

    public LiteMouseScreen(Screen parent, Options options) {
        super(Component.literal("Mouse Settings"));
        this.parent = parent; this.options = options;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(34, this.width / 22));
        this.panelW = Math.min(440, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.bodyY = this.headerY + HEADER_H + 8;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(140, this.dockY - 8 - this.bodyY);
        this.dockW = Math.min(this.panelW, 180); this.dockX = (this.width - this.dockW) / 2;

        this.btnDone.x = this.panelX + this.panelW - 64; this.btnDone.y = this.headerY + 8; this.btnDone.w = 54; this.btnDone.h = 22;
        this.btnVanilla.x = this.btnDone.x - 62; this.btnVanilla.y = this.headerY + 8; this.btnVanilla.w = 56; this.btnVanilla.h = 22;

        this.sX = this.panelX + 12; this.sW = this.panelW - 24;
        this.s0Y = this.bodyY + 12;
        this.s1Y = this.s0Y + this.sH + 8;

        int ty = this.s1Y + this.sH + 12, half = (this.sW - 8) / 2, rw = this.sW - half - 8;
        this.toggles[0] = new ToggleRow(this.sX, ty, half, 26, "Invert Mouse X", PolyUI.AMBER, () -> this.options.invertMouseX().get(), v -> this.options.invertMouseX().set(v));
        this.toggles[1] = new ToggleRow(this.sX + half + 8, ty, rw, 26, "Invert Mouse Y", PolyUI.AMBER, () -> this.options.invertMouseY().get(), v -> this.options.invertMouseY().set(v));
        this.toggles[2] = new ToggleRow(this.sX, ty + 32, half, 26, "Discrete Scrolling", PolyUI.SKY, () -> this.options.discreteMouseScroll().get(), v -> this.options.discreteMouseScroll().set(v));
        this.toggles[3] = new ToggleRow(this.sX + half + 8, ty + 32, rw, 26, "Raw Mouse Input", PolyUI.GREEN, () -> this.options.rawMouseInput().get(), v -> this.options.rawMouseInput().set(v));
        refreshSliders();
    }

    private void refreshSliders() {
        double sv = Math.max(0.0, Math.min(1.0, this.options.sensitivity().get()));
        this.sensNorm = sv;
        if (sv != this.lastSens) {
            this.lastSens = sv;
            int pct = (int) Math.round(sv * 200.0);
            this.sensText = pct == 0 ? "*yawn*" : (pct == 200 ? "HYPERSPEED" : pct + "%");
        }
        double wv = Math.max(0.01, Math.min(10.0, this.options.mouseWheelSensitivity().get()));
        this.wheelNorm = (wv - 0.01) / 9.99;
        if (wv != this.lastWheel) {
            this.lastWheel = wv;
            this.wheelText = String.format(Locale.ROOT, "%.2fx", wv);
        }
    }

    private void setSliderFromMouse(int idx, double mx) {
        double t = Math.max(0.0, Math.min(1.0, (mx - (this.sX + 8)) / Math.max(1.0, this.sW - 16)));
        if (idx == 0) this.options.sensitivity().set(Math.round(t * 200.0) / 200.0);
        else this.options.mouseWheelSensitivity().set(Math.max(0.01, Math.round((0.01 + t * 9.99) * 100.0) / 100.0));
        refreshSliders(); this.dirty = true;
    }

    private void saveIfDirty() { if (this.dirty) { this.options.save(); this.dirty = false; } }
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, PolyUI.GREEN);
        g.text(this.font, "Mouse Settings", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        this.btnVanilla.draw(g, this.font, mx, my, true, dt);
        this.btnDone.draw(g, this.font, mx, my, true, dt);

        PolyUI.drawCard(g, this.panelX, this.bodyY, this.panelW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        drawSlider(g, 0, this.s0Y, "Sensitivity", this.sensText, this.sensNorm, PolyUI.GREEN, mx, my, dt);
        drawSlider(g, 1, this.s1Y, "Scroll Sensitivity", this.wheelText, this.wheelNorm, PolyUI.SKY, mx, my, dt);

        float sp = Math.min(1.0f, dt * 15.0f);
        for (ToggleRow t : this.toggles) {
            boolean on = t.get.get(), hov = hit(mx, my, t.x, t.y, t.w, t.h);
            t.knob += ((on ? 1.0f : 0.0f) - t.knob) * sp;
            t.hov += ((hov ? 1.0f : 0.0f) - t.hov) * sp;
            PolyUI.drawCard(g, t.x, t.y, t.w, t.h, 6,
                    PolyUI.lerpColor(on ? PolyUI.withAlpha(t.col, 0x22) : PolyUI.CARD_BG, PolyUI.CARD_HOVER, t.hov * 0.7f),
                    PolyUI.lerpColor(on ? PolyUI.withAlpha(t.col, 0x70) : PolyUI.BORDER, on ? t.col : PolyUI.BORDER_HOVER, t.hov), PolyUI.SHEEN, false);
            int sx = t.x + t.w - 30, sy = t.y + (t.h - 12) / 2;
            PolyUI.roundedFill(g, sx, sy, 24, 12, 6, PolyUI.lerpColor(PolyUI.INPUT_BG, t.col, t.knob));
            PolyUI.roundedOutline(g, sx, sy, 24, 12, 6, on ? t.col : PolyUI.BORDER_HOVER);
            PolyUI.roundedFill(g, sx + 2 + Math.round(t.knob * 12.0f), sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
            g.text(this.font, this.font.plainSubstrByWidth(t.label, sx - t.x - 12), t.x + 8, t.y + (t.h - 8) / 2, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
        }

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.centeredText(this.font, "Changes auto-save", this.width / 2, this.dockY + 15, PolyUI.TEXT_DIM);
        super.extractRenderState(g, mx, my, d);
    }

    private void drawSlider(GuiGraphicsExtractor g, int idx, int y, String label, String val, double norm, int col, int mx, int my, float dt) {
        boolean hov = this.dragIdx == idx || hit(mx, my, this.sX, y, this.sW, this.sH);
        this.sHov[idx] += ((hov ? 1.0f : 0.0f) - this.sHov[idx]) * Math.min(1.0f, dt * 14.0f);
        PolyUI.drawCard(g, this.sX, y, this.sW, this.sH, 6,
                PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.sHov[idx] * 0.65f),
                PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(col, 0x90), this.sHov[idx]), PolyUI.SHEEN, false);
        g.text(this.font, label, this.sX + 8, y + 6, PolyUI.TEXT_PRIMARY, true);
        g.text(this.font, val, this.sX + this.sW - this.font.width(val) - 8, y + 6, col, false);
        int tx = this.sX + 8, tw = this.sW - 16, ty = y + 21;
        PolyUI.roundedFill(g, tx, ty, tw, 5, 2, PolyUI.INPUT_BG);
        int fw = norm <= 0.001 ? 0 : Math.max(4, (int) Math.round(tw * norm));
        if (fw > 0) PolyUI.roundedFill(g, tx, ty, fw, 5, 2, col);
        PolyUI.roundedFill(g, Math.max(tx, Math.min(tx + tw - 8, tx + fw - 4)), ty - 2, 8, 9, 4, PolyUI.TEXT_PRIMARY);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        double mx = e.x(), my = e.y();
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnVanilla.hit(mx, my)) { saveIfDirty(); this.minecraft.gui.setScreen(new MouseSettingsScreen(this, this.options)); return true; }
        if (hit(mx, my, this.sX, this.s0Y, this.sW, this.sH)) { this.dragIdx = 0; setSliderFromMouse(0, mx); return true; }
        if (hit(mx, my, this.sX, this.s1Y, this.sW, this.sH)) { this.dragIdx = 1; setSliderFromMouse(1, mx); return true; }
        for (ToggleRow t : this.toggles) {
            if (hit(mx, my, t.x, t.y, t.w, t.h)) { t.set.set(!t.get.get()); this.dirty = true; saveIfDirty(); return true; }
        }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (this.dragIdx >= 0 && e.button() == 0) { setSliderFromMouse(this.dragIdx, e.x()); return true; }
        return super.mouseDragged(e, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (this.dragIdx >= 0) { this.dragIdx = -1; saveIfDirty(); return true; }
        return super.mouseReleased(e);
    }

    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { saveIfDirty(); this.minecraft.gui.setScreen(this.parent); }

    @FunctionalInterface private interface BoolGet { boolean get(); }
    @FunctionalInterface private interface BoolSet { void set(boolean v); }
    private static final class ToggleRow {
        final int x, y, w, h, col; final String label; final BoolGet get; final BoolSet set; float knob, hov = 0.0f;
        ToggleRow(int x, int y, int w, int h, String lbl, int col, BoolGet g, BoolSet s) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.label = lbl; this.col = col; this.get = g; this.set = s;
            this.knob = g.get() ? 1.0f : 0.0f;
        }
    }
}
