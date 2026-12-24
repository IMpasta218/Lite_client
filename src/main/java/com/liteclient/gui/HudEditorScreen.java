package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LiteHudRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class HudEditorScreen extends Screen {
    private static final int SNAP_DIST = 6;
    private final Screen parent;
    private final Map<String, LiteHudRenderer.BoxBounds> boxes = new LinkedHashMap<>();
    private String draggingId = null;
    private int dragX = 0, dragY = 0;
    private long lastFrameNs = 0L;

    private final PolyUI.Btn btnReset = new PolyUI.Btn("Reset Layout", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD Layout Editor"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2, y = this.height - 32;
        this.btnReset.x = cx - 110; this.btnReset.y = y; this.btnReset.w = 104; this.btnReset.h = 24;
        this.btnDone.x = cx + 6; this.btnDone.y = y; this.btnDone.w = 104; this.btnDone.h = 24;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1e9f);
        this.lastFrameNs = now;

        g.fill(0, 0, this.width, this.height, 0x66000000);

        String h1 = "DRAG TO MOVE • SCROLL WHEEL OVER ANY HUD TO RESIZE (0.5x - 2.0x)";
        int hw = this.font.width(h1) + 24;
        PolyUI.drawCard(g, (this.width - hw) / 2, 8, hw, 20, 6, PolyUI.withAlpha(PolyUI.BG_BASE, 0xD4), PolyUI.withAlpha(PolyUI.ACCENT, 0x90), PolyUI.SHEEN, true);
        g.centeredText(this.font, h1, this.width / 2, 14, PolyUI.ACCENT_HOVER);

        this.boxes.clear();
        LiteConfig cfg = LiteConfig.get();
        for (LiteHudRenderer.HudModuleInfo m : LiteHudRenderer.MODULES) {
            LiteConfig.HudWidgetConfig w = cfg.widget(m.id());
            if (w.enabled) {
                boolean active = m.id().equals(this.draggingId);
                LiteHudRenderer.BoxBounds b = LiteHudRenderer.renderEditorPreview(g, this.minecraft, m.id(), w.x, w.y, active);
                this.boxes.put(m.id(), b);

                float sc = w.scale <= 0.1f ? 1.0f : w.scale;
                int bw = (int) (b.width() * sc), bh = (int) (b.height() * sc);
                boolean hovered = mouseX >= b.x() && mouseX <= b.x() + bw && mouseY >= b.y() && mouseY <= b.y() + bh;
                if (active || hovered) {
                    String scTxt = Math.round(sc * 100f) + "%";
                    int pw = this.font.width(scTxt) + 8;
                    PolyUI.drawPill(g, this.font, b.x() + Math.max(0, bw - pw), Math.max(0, b.y() - 14), 13, scTxt, PolyUI.TEXT_PRIMARY, PolyUI.withAlpha(PolyUI.ACCENT, 0xD0), PolyUI.ACCENT_HOVER);
                }
            }
        }

        this.btnReset.draw(g, this.font, mouseX, mouseY, true, dt);
        this.btnDone.draw(g, this.font, mouseX, mouseY, true, dt);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();

        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnReset.hit(mx, my)) { LiteConfig.get().resetHudPositions(); return true; }

        List<LiteHudRenderer.HudModuleInfo> mods = LiteHudRenderer.MODULES;
        LiteConfig cfg = LiteConfig.get();
        for (int i = mods.size() - 1; i >= 0; i--) {
            String id = mods.get(i).id();
            LiteHudRenderer.BoxBounds b = this.boxes.get(id);
            if (b != null) {
                float sc = cfg.widget(id).scale;
                if (sc <= 0.1f) sc = 1.0f;
                int bw = (int) (b.width() * sc), bh = (int) (b.height() * sc);
                if (mx >= b.x() && mx <= b.x() + bw && my >= b.y() && my <= b.y() + bh) {
                    this.draggingId = id;
                    this.dragX = (int) mx - b.x();
                    this.dragY = (int) my - b.y();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.draggingId != null && event.button() == 0) {
            LiteConfig.HudWidgetConfig w = LiteConfig.get().widget(this.draggingId);
            LiteHudRenderer.BoxBounds b = this.boxes.get(this.draggingId);
            float sc = w.scale <= 0.1f ? 1.0f : w.scale;
            int bw = (int) ((b != null ? b.width() : 60) * sc);
            int bh = (int) ((b != null ? b.height() : 16) * sc);
            int nx = (int) event.x() - this.dragX;
            int ny = (int) event.y() - this.dragY;

            LiteConfig cfg = LiteConfig.get();
            for (LiteHudRenderer.HudModuleInfo m : LiteHudRenderer.MODULES) {
                if (m.id().equals(this.draggingId)) continue;
                LiteConfig.HudWidgetConfig otherW = cfg.widget(m.id());
                if (!otherW.enabled) continue;
                LiteHudRenderer.BoxBounds otherB = this.boxes.get(m.id());
                if (otherB == null) continue;
                float osc = otherW.scale <= 0.1f ? 1.0f : otherW.scale;
                int obw = (int) (otherB.width() * osc), obh = (int) (otherB.height() * osc);

                if (Math.abs(nx - otherB.x()) <= SNAP_DIST) nx = otherB.x();
                else if (Math.abs(nx + bw - (otherB.x() + obw)) <= SNAP_DIST) nx = otherB.x() + obw - bw;
                else if (Math.abs(nx - (otherB.x() + obw)) <= SNAP_DIST) nx = otherB.x() + obw;
                else if (Math.abs(nx + bw - otherB.x()) <= SNAP_DIST) nx = otherB.x() - bw;

                if (Math.abs(ny - otherB.y()) <= SNAP_DIST) ny = otherB.y();
                else if (Math.abs(ny + bh - (otherB.y() + obh)) <= SNAP_DIST) ny = otherB.y() + obh - bh;
                else if (Math.abs(ny - (otherB.y() + obh)) <= SNAP_DIST) ny = otherB.y() + obh;
                else if (Math.abs(ny + bh - otherB.y()) <= SNAP_DIST) ny = otherB.y() - bh;
            }

            w.x = Math.max(0, Math.min(this.width - bw, nx));
            w.y = Math.max(0, Math.min(this.height - bh, ny));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.draggingId != null) { this.draggingId = null; LiteConfig.save(); return true; }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        LiteConfig cfg = LiteConfig.get();
        List<LiteHudRenderer.HudModuleInfo> mods = LiteHudRenderer.MODULES;
        for (int i = mods.size() - 1; i >= 0; i--) {
            String id = mods.get(i).id();
            LiteHudRenderer.BoxBounds b = this.boxes.get(id);
            if (b != null) {
                LiteConfig.HudWidgetConfig w = cfg.widget(id);
                float sc = w.scale <= 0.1f ? 1.0f : w.scale;
                int bw = (int) (b.width() * sc), bh = (int) (b.height() * sc);
                if (mouseX >= b.x() && mouseX <= b.x() + bw && mouseY >= b.y() && mouseY <= b.y() + bh) {
                    float next = (float) (Math.round((sc + (scrollY > 0 ? 0.05f : -0.05f)) * 20.0) / 20.0);
                    w.scale = Math.max(0.50f, Math.min(2.00f, next));
                    LiteConfig.save();
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { LiteConfig.save(); this.minecraft.gui.setScreen(this.parent); }
}
