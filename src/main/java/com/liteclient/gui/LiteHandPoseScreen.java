package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LiteHandPoseScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38, SL_H = 26, GAP = 5;

    private final Screen parent;
    private boolean editingOffhand = false;
    private final List<SlItem> sliders = new ArrayList<>();
    private SlItem dragging = null;
    private long lastFrameNs = 0L;
    private boolean dirty = false;

    private int panelX, panelW, headerY, bodyY, bodyH, dockY, dockW, dockX;
    private int tabMainX, tabOffX, tabY, tabW, syncX, syncW, preY, preW;
    private final PolyUI.Btn btnEnabled = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnReset = new PolyUI.Btn("Reset", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn[] preBtns = {
            new PolyUI.Btn("Default", PolyUI.Btn.GHOST),
            new PolyUI.Btn("Compact PvP", PolyUI.Btn.GHOST),
            new PolyUI.Btn("1.7 Style", PolyUI.Btn.GHOST),
            new PolyUI.Btn("Far", PolyUI.Btn.GHOST)
    };

    public LiteHandPoseScreen(Screen parent) {
        super(Component.literal("Hand Pose"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(30, this.width / 24));
        this.panelW = Math.min(540, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.bodyY = this.headerY + HEADER_H + 8;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(150, this.dockY - 8 - this.bodyY);
        this.dockW = Math.min(this.panelW, 240); this.dockX = (this.width - this.dockW) / 2;

        setRect(this.btnDone, this.panelX + this.panelW - 60, this.headerY + 8, 50, 22);
        setRect(this.btnReset, this.btnDone.x - 56, this.headerY + 8, 50, 22);
        setRect(this.btnEnabled, this.btnReset.x - 68, this.headerY + 8, 62, 22);

        int iw = this.panelW - 20;
        this.tabY = this.bodyY + 10;
        this.syncW = Math.min(116, iw / 3);
        this.tabW = (iw - this.syncW - 10) / 2;
        this.tabMainX = this.panelX + 10;
        this.tabOffX = this.tabMainX + this.tabW + 5;
        this.syncX = this.tabOffX + this.tabW + 5;

        this.preY = this.tabY + 26;
        this.preW = (iw - 15) / 4;
        for (int i = 0; i < 4; i++) setRect(this.preBtns[i], this.panelX + 10 + i * (this.preW + 5), this.preY, this.preW, 20);

        buildSliders();
    }

    private void buildSliders() {
        this.sliders.clear();
        LiteConfig c = LiteConfig.get();
        int ix = this.panelX + 10, iw = this.panelW - 20, cw = (iw - GAP) / 2, x1 = ix, x2 = ix + cw + GAP;
        int y = this.preY + 28;
        boolean off = this.editingOffhand;

        addSl(x1, y, cw, "Pos X", -0.8, 0.8, 0.01, () -> off ? c.vmOffX : c.vmMainX, v -> { if (off) c.vmOffX = (float) v; else c.vmMainX = (float) v; }, LiteHandPoseScreen::fmtF, PolyUI.ACCENT);
        addSl(x2, y, cw, "Pos Y", -0.8, 0.8, 0.01, () -> off ? c.vmOffY : c.vmMainY, v -> { if (off) c.vmOffY = (float) v; else c.vmMainY = (float) v; }, LiteHandPoseScreen::fmtF, PolyUI.ACCENT);
        y += SL_H + GAP;
        addSl(x1, y, cw, "Pos Z", -0.8, 0.8, 0.01, () -> off ? c.vmOffZ : c.vmMainZ, v -> { if (off) c.vmOffZ = (float) v; else c.vmMainZ = (float) v; }, LiteHandPoseScreen::fmtF, PolyUI.SKY);
        addSl(x2, y, cw, "Scale", 0.25, 2.0, 0.01, () -> off ? c.vmOffScale : c.vmMainScale, v -> { if (off) c.vmOffScale = (float) v; else c.vmMainScale = (float) v; }, v -> String.format(Locale.ROOT, "%.2fx", v), PolyUI.GREEN);
        y += SL_H + GAP;
        addSl(x1, y, cw, "Rot X", -180, 180, 1, () -> off ? c.vmOffRotX : c.vmMainRotX, v -> { if (off) c.vmOffRotX = (float) v; else c.vmMainRotX = (float) v; }, LiteHandPoseScreen::fmtD, PolyUI.AMBER);
        addSl(x2, y, cw, "Rot Y", -180, 180, 1, () -> off ? c.vmOffRotY : c.vmMainRotY, v -> { if (off) c.vmOffRotY = (float) v; else c.vmMainRotY = (float) v; }, LiteHandPoseScreen::fmtD, PolyUI.AMBER);
        y += SL_H + GAP;
        addSl(x1, y, iw, "Rot Z", -180, 180, 1, () -> off ? c.vmOffRotZ : c.vmMainRotZ, v -> { if (off) c.vmOffRotZ = (float) v; else c.vmMainRotZ = (float) v; }, LiteHandPoseScreen::fmtD, PolyUI.VIOLET);
    }

    private void applyPreset(int idx) {
        LiteConfig c = LiteConfig.get();
        float x = 0, y = 0, z = 0, sc = 1, rx = 0, ry = 0, rz = 0;
        if (idx == 1) { x = -0.05f; y = -0.08f; z = -0.04f; sc = 0.82f; }
        else if (idx == 2) { x = -0.04f; y = -0.06f; z = -0.05f; sc = 0.90f; rx = 12f; ry = -14f; rz = 10f; }
        else if (idx == 3) { x = 0.04f; y = -0.04f; z = -0.22f; sc = 0.68f; }
        if (this.editingOffhand) { c.vmOffX = x; c.vmOffY = y; c.vmOffZ = z; c.vmOffScale = sc; c.vmOffRotX = rx; c.vmOffRotY = ry; c.vmOffRotZ = rz; }
        else { c.vmMainX = x; c.vmMainY = y; c.vmMainZ = z; c.vmMainScale = sc; c.vmMainRotX = rx; c.vmMainRotY = ry; c.vmMainRotZ = rz; }
        this.dirty = true; saveIfDirty(); buildSliders();
    }

    private void addSl(int x, int y, int w, String l, double mn, double mx, double st, DGet g, DSet s, DFmt f, int c) { SlItem it = new SlItem(x, y, w, SL_H, l, mn, mx, st, g, s, f, c); it.refresh(); this.sliders.add(it); }
    private static String fmtF(double v) { return String.format(Locale.ROOT, "%+.2f", Math.abs(v) < 0.005 ? 0.0 : v); }
    private static String fmtD(double v) { return Math.round(v) + "°"; }
    private void saveIfDirty() { if (this.dirty) { LiteConfig.save(); this.dirty = false; } }
    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, cfg.vmEnabled ? PolyUI.GREEN : PolyUI.TEXT_DIM);
        g.text(this.font, "Hand Pose", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        this.btnEnabled.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, cfg.vmEnabled ? "ON" : "OFF", this.btnEnabled.x + this.btnEnabled.w / 2, this.btnEnabled.y + 7, cfg.vmEnabled ? PolyUI.GREEN : PolyUI.TEXT_MUTED);
        this.btnReset.draw(g, this.font, mx, my, true, dt);
        this.btnDone.draw(g, this.font, mx, my, true, dt);

        PolyUI.drawCard(g, this.panelX, this.bodyY, this.panelW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);

        boolean leftMain = this.minecraft != null && this.minecraft.options.mainHand().get() == HumanoidArm.LEFT;
        String mLbl = "Main (" + (leftMain ? "L" : "R") + ")";
        String oLbl = "Offhand (" + (leftMain ? "R" : "L") + ")";
        drawTab(g, this.tabMainX, this.tabY, this.tabW, 20, mLbl, !this.editingOffhand, PolyUI.ACCENT, mx, my);
        drawTab(g, this.tabOffX, this.tabY, this.tabW, 20, oLbl, this.editingOffhand, PolyUI.SKY, mx, my);
        drawTab(g, this.syncX, this.tabY, this.syncW, 20, cfg.vmSync ? "Mirror: ON" : "Mirror: OFF", cfg.vmSync, PolyUI.GREEN, mx, my);

        for (PolyUI.Btn b : this.preBtns) b.draw(g, this.font, mx, my, true, dt);

        for (SlItem s : this.sliders) {
            boolean hov = this.dragging == s || hit(mx, my, s.x, s.y, s.w, s.h);
            s.hov += ((hov ? 1.0f : 0.0f) - s.hov) * Math.min(1.0f, dt * 14.0f);
            PolyUI.drawCard(g, s.x, s.y, s.w, s.h, 6, PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, s.hov * 0.65f), PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(s.col, 0x85), s.hov), PolyUI.SHEEN, false);
            g.text(this.font, s.label, s.x + 8, s.y + 4, PolyUI.TEXT_PRIMARY, false);
            g.text(this.font, s.txt, s.x + s.w - this.font.width(s.txt) - 8, s.y + 4, s.col, false);
            int tx = s.x + 8, tw = s.w - 16, ty = s.y + 17;
            PolyUI.roundedFill(g, tx, ty, tw, 4, 2, PolyUI.INPUT_BG);
            int fw = s.norm <= 0.001 ? 0 : Math.max(4, (int) Math.round(tw * s.norm));
            if (fw > 0) PolyUI.roundedFill(g, tx, ty, fw, 4, 2, s.col);
            PolyUI.roundedFill(g, Math.max(tx, Math.min(tx + tw - 6, tx + fw - 3)), ty - 2, 6, 8, 3, PolyUI.TEXT_PRIMARY);
        }

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.centeredText(this.font, "Auto-adapts for Left & Right Main Hand", this.width / 2, this.dockY + 15, PolyUI.TEXT_DIM);
        super.extractRenderState(g, mx, my, d);
    }

    private void drawTab(GuiGraphicsExtractor g, int x, int y, int w, int h, String lbl, boolean act, int col, int mx, int my) {
        boolean hov = hit(mx, my, x, y, w, h);
        PolyUI.drawCard(g, x, y, w, h, 5, act ? PolyUI.withAlpha(col, 0x2A) : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), act ? col : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), 0, false);
        g.centeredText(this.font, this.font.plainSubstrByWidth(lbl, w - 8), x + w / 2, y + 6, act ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        double mx = e.x(), my = e.y();
        LiteConfig cfg = LiteConfig.get();
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnEnabled.hit(mx, my)) { cfg.vmEnabled = !cfg.vmEnabled; LiteConfig.save(); return true; }
        if (this.btnReset.hit(mx, my)) { applyPreset(0); return true; }
        if (hit(mx, my, this.tabMainX, this.tabY, this.tabW, 20)) { this.editingOffhand = false; buildSliders(); return true; }
        if (hit(mx, my, this.tabOffX, this.tabY, this.tabW, 20)) { this.editingOffhand = true; buildSliders(); return true; }
        if (hit(mx, my, this.syncX, this.tabY, this.syncW, 20)) { cfg.vmSync = !cfg.vmSync; LiteConfig.save(); return true; }
        for (int i = 0; i < 4; i++) if (this.preBtns[i].hit(mx, my)) { applyPreset(i); return true; }
        for (SlItem s : this.sliders) if (hit(mx, my, s.x, s.y, s.w, s.h)) { this.dragging = s; s.fromMouse(mx); this.dirty = true; return true; }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (this.dragging != null && e.button() == 0) { this.dragging.fromMouse(e.x()); this.dirty = true; return true; } return super.mouseDragged(e, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (this.dragging != null) { this.dragging = null; saveIfDirty(); return true; } return super.mouseReleased(e); }
    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { saveIfDirty(); this.minecraft.gui.setScreen(this.parent); }
    @FunctionalInterface private interface DGet { double get(); } @FunctionalInterface private interface DSet { void set(double v); } @FunctionalInterface private interface DFmt { String fmt(double v); }
    private static final class SlItem {
        final int x, y, w, h, col; final String label; final double min, max, step; final DGet get; final DSet set; final DFmt fmt; double norm, last = Double.NaN; String txt = ""; float hov = 0.0f;
        SlItem(int x, int y, int w, int h, String l, double mn, double mx, double st, DGet g, DSet s, DFmt f, int c) { this.x = x; this.y = y; this.w = w; this.h = h; this.label = l; this.min = mn; this.max = mx; this.step = st; this.get = g; this.set = s; this.fmt = f; this.col = c; }
        void refresh() { double v = Math.max(this.min, Math.min(this.max, this.get.get())); this.norm = (v - this.min) / (this.max - this.min); if (v != this.last) { this.last = v; this.txt = this.fmt.fmt(v); } }
        void fromMouse(double mx) { double t = Math.max(0.0, Math.min(1.0, (mx - (this.x + 8)) / Math.max(1.0, this.w - 16))); this.set.set(Math.max(this.min, Math.min(this.max, Math.round((this.min + t * (this.max - this.min)) / this.step) * this.step))); refresh(); }
    }
}
