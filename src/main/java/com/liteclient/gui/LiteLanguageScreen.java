package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class LiteLanguageScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38;

    private final Screen parent;
    private final Options options;
    private final LanguageManager manager;
    private final List<LangItem> all = new ArrayList<>();
    private final List<LangItem> filtered = new ArrayList<>();

    private EditBox searchBox;
    private String query = "", activeCode = "", countLabel = "0", posLabel = "0 / 0";
    private int selectedIdx = 0;
    private float animPos = 0.0f, leftHov = 0.0f, rightHov = 0.0f;
    private boolean draggingBar = false;
    private long lastFrameNs = 0L;

    private int panelX, panelW, headerY, bodyY, bodyH, dockY, dockW, dockX;
    private int searchX, searchY, searchW, searchH = 24;
    private int stageX, stageY, stageW, stageH, cardW, cardH, cardSpacing;
    private int arrowLX, arrowRX, arrowY, arrowS = 28;
    private int barX, barY, barW, barH = 6;

    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnCancel = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnApply = new PolyUI.Btn("Apply", PolyUI.Btn.PRIMARY);

    public LiteLanguageScreen(Screen parent, Options options, LanguageManager manager) {
        super(Component.literal("Language"));
        this.parent = parent; this.options = options; this.manager = manager;
        String cur = manager.getSelected();
        this.activeCode = cur == null ? "en_us" : cur;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(34, this.width / 22));
        this.panelW = Math.min(500, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.bodyY = this.headerY + HEADER_H + 8;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(130, this.dockY - 8 - this.bodyY);
        this.dockW = Math.min(this.panelW, 240); this.dockX = (this.width - this.dockW) / 2;

        this.btnVanilla.x = this.panelX + this.panelW - 64; this.btnVanilla.y = this.headerY + 8; this.btnVanilla.w = 54; this.btnVanilla.h = 22;

        this.searchW = Math.min(280, this.panelW - 36);
        this.searchX = (this.width - this.searchW) / 2;
        this.searchY = this.bodyY + 14;

        String prev = this.searchBox != null ? this.searchBox.getValue() : this.query;
        this.searchBox = new EditBox(this.font, this.searchX + 20, this.searchY + 8, Math.max(36, this.searchW - 28), 12, Component.literal("Search"));
        this.searchBox.setBordered(false); this.searchBox.setMaxLength(40);
        this.searchBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.searchBox.setHint(Component.literal("Search language here..."));
        this.searchBox.setValue(prev);
        this.searchBox.setResponder(v -> { this.query = v == null ? "" : v.trim().toLowerCase(Locale.ROOT); applyFilter(false); });
        this.addRenderableWidget(this.searchBox);

        this.cardW = Math.max(130, Math.min(200, this.panelW - 110));
        this.cardH = 66;
        this.cardSpacing = this.cardW + 18;
        this.stageX = this.panelX + 42;
        this.stageW = this.panelW - 84;
        this.stageH = this.cardH + 16;
        this.stageY = this.searchY + this.searchH + Math.max(10, (this.bodyY + this.bodyH - (this.searchY + this.searchH) - this.stageH - 36) / 2);

        this.arrowY = this.stageY + (this.stageH - this.arrowS) / 2;
        this.arrowLX = this.panelX + 10;
        this.arrowRX = this.panelX + this.panelW - 10 - this.arrowS;

        this.barW = Math.min(260, this.panelW - 60);
        this.barX = (this.width - this.barW) / 2;
        this.barY = this.stageY + this.stageH + 12;

        int bw = (this.dockW - 26) / 2;
        this.btnCancel.x = this.dockX + 10; this.btnCancel.y = this.dockY + 7; this.btnCancel.w = bw; this.btnCancel.h = 24;
        this.btnApply.x = this.btnCancel.x + bw + 6; this.btnApply.y = this.dockY + 7; this.btnApply.w = bw; this.btnApply.h = 24;

        if (this.all.isEmpty()) {
            for (Map.Entry<String, LanguageInfo> e : this.manager.getLanguages().entrySet()) {
                String code = e.getKey(); LanguageInfo info = e.getValue();
                String name = info.name(), region = info.region();
                String meta = region + " • " + code + (info.bidirectional() ? " • RTL" : "");
                this.all.add(new LangItem(code, name, meta, (name + " " + region + " " + code).toLowerCase(Locale.ROOT)));
            }
        }
        applyFilter(true);
    }

    private void applyFilter(boolean snapToActive) {
        this.filtered.clear();
        for (LangItem l : this.all) if (this.query.isEmpty() || l.haystack.contains(this.query)) this.filtered.add(l);
        this.countLabel = String.valueOf(this.filtered.size());
        this.selectedIdx = 0;
        if (snapToActive) {
            for (int i = 0; i < this.filtered.size(); i++) {
                if (this.filtered.get(i).code.equals(this.activeCode)) { this.selectedIdx = i; break; }
            }
            this.animPos = this.selectedIdx;
        } else if (this.animPos >= this.filtered.size()) {
            this.animPos = Math.max(0, this.filtered.size() - 1);
        }
        updatePosLabel();
    }

    private void step(int delta) {
        if (this.filtered.isEmpty()) return;
        this.selectedIdx = Math.max(0, Math.min(this.filtered.size() - 1, this.selectedIdx + delta));
        updatePosLabel();
    }

    private void scrubFromMouse(double mx) {
        if (this.filtered.size() <= 1) return;
        double t = Math.max(0.0, Math.min(1.0, (mx - this.barX) / Math.max(1.0, this.barW)));
        int idx = (int) Math.round(t * (this.filtered.size() - 1));
        if (idx != this.selectedIdx) { this.selectedIdx = idx; updatePosLabel(); }
    }

    private void updatePosLabel() {
        this.posLabel = this.filtered.isEmpty() ? "0 / 0" : (this.selectedIdx + 1) + " / " + this.filtered.size();
    }

    private void applySelected() {
        if (this.filtered.isEmpty()) return;
        String code = this.filtered.get(this.selectedIdx).code;
        if (code.equals(this.activeCode)) { onClose(); return; }
        this.manager.setSelected(code);
        this.activeCode = code;
        this.options.save();
        this.minecraft.reloadResourcePacks();
        this.minecraft.gui.setScreen(this.parent);
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float d) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1e9f);
        this.lastFrameNs = now;

        this.animPos += (this.selectedIdx - this.animPos) * Math.min(1.0f, dt * 11.0f);
        if (Math.abs(this.selectedIdx - this.animPos) < 0.002f) this.animPos = this.selectedIdx;

        LiteConfig cfg = LiteConfig.get();
        if (cfg.lowSpecMode) g.fill(0, 0, this.width, this.height, PolyUI.BG_BASE);
        else PolyUI.drawBackdrop(g, this.width, this.height);

        PolyUI.drawCard(g, this.panelX, this.headerY, this.panelW, HEADER_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, PolyUI.SKY);
        g.text(this.font, "Language", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        PolyUI.drawPill(g, this.font, this.panelX + 22 + this.font.width("Language") + 8, this.headerY + 11, 16, this.countLabel, PolyUI.SKY, PolyUI.withAlpha(PolyUI.SKY, 0x22), PolyUI.withAlpha(PolyUI.SKY, 0x60));
        this.btnVanilla.draw(g, this.font, mx, my, true, dt);

        PolyUI.drawCard(g, this.panelX, this.bodyY, this.panelW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);

        // Centered Search pill
        boolean sf = this.searchBox != null && this.searchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, this.searchH, 8, PolyUI.INPUT_BG, sf ? PolyUI.SKY : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 8, sf ? PolyUI.SKY : PolyUI.TEXT_DIM);

        // Arrow buttons
        boolean canL = this.selectedIdx > 0, canR = this.selectedIdx < this.filtered.size() - 1;
        this.leftHov += (((canL && hit(mx, my, this.arrowLX, this.arrowY, this.arrowS, this.arrowS)) ? 1.0f : 0.0f) - this.leftHov) * Math.min(1.0f, dt * 14.0f);
        this.rightHov += (((canR && hit(mx, my, this.arrowRX, this.arrowY, this.arrowS, this.arrowS)) ? 1.0f : 0.0f) - this.rightHov) * Math.min(1.0f, dt * 14.0f);

        PolyUI.drawCard(g, this.arrowLX, this.arrowY, this.arrowS, this.arrowS, 8,
                canL ? PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.leftHov) : 0xFF0E121D,
                canL ? PolyUI.lerpColor(PolyUI.BORDER, PolyUI.SKY, this.leftHov) : 0xFF1A2030, PolyUI.SHEEN, false);
        drawArrowLeft(g, this.arrowLX + this.arrowS / 2, this.arrowY + this.arrowS / 2, canL ? PolyUI.lerpColor(PolyUI.TEXT_MUTED, PolyUI.TEXT_PRIMARY, this.leftHov) : PolyUI.TEXT_DIM);

        PolyUI.drawCard(g, this.arrowRX, this.arrowY, this.arrowS, this.arrowS, 8,
                canR ? PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.rightHov) : 0xFF0E121D,
                canR ? PolyUI.lerpColor(PolyUI.BORDER, PolyUI.SKY, this.rightHov) : 0xFF1A2030, PolyUI.SHEEN, false);
        drawArrowRight(g, this.arrowRX + this.arrowS / 2, this.arrowY + this.arrowS / 2, canR ? PolyUI.lerpColor(PolyUI.TEXT_MUTED, PolyUI.TEXT_PRIMARY, this.rightHov) : PolyUI.TEXT_DIM);

        // Animated horizontal carousel stage
        int centerX = this.width / 2, baseY = this.stageY + (this.stageH - this.cardH) / 2;
        g.enableScissor(this.stageX, this.stageY - 2, this.stageX + this.stageW, this.stageY + this.stageH + 2);
        if (this.filtered.isEmpty()) {
            g.centeredText(this.font, "No languages found", centerX, baseY + this.cardH / 2 - 4, PolyUI.TEXT_MUTED);
        } else {
            int mid = Math.round(this.animPos);
            int start = Math.max(0, mid - 2), end = Math.min(this.filtered.size() - 1, mid + 2);
            for (int i = start; i <= end; i++) {
                float dist = i - this.animPos;
                float abs = Math.abs(dist);
                float focus = Math.max(0.0f, 1.0f - Math.min(1.0f, abs));
                int cx = centerX + Math.round(dist * this.cardSpacing);
                int cw = Math.round(this.cardW - abs * 14.0f);
                int ch = Math.round(this.cardH - abs * 10.0f);
                int x = cx - cw / 2, y = baseY + (this.cardH - ch) / 2;
                if (x + cw < this.stageX || x > this.stageX + this.stageW) continue;

                LangItem l = this.filtered.get(i);
                boolean act = l.code.equals(this.activeCode);
                int alpha = Math.max(60, Math.min(255, Math.round(255.0f * (1.0f - abs * 0.42f))));
                int bg = PolyUI.withAlpha(PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_SELECTED, focus), alpha);
                int bd = PolyUI.withAlpha(act ? PolyUI.GREEN : PolyUI.lerpColor(PolyUI.BORDER, PolyUI.SKY, focus), alpha);
                PolyUI.drawCard(g, x, y, cw, ch, 8, bg, bd, focus > 0.5f ? PolyUI.SHEEN_BRIGHT : PolyUI.SHEEN, focus > 0.6f && !cfg.lowSpecMode);

                if (act && focus > 0.2f) {
                    int pw = this.font.width("Active") + 12;
                    PolyUI.drawPill(g, this.font, cx - pw / 2, y + 6, 13, "Active", PolyUI.GREEN, PolyUI.withAlpha(PolyUI.GREEN, 0x26), PolyUI.withAlpha(PolyUI.GREEN, 0x76));
                }
                int nameY = act && focus > 0.2f ? y + ch / 2 - 2 : y + ch / 2 - 10;
                g.centeredText(this.font, this.font.plainSubstrByWidth(l.name, Math.max(40, cw - 16)), cx, nameY, PolyUI.withAlpha(PolyUI.TEXT_PRIMARY, alpha));
                g.centeredText(this.font, this.font.plainSubstrByWidth(l.meta, Math.max(40, cw - 16)), cx, nameY + 14, PolyUI.withAlpha(PolyUI.TEXT_MUTED, alpha));
            }
        }
        g.disableScissor();

        // Draggable horizontal scrubber bar + position label
        PolyUI.roundedFill(g, this.barX, this.barY, this.barW, this.barH, 3, PolyUI.INPUT_BG);
        if (this.filtered.size() > 1) {
            float t = this.animPos / (this.filtered.size() - 1);
            int fillW = Math.max(6, Math.round(this.barW * t));
            PolyUI.roundedFill(g, this.barX, this.barY, fillW, this.barH, 3, PolyUI.SKY);
            int kx = Math.max(this.barX, Math.min(this.barX + this.barW - 10, this.barX + Math.round((this.barW - 10) * t)));
            PolyUI.roundedFill(g, kx, this.barY - 2, 10, this.barH + 4, 5, PolyUI.TEXT_PRIMARY);
        }
        g.centeredText(this.font, this.posLabel, centerX, this.barY + 12, PolyUI.TEXT_DIM);

        // Bottom dock
        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        this.btnCancel.draw(g, this.font, mx, my, true, dt);
        this.btnApply.enabled = !this.filtered.isEmpty() && !this.filtered.get(this.selectedIdx).code.equals(this.activeCode);
        this.btnApply.draw(g, this.font, mx, my, true, dt);
        super.extractRenderState(g, mx, my, d);
    }

    private static void drawArrowLeft(GuiGraphicsExtractor g, int cx, int cy, int c) {
        g.fill(cx - 3, cy, cx - 2, cy + 1, c); g.fill(cx - 2, cy - 1, cx - 1, cy + 2, c);
        g.fill(cx - 1, cy - 2, cx, cy + 3, c); g.fill(cx, cy - 3, cx + 1, cy + 4, c);
    }
    private static void drawArrowRight(GuiGraphicsExtractor g, int cx, int cy, int c) {
        g.fill(cx + 2, cy, cx + 3, cy + 1, c); g.fill(cx + 1, cy - 1, cx + 2, cy + 2, c);
        g.fill(cx, cy - 2, cx + 1, cy + 3, c); g.fill(cx - 1, cy - 3, cx, cy + 4, c);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, dbl)) return true;
        if (this.searchBox != null && !hit(mx, my, this.searchX, this.searchY, this.searchW, this.searchH)) this.searchBox.setFocused(false);
        if (e.button() != 0) return false;
        if (this.btnCancel.hit(mx, my)) { onClose(); return true; }
        if (this.btnApply.enabled && this.btnApply.hit(mx, my)) { applySelected(); return true; }
        if (this.btnVanilla.hit(mx, my)) { this.minecraft.gui.setScreen(new LanguageSelectScreen(this, this.options, this.manager)); return true; }
        if (hit(mx, my, this.arrowLX, this.arrowY, this.arrowS, this.arrowS)) { step(-1); return true; }
        if (hit(mx, my, this.arrowRX, this.arrowY, this.arrowS, this.arrowS)) { step(1); return true; }
        if (hit(mx, my, this.barX - 4, this.barY - 5, this.barW + 8, this.barH + 10)) { this.draggingBar = true; scrubFromMouse(mx); return true; }
        if (hit(mx, my, this.stageX, this.stageY, this.stageW, this.stageH)) {
            int centerX = this.width / 2;
            if (mx < centerX - this.cardW / 2) { step(-1); return true; }
            if (mx > centerX + this.cardW / 2) { step(1); return true; }
            if (dbl) { applySelected(); return true; }
        }
        return false;
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (this.draggingBar && e.button() == 0) { scrubFromMouse(e.x()); return true; }
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (this.draggingBar) { this.draggingBar = false; return true; } return super.mouseReleased(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!this.filtered.isEmpty() && my >= this.bodyY && my < this.bodyY + this.bodyH) { step(sy > 0 ? -1 : 1); return true; }
        return super.mouseScrolled(mx, my, sx, sy);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (k == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) { applySelected(); return true; }
        boolean typing = this.searchBox != null && this.searchBox.isFocused();
        if (!typing) {
            if (k == GLFW.GLFW_KEY_LEFT) { step(-1); return true; }
            if (k == GLFW.GLFW_KEY_RIGHT) { step(1); return true; }
        }
        return super.keyPressed(e);
    }
    @Override public void onClose() { this.minecraft.gui.setScreen(this.parent); }
    private record LangItem(String code, String name, String meta, String haystack) {}
}
