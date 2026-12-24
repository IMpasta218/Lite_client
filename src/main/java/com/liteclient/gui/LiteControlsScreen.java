package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LiteControlsScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38, ROW_H = 30, GAP = 4, STEP = ROW_H + GAP;

    private final Screen parent;
    private final Options options;
    private final List<BindRow> all = new ArrayList<>();
    private final List<BindRow> filtered = new ArrayList<>();

    private EditBox searchBox;
    private String query = "", countLabel = "0";
    private BindRow listening = null;
    private double scrollOffset = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;
    private boolean dirty = false;

    private int panelX, panelW, headerY, searchX, searchY, searchW, listTop, listBottom, dockY, dockW, dockX;
    private final PolyUI.Btn btnResetAll = new PolyUI.Btn("Reset All", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);

    public LiteControlsScreen(Screen parent, Options options) {
        super(Component.literal("Controls & Keys"));
        this.parent = parent; this.options = options;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(28, this.width / 26));
        this.panelW = Math.min(560, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.searchY = this.headerY + HEADER_H + 8;
        this.listTop = this.searchY + 30;
        this.dockY = this.height - DOCK_H - 10;
        this.listBottom = this.dockY - 8;
        this.dockW = Math.min(this.panelW, 240); this.dockX = (this.width - this.dockW) / 2;

        this.btnDone.x = this.panelX + this.panelW - 64; this.btnDone.y = this.headerY + 8; this.btnDone.w = 54; this.btnDone.h = 22;
        this.btnVanilla.x = this.btnDone.x - 62; this.btnVanilla.y = this.headerY + 8; this.btnVanilla.w = 56; this.btnVanilla.h = 22;
        this.btnResetAll.x = this.btnVanilla.x - 68; this.btnResetAll.y = this.headerY + 8; this.btnResetAll.w = 62; this.btnResetAll.h = 22;

        this.searchX = this.panelX; this.searchW = this.panelW;
        String prev = this.searchBox != null ? this.searchBox.getValue() : this.query;
        this.searchBox = new EditBox(this.font, this.searchX + 20, this.searchY + 7, Math.max(40, this.searchW - 28), 12, Component.literal("Search"));
        this.searchBox.setBordered(false); this.searchBox.setMaxLength(48);
        this.searchBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.searchBox.setHint(Component.literal("Search keybinds or category..."));
        this.searchBox.setValue(prev);
        this.searchBox.setResponder(v -> { this.query = v == null ? "" : v.trim().toLowerCase(Locale.ROOT); applyFilter(); });
        this.addRenderableWidget(this.searchBox);
        if (this.all.isEmpty()) loadBinds();
        refreshConflicts(); applyFilter();
    }

    private void loadBinds() {
        this.all.clear();
        for (KeyMapping km : this.options.keyMappings) {
            String name = Component.translatable(km.getName()).getString();
            String cat = km.getCategory().label().getString();
            BindRow row = new BindRow(km, name, cat, (name + " " + cat).toLowerCase(Locale.ROOT));
            row.refreshText(); this.all.add(row);
        }
    }

    private void refreshConflicts() {
        for (int i = 0; i < this.all.size(); i++) {
            BindRow a = this.all.get(i);
            a.refreshText();
            a.conflict = false;
        }
        for (int i = 0; i < this.all.size(); i++) {
            BindRow a = this.all.get(i);
            if (a.km.isUnbound()) continue;
            for (int j = i + 1; j < this.all.size(); j++) {
                BindRow b = this.all.get(j);
                if (!b.km.isUnbound() && a.km.same(b.km)) { a.conflict = true; b.conflict = true; }
            }
        }
    }

    private void applyFilter() {
        this.filtered.clear();
        for (BindRow r : this.all) if (this.query.isEmpty() || r.haystack.contains(this.query) || r.keyLower.contains(this.query)) this.filtered.add(r);
        this.countLabel = String.valueOf(this.filtered.size());
        int viewH = Math.max(0, this.listBottom - this.listTop);
        int contentH = this.filtered.isEmpty() ? 0 : this.filtered.size() * STEP - GAP;
        this.maxScroll = Math.max(0.0, contentH - viewH);
        this.scrollOffset = Math.max(0.0, Math.min(this.maxScroll, this.scrollOffset));
    }

    private void saveIfDirty() { if (this.dirty) { KeyMapping.resetMapping(); this.options.save(); this.dirty = false; } }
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
        g.text(this.font, "Controls & Keys", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        int bx = this.panelX + 22 + this.font.width("Controls & Keys") + 6;
        if (bx + 28 < this.btnResetAll.x - 6) {
            PolyUI.drawPill(g, this.font, bx, this.headerY + 11, 16, this.countLabel, PolyUI.GREEN, PolyUI.withAlpha(PolyUI.GREEN, 0x22), PolyUI.withAlpha(PolyUI.GREEN, 0x60));
        }
        this.btnResetAll.draw(g, this.font, mx, my, true, dt);
        this.btnVanilla.draw(g, this.font, mx, my, true, dt);
        this.btnDone.draw(g, this.font, mx, my, true, dt);

        boolean sf = this.searchBox != null && this.searchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, 22, 6, PolyUI.INPUT_BG, sf ? PolyUI.GREEN : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 7, sf ? PolyUI.GREEN : PolyUI.TEXT_DIM);

        int rPad = this.maxScroll > 0.0 ? 8 : 0, cardW = Math.max(80, this.panelW - rPad);
        g.enableScissor(this.panelX - 2, this.listTop - 2, this.panelX + this.panelW + 2, this.listBottom + 2);
        int first = Math.max(0, (int) (this.scrollOffset / STEP));
        for (int i = first; i < this.filtered.size(); i++) {
            int ry = this.listTop + i * STEP - (int) this.scrollOffset;
            if (ry > this.listBottom) break;
            if (ry + ROW_H < this.listTop) continue;
            BindRow r = this.filtered.get(i);
            boolean isL = this.listening == r;
            boolean hov = my >= this.listTop && my < this.listBottom && hit(mx, my, this.panelX, ry, cardW, ROW_H);
            int bg = isL ? PolyUI.CARD_SELECTED : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG);
            int bd = isL ? PolyUI.ACCENT : (r.conflict ? PolyUI.withAlpha(PolyUI.DANGER, 0x90) : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER));
            PolyUI.drawCard(g, this.panelX, ry, cardW, ROW_H, 6, bg, bd, isL ? PolyUI.SHEEN_BRIGHT : PolyUI.SHEEN, false);

            int right = this.panelX + cardW - 6;
            boolean mod = !r.km.isDefault();
            if (mod) {
                int rx = right - 38;
                PolyUI.drawCard(g, rx, ry + 6, 38, 18, 5, PolyUI.CARD_BG, PolyUI.BORDER_HOVER, 0, false);
                g.centeredText(this.font, "Reset", rx + 19, ry + 11, PolyUI.TEXT_MUTED);
                right = rx - 5;
            }
            String kTxt = isL ? "> Press key <" : r.keyText;
            int kw = Math.max(54, Math.min(100, this.font.width(kTxt) + 14));
            int kx = right - kw;
            int kc = isL ? PolyUI.ACCENT_HOVER : (r.conflict ? PolyUI.DANGER : (r.km.isUnbound() ? PolyUI.TEXT_DIM : PolyUI.GREEN));
            PolyUI.drawCard(g, kx, ry + 6, kw, 18, 5, PolyUI.withAlpha(kc, isL ? 0x35 : 0x1E), PolyUI.withAlpha(kc, 0x80), 0, false);
            g.centeredText(this.font, this.font.plainSubstrByWidth(kTxt, kw - 6), kx + kw / 2, ry + 11, kc);

            int catMax = Math.max(40, kx - (this.panelX + 10) - 8);
            g.text(this.font, this.font.plainSubstrByWidth(r.name, catMax), this.panelX + 10, ry + 6, PolyUI.TEXT_PRIMARY, false);
            g.text(this.font, this.font.plainSubstrByWidth(r.cat + (r.conflict ? " • Conflict" : ""), catMax), this.panelX + 10, ry + 17, r.conflict ? PolyUI.DANGER : PolyUI.TEXT_DIM, false);
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 4, this.listTop, this.listBottom, this.scrollOffset, this.maxScroll, this.filtered.size() * STEP - GAP);

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.centeredText(this.font, this.listening != null ? "ESC = unbind • Click key to cancel" : "Click a key badge to rebind", this.width / 2, this.dockY + 15, this.listening != null ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM);
        super.extractRenderState(g, mx, my, d);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (this.listening != null) { this.listening = null; return true; }
        if (super.mouseClicked(e, dbl)) return true;
        if (this.searchBox != null && !hit(mx, my, this.searchX, this.searchY, this.searchW, 22)) this.searchBox.setFocused(false);
        if (e.button() != 0) return false;
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnVanilla.hit(mx, my)) { saveIfDirty(); this.minecraft.gui.setScreen(new ControlsScreen(this, this.options)); return true; }
        if (this.btnResetAll.hit(mx, my)) {
            for (BindRow r : this.all) r.km.setKey(r.km.getDefaultKey());
            this.dirty = true; refreshConflicts(); applyFilter(); saveIfDirty(); return true;
        }
        int rPad = this.maxScroll > 0.0 ? 8 : 0, cardW = Math.max(80, this.panelW - rPad);
        if (mx >= this.panelX && mx < this.panelX + cardW && my >= this.listTop && my < this.listBottom) {
            int idx = (int) ((my - this.listTop + this.scrollOffset) / STEP);
            int ly = (int) ((my - this.listTop + this.scrollOffset) % STEP);
            if (idx >= 0 && idx < this.filtered.size() && ly <= ROW_H) {
                BindRow r = this.filtered.get(idx);
                if (!r.km.isDefault() && mx >= this.panelX + cardW - 44 && mx < this.panelX + cardW - 6) {
                    r.km.setKey(r.km.getDefaultKey()); this.dirty = true; refreshConflicts(); saveIfDirty(); return true;
                }
                this.listening = r; return true;
            }
        }
        return false;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (this.listening != null) {
            this.listening.km.setKey(e.key() == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(e));
            this.listening = null; this.dirty = true; refreshConflicts(); saveIfDirty(); return true;
        }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.maxScroll > 0.0 && my >= this.listTop && my < this.listBottom) { this.scrollOffset = Math.max(0.0, Math.min(this.maxScroll, this.scrollOffset - sy * 26.0)); return true; }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public void onClose() { this.listening = null; saveIfDirty(); this.minecraft.gui.setScreen(this.parent); }

    private static final class BindRow {
        final KeyMapping km; final String name, cat, haystack; String keyText = "", keyLower = ""; boolean conflict = false;
        BindRow(KeyMapping km, String n, String c, String h) { this.km = km; this.name = n; this.cat = c; this.haystack = h; }
        void refreshText() { this.keyText = this.km.getTranslatedKeyMessage().getString(); this.keyLower = this.keyText.toLowerCase(Locale.ROOT); }
    }
}
