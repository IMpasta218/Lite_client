package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LiteAccessibilityScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38, SL_H = 26, TG_H = 22, GAP = 5;

    private final Screen parent;
    private final Options options;
    private final List<SlItem> sliders = new ArrayList<>();
    private final List<TgItem> toggles = new ArrayList<>();
    private SlItem dragging = null;
    private double scrollOffset = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;
    private boolean dirty = false;
    private float narHov = 0.0f;
    private int panelX, panelW, headerY, bodyY, bodyH, dockY, dockW, dockX, narX, narY, narW;
    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);

    public LiteAccessibilityScreen(Screen parent, Options options) {
        super(Component.literal("Accessibility"));
        this.parent = parent; this.options = options;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(28, this.width / 26));
        this.panelW = Math.min(540, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.bodyY = this.headerY + HEADER_H + 8;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(100, this.dockY - 8 - this.bodyY);
        this.dockW = Math.min(this.panelW, 180); this.dockX = (this.width - this.dockW) / 2;
        this.btnDone.x = this.panelX + this.panelW - 64; this.btnDone.y = this.headerY + 8; this.btnDone.w = 54; this.btnDone.h = 22;
        this.btnVanilla.x = this.btnDone.x - 62; this.btnVanilla.y = this.headerY + 8; this.btnVanilla.w = 56; this.btnVanilla.h = 22;

        this.sliders.clear(); this.toggles.clear();
        int ix = this.panelX + 10, iw = this.panelW - 24, y = this.bodyY + 10;
        boolean two = iw >= 300;
        int cw = two ? (iw - GAP) / 2 : iw, x1 = ix, x2 = two ? ix + cw + GAP : ix;

        this.narX = ix; this.narY = y; this.narW = iw; y += 26;
        addSl(x1, y, cw, "Damage Tilt (Hurt Cam)", 0, 1, 0.01, () -> options.damageTiltStrength().get(), v -> options.damageTiltStrength().set(v), LiteAccessibilityScreen::pct, PolyUI.DANGER);
        addSl(x2, two ? y : y + SL_H + GAP, cw, "Darkness Effect", 0, 1, 0.01, () -> options.darknessEffectScale().get(), v -> options.darknessEffectScale().set(v), LiteAccessibilityScreen::pct, PolyUI.VIOLET);
        y += (two ? 1 : 2) * (SL_H + GAP);
        addSl(x1, y, cw, "Notification Time", 0.5, 10.0, 0.5, () -> options.notificationDisplayTime().get(), v -> options.notificationDisplayTime().set(v), v -> String.format(Locale.ROOT, "%.1fx", v), PolyUI.SKY);
        addSl(x2, two ? y : y + SL_H + GAP, cw, "Panorama Speed", 0, 1, 0.01, () -> options.panoramaSpeed().get(), v -> options.panoramaSpeed().set(v), LiteAccessibilityScreen::pct, PolyUI.ACCENT_HOVER);
        y += (two ? 1 : 2) * (SL_H + GAP);
        addSl(x1, y, iw, "Glint Speed", 0, 1, 0.01, () -> options.glintSpeed().get(), v -> options.glintSpeed().set(v), LiteAccessibilityScreen::pct, PolyUI.AMBER);
        y += SL_H + GAP + 4;

        String[] tl = {"Toggle Sneak", "Toggle Sprint", "High Contrast UI", "High Contrast Outline", "Hide Lightning Flash", "Chat BG Only", "Reduced Debug Info", "Narrator Hotkey"};
        int[] tc = {PolyUI.GREEN, PolyUI.GREEN, PolyUI.AMBER, PolyUI.AMBER, PolyUI.SKY, PolyUI.SKY, PolyUI.VIOLET, PolyUI.VIOLET};
        BoolGet[] tg = {() -> options.toggleCrouch().get(), () -> options.toggleSprint().get(), () -> options.highContrast().get(), () -> options.highContrastBlockOutline().get(), () -> options.hideLightningFlash().get(), () -> options.backgroundForChatOnly().get(), () -> options.reducedDebugInfo().get(), () -> options.narratorHotkey().get()};
        BoolSet[] ts = {v -> options.toggleCrouch().set(v), v -> options.toggleSprint().set(v), v -> options.highContrast().set(v), v -> options.highContrastBlockOutline().set(v), v -> options.hideLightningFlash().set(v), v -> options.backgroundForChatOnly().set(v), v -> options.reducedDebugInfo().set(v), v -> options.narratorHotkey().set(v)};
        for (int i = 0; i < tl.length; i++) {
            this.toggles.add(new TgItem(two ? (i % 2 == 0 ? x1 : x2) : x1, y + (two ? i / 2 : i) * (TG_H + GAP), cw, TG_H, tl[i], tc[i], tg[i], ts[i]));
        }
        int rows = two ? (tl.length + 1) / 2 : tl.length;
        this.maxScroll = Math.max(0.0, (y - this.bodyY) + rows * (TG_H + GAP) + 8 - this.bodyH);
        this.scrollOffset = Math.min(this.scrollOffset, this.maxScroll);
    }

    private void addSl(int x, int y, int w, String l, double mn, double mx, double st, DGet g, DSet s, DFmt f, int c) { SlItem it = new SlItem(x, y, w, SL_H, l, mn, mx, st, g, s, f, c); it.refresh(); this.sliders.add(it); }
    private static String pct(double v) { return Math.round(v * 100.0) + "%"; }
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, PolyUI.VIOLET);
        g.text(this.font, "Accessibility", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        this.btnVanilla.draw(g, this.font, mx, my, true, dt);
        this.btnDone.draw(g, this.font, mx, my, true, dt);

        PolyUI.drawCard(g, this.panelX, this.bodyY, this.panelW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        int so = (int) this.scrollOffset;
        g.enableScissor(this.panelX + 2, this.bodyY + 2, this.panelX + this.panelW - 2, this.bodyY + this.bodyH - 2);

        int ny = this.narY - so;
        if (ny + 22 >= this.bodyY && ny <= this.bodyY + this.bodyH) {
            NarratorStatus ns = this.options.narrator().get();
            String nl = ns.getName().getString();
            boolean nh = my >= this.bodyY && my < this.bodyY + this.bodyH && hit(mx, my, this.narX, ny, this.narW, 22);
            this.narHov += ((nh ? 1.0f : 0.0f) - this.narHov) * Math.min(1.0f, dt * 14.0f);
            PolyUI.drawCard(g, this.narX, ny, this.narW, 22, 6, PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.narHov), PolyUI.lerpColor(PolyUI.BORDER, PolyUI.VIOLET, this.narHov), PolyUI.SHEEN, false);
            g.text(this.font, "Narrator", this.narX + 8, ny + 7, PolyUI.TEXT_PRIMARY, true);
            int pw = this.font.width(nl) + 12;
            PolyUI.drawPill(g, this.font, this.narX + this.narW - pw - 6, ny + 3, 16, nl, PolyUI.VIOLET, PolyUI.withAlpha(PolyUI.VIOLET, 0x20), PolyUI.withAlpha(PolyUI.VIOLET, 0x70));
        }

        for (SlItem s : this.sliders) {
            int sy = s.y - so; if (sy > this.bodyY + this.bodyH || sy + s.h < this.bodyY) continue;
            boolean hov = this.dragging == s || (my >= this.bodyY && my < this.bodyY + this.bodyH && hit(mx, my, s.x, sy, s.w, s.h));
            s.hov += ((hov ? 1.0f : 0.0f) - s.hov) * Math.min(1.0f, dt * 14.0f);
            PolyUI.drawCard(g, s.x, sy, s.w, s.h, 6, PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, s.hov * 0.65f), PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(s.col, 0x85), s.hov), PolyUI.SHEEN, false);
            g.text(this.font, s.label, s.x + 8, sy + 4, PolyUI.TEXT_PRIMARY, false);
            g.text(this.font, s.txt, s.x + s.w - this.font.width(s.txt) - 8, sy + 4, s.col, false);
            int tx = s.x + 8, tw = s.w - 16, ty = sy + 17;
            PolyUI.roundedFill(g, tx, ty, tw, 4, 2, PolyUI.INPUT_BG);
            int fw = s.norm <= 0.001 ? 0 : Math.max(4, (int) Math.round(tw * s.norm));
            if (fw > 0) PolyUI.roundedFill(g, tx, ty, fw, 4, 2, s.col);
            PolyUI.roundedFill(g, Math.max(tx, Math.min(tx + tw - 6, tx + fw - 3)), ty - 2, 6, 8, 3, PolyUI.TEXT_PRIMARY);
        }

        float sp = Math.min(1.0f, dt * 15.0f);
        for (TgItem t : this.toggles) {
            int ty = t.y - so; if (ty > this.bodyY + this.bodyH || ty + t.h < this.bodyY) continue;
            boolean on = t.get.get(), hov = my >= this.bodyY && my < this.bodyY + this.bodyH && hit(mx, my, t.x, ty, t.w, t.h);
            t.knob += ((on ? 1.0f : 0.0f) - t.knob) * sp; t.hov += ((hov ? 1.0f : 0.0f) - t.hov) * sp;
            PolyUI.drawCard(g, t.x, ty, t.w, t.h, 6, PolyUI.lerpColor(on ? PolyUI.withAlpha(t.col, 0x22) : PolyUI.CARD_BG, PolyUI.CARD_HOVER, t.hov * 0.7f), PolyUI.lerpColor(on ? PolyUI.withAlpha(t.col, 0x70) : PolyUI.BORDER, on ? t.col : PolyUI.BORDER_HOVER, t.hov), PolyUI.SHEEN, false);
            int sx = t.x + t.w - 30, sy = ty + 5;
            PolyUI.roundedFill(g, sx, sy, 24, 12, 6, PolyUI.lerpColor(PolyUI.INPUT_BG, t.col, t.knob));
            PolyUI.roundedOutline(g, sx, sy, 24, 12, 6, on ? t.col : PolyUI.BORDER_HOVER);
            PolyUI.roundedFill(g, sx + 2 + Math.round(t.knob * 12.0f), sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
            g.text(this.font, this.font.plainSubstrByWidth(t.label, sx - t.x - 12), t.x + 8, ty + 7, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 6, this.bodyY + 6, this.bodyY + this.bodyH - 6, this.scrollOffset, this.maxScroll, this.bodyH + (int) this.maxScroll);
        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.centeredText(this.font, "Changes auto-save", this.width / 2, this.dockY + 15, PolyUI.TEXT_DIM);
        super.extractRenderState(g, mx, my, d);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        double mx = e.x(), my = e.y();
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnVanilla.hit(mx, my)) { saveIfDirty(); this.minecraft.gui.setScreen(new AccessibilityOptionsScreen(this, this.options)); return true; }
        if (my >= this.bodyY && my < this.bodyY + this.bodyH) {
            int so = (int) this.scrollOffset;
            if (hit(mx, my, this.narX, this.narY - so, this.narW, 22)) {
                NarratorStatus[] vals = NarratorStatus.values();
                this.options.narrator().set(vals[(this.options.narrator().get().ordinal() + 1) % vals.length]);
                this.dirty = true; saveIfDirty(); return true;
            }
            for (SlItem s : this.sliders) if (hit(mx, my, s.x, s.y - so, s.w, s.h)) { this.dragging = s; s.fromMouse(mx); this.dirty = true; return true; }
            for (TgItem t : this.toggles) if (hit(mx, my, t.x, t.y - so, t.w, t.h)) { t.set.set(!t.get.get()); this.dirty = true; saveIfDirty(); return true; }
        }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (this.dragging != null && e.button() == 0) { this.dragging.fromMouse(e.x()); this.dirty = true; return true; } return super.mouseDragged(e, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (this.dragging != null) { this.dragging = null; saveIfDirty(); return true; } return super.mouseReleased(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) { if (this.maxScroll > 0.0 && my >= this.bodyY && my < this.bodyY + this.bodyH) { this.scrollOffset = Math.max(0.0, Math.min(this.maxScroll, this.scrollOffset - sy * 24.0)); return true; } return super.mouseScrolled(mx, my, sx, sy); }
    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { saveIfDirty(); this.minecraft.gui.setScreen(this.parent); }
    @FunctionalInterface private interface DGet { double get(); } @FunctionalInterface private interface DSet { void set(double v); } @FunctionalInterface private interface DFmt { String fmt(double v); }
    @FunctionalInterface private interface BoolGet { boolean get(); } @FunctionalInterface private interface BoolSet { void set(boolean v); }
    private static final class SlItem {
        final int x, y, w, h, col; final String label; final double min, max, step; final DGet get; final DSet set; final DFmt fmt; double norm, last = Double.NaN; String txt = ""; float hov = 0.0f;
        SlItem(int x, int y, int w, int h, String l, double mn, double mx, double st, DGet g, DSet s, DFmt f, int c) { this.x = x; this.y = y; this.w = w; this.h = h; this.label = l; this.min = mn; this.max = mx; this.step = st; this.get = g; this.set = s; this.fmt = f; this.col = c; }
        void refresh() { double v = Math.max(this.min, Math.min(this.max, this.get.get())); this.norm = (v - this.min) / (this.max - this.min); if (v != this.last) { this.last = v; this.txt = this.fmt.fmt(v); } }
        void fromMouse(double mx) { double t = Math.max(0.0, Math.min(1.0, (mx - (this.x + 8)) / Math.max(1.0, this.w - 16))); this.set.set(Math.max(this.min, Math.min(this.max, Math.round((this.min + t * (this.max - this.min)) / this.step) * this.step))); refresh(); }
    }
    private static final class TgItem { final int x, y, w, h, col; final String label; final BoolGet get; final BoolSet set; float knob, hov = 0.0f; TgItem(int x, int y, int w, int h, String l, int c, BoolGet g, BoolSet s) { this.x = x; this.y = y; this.w = w; this.h = h; this.label = l; this.col = c; this.get = g; this.set = s; this.knob = g.get() ? 1.0f : 0.0f; } }
}
