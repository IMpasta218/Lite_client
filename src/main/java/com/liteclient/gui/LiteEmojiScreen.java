package com.liteclient.gui;

import com.liteclient.config.EmojiManager;
import com.liteclient.config.LiteConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class LiteEmojiScreen extends Screen {
    private static final int HEADER_H = 36, ADD_H = 40, DOCK_H = 36, ROW_H = 26, GAP = 4, STEP = ROW_H + GAP;

    private final Screen parent;
    private final List<EmojiManager.EmojiEntry> customRows = new ArrayList<>();
    private EditBox codeBox, glyphBox;
    private String draftCode = "", draftGlyph = "", status = "Use :name: in chat to replace automatically";
    private int statusCol = PolyUI.TEXT_MUTED;
    private double scroll = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;

    private int panelX, panelW, headerY, addY, listTop, listBot, dockY, dockW, dockX;
    private int codeX, codeW, glyphX, glyphW, inputY;
    private final PolyUI.Btn btnAdd = new PolyUI.Btn("+ Add", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.GHOST);

    public LiteEmojiScreen(Screen parent) {
        super(Component.literal("Custom Emojis"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(34, this.width / 22));
        this.panelW = Math.min(460, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.addY = this.headerY + HEADER_H + 8;
        this.listTop = this.addY + ADD_H + 10;
        this.dockY = this.height - DOCK_H - 10;
        this.listBot = this.dockY - 8;
        this.dockW = Math.min(this.panelW, 140); this.dockX = (this.width - this.dockW) / 2;

        int iw = this.panelW - 16, addW = 54, gap = 6;
        this.codeW = Math.max(80, (iw - addW - gap * 2) * 42 / 100);
        this.glyphW = iw - addW - gap * 2 - this.codeW;
        this.codeX = this.panelX + 8;
        this.glyphX = this.codeX + this.codeW + gap;
        this.inputY = this.addY + 9;
        this.btnAdd.x = this.glyphX + this.glyphW + gap; this.btnAdd.y = this.inputY; this.btnAdd.w = addW; this.btnAdd.h = 22;
        this.btnDone.x = this.dockX + 12; this.btnDone.y = this.dockY + 6; this.btnDone.w = this.dockW - 24; this.btnDone.h = 24;

        String pc = this.codeBox != null ? this.codeBox.getValue() : this.draftCode;
        String pg = this.glyphBox != null ? this.glyphBox.getValue() : this.draftGlyph;
        this.codeBox = makeInput(this.codeX + 8, this.inputY + 7, this.codeW - 14, 24, ":name:", pc);
        this.codeBox.setResponder(v -> this.draftCode = v == null ? "" : v);
        this.addRenderableWidget(this.codeBox);
        this.glyphBox = makeInput(this.glyphX + 8, this.inputY + 7, this.glyphW - 14, 64, "Symbol or text", pg);
        this.glyphBox.setResponder(v -> this.draftGlyph = v == null ? "" : v);
        this.addRenderableWidget(this.glyphBox);
        reload();
    }

    private EditBox makeInput(int x, int y, int w, int max, String hint, String val) {
        EditBox b = new EditBox(this.font, x, y, Math.max(20, w), 12, Component.literal(hint));
        b.setBordered(false); b.setMaxLength(max); b.setTextColor(PolyUI.TEXT_PRIMARY);
        b.setHint(Component.literal(hint)); b.setValue(val == null ? "" : val);
        return b;
    }

    private void reload() {
        this.customRows.clear();
        for (EmojiManager.EmojiEntry e : EmojiManager.getAll()) if (e.custom()) this.customRows.add(e);
        this.maxScroll = Math.max(0.0, this.customRows.size() * STEP - Math.max(0, this.listBot - this.listTop));
        this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll));
    }

    private void submit() {
        String c = this.codeBox != null ? this.codeBox.getValue() : this.draftCode;
        String g = this.glyphBox != null ? this.glyphBox.getValue() : this.draftGlyph;
        if (EmojiManager.addCustom(c, g)) {
            this.status = "Saved :" + EmojiManager.sanitizeCode(c) + ": → " + g.trim();
            this.statusCol = PolyUI.GREEN;
            this.draftCode = ""; this.draftGlyph = "";
            if (this.codeBox != null) this.codeBox.setValue("");
            if (this.glyphBox != null) this.glyphBox.setValue("");
            reload();
        } else {
            this.status = "Enter both a shortcode name and symbol/text.";
            this.statusCol = PolyUI.AMBER;
        }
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 15, PolyUI.AMBER);
        g.text(this.font, "Custom Emojis", this.panelX + 22, this.headerY + 14, PolyUI.TEXT_PRIMARY, true);
        String cnt = this.customRows.size() + " custom";
        g.text(this.font, this.font.plainSubstrByWidth(this.status, Math.max(40, this.panelW - 120)), this.panelX + this.panelW - Math.min(this.font.width(this.status), this.panelW - 120) - 10, this.headerY + 14, this.statusCol, false);

        PolyUI.drawCard(g, this.panelX, this.addY, this.panelW, ADD_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        PolyUI.drawCard(g, this.codeX, this.inputY, this.codeW, 22, 6, PolyUI.INPUT_BG, this.codeBox != null && this.codeBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawCard(g, this.glyphX, this.inputY, this.glyphW, 22, 6, PolyUI.INPUT_BG, this.glyphBox != null && this.glyphBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        this.btnAdd.draw(g, this.font, mx, my, true, dt);

        int rPad = this.maxScroll > 0 ? 8 : 0, cw = this.panelW - rPad;
        g.enableScissor(this.panelX - 2, this.listTop - 2, this.panelX + this.panelW + 2, this.listBot + 2);
        if (this.customRows.isEmpty()) {
            g.centeredText(this.font, "No custom emojis yet — add one above (" + cnt + ")", this.width / 2, this.listTop + (this.listBot - this.listTop) / 2 - 4, PolyUI.TEXT_DIM);
        } else {
            int first = Math.max(0, (int) (this.scroll / STEP));
            for (int i = first; i < this.customRows.size(); i++) {
                int ry = this.listTop + i * STEP - (int) this.scroll;
                if (ry > this.listBot) break;
                if (ry + ROW_H < this.listTop) continue;
                EmojiManager.EmojiEntry em = this.customRows.get(i);
                boolean hov = my >= this.listTop && my < this.listBot && hit(mx, my, this.panelX, ry, cw, ROW_H);
                PolyUI.drawCard(g, this.panelX, ry, cw, ROW_H, 6, hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER, PolyUI.SHEEN, false);
                String code = ":" + em.code() + ":";
                PolyUI.drawPill(g, this.font, this.panelX + 6, ry + 5, 16, code, PolyUI.AMBER, PolyUI.withAlpha(PolyUI.AMBER, 0x20), PolyUI.withAlpha(PolyUI.AMBER, 0x60));
                int dx = this.panelX + cw - 36;
                boolean dh = hov && mx >= dx;
                PolyUI.drawCard(g, dx, ry + 4, 30, 18, 5, dh ? PolyUI.DANGER : PolyUI.DANGER_BG, dh ? PolyUI.DANGER : PolyUI.DANGER_BORDER, 0, false);
                g.centeredText(this.font, "Del", dx + 15, ry + 9, dh ? PolyUI.TEXT_PRIMARY : 0xFFF3A1AA);
                int gx = this.panelX + this.font.width(code) + 26;
                g.text(this.font, this.font.plainSubstrByWidth(em.glyph(), Math.max(20, dx - gx - 8)), gx, ry + 9, PolyUI.TEXT_PRIMARY, false);
            }
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 4, this.listTop, this.listBot, this.scroll, this.maxScroll, this.customRows.size() * STEP);

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        this.btnDone.draw(g, this.font, mx, my, true, dt);
        super.extractRenderState(g, mx, my, d);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, dbl)) return true;
        if (this.codeBox != null && !hit(mx, my, this.codeX, this.inputY, this.codeW, 22)) this.codeBox.setFocused(false);
        if (this.glyphBox != null && !hit(mx, my, this.glyphX, this.inputY, this.glyphW, 22)) this.glyphBox.setFocused(false);
        if (e.button() != 0) return false;
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnAdd.hit(mx, my)) { submit(); return true; }
        int rPad = this.maxScroll > 0 ? 8 : 0, cw = this.panelW - rPad;
        if (mx >= this.panelX && mx < this.panelX + cw && my >= this.listTop && my < this.listBot) {
            int idx = (int) ((my - this.listTop + this.scroll) / STEP);
            int ly = (int) ((my - this.listTop + this.scroll) % STEP);
            if (idx >= 0 && idx < this.customRows.size() && ly <= ROW_H && mx >= this.panelX + cw - 36) {
                EmojiManager.EmojiEntry em = this.customRows.get(idx);
                EmojiManager.removeCustom(em.code());
                this.status = "Removed :" + em.code() + ":"; this.statusCol = PolyUI.TEXT_MUTED;
                reload(); return true;
            }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.maxScroll > 0.0 && my >= this.listTop && my < this.listBot) { this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll - sy * 22.0)); return true; }
        return super.mouseScrolled(mx, my, sx, sy);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if ((e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) && ((this.codeBox != null && this.codeBox.isFocused()) || (this.glyphBox != null && this.glyphBox.isFocused()))) { submit(); return true; }
        return super.keyPressed(e);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { this.minecraft.gui.setScreen(this.parent); }
}
