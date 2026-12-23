package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LiteHudRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class HudEditorScreen extends Screen {
    private final Screen parent;
    private final Map<String, LiteHudRenderer.BoxBounds> boxes = new LinkedHashMap<>();
    private String draggingId = null;
    private int dragX = 0, dragY = 0;

    public HudEditorScreen(Screen parent) { super(Component.literal("HUD Editor")); this.parent = parent; }

    @Override
    protected void init() {
        int cx = this.width / 2, y = this.height - 28;
        this.addRenderableWidget(new FlatButton(cx - 124, y, 118, 20, Component.literal("Reset Positions"), 0xFFFBBF24, b -> LiteConfig.get().resetHudPositions()));
        this.addRenderableWidget(new FlatButton(cx + 6, y, 118, 20, Component.literal("Done"), 0xFF34D399, b -> this.onClose()));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, 0x66000000);
        g.centeredText(this.font, "DRAG ANY HUD ELEMENT TO MOVE IT", this.width / 2, 10, 0xFF38BDF8);
        this.boxes.clear();
        LiteConfig cfg = LiteConfig.get();
        for (LiteHudRenderer.HudModuleInfo m : LiteHudRenderer.MODULES) {
            LiteConfig.HudWidgetConfig w = cfg.widget(m.id());
            if (w.enabled) this.boxes.put(m.id(), LiteHudRenderer.renderEditorPreview(g, this.minecraft, m.id(), w.x, w.y, m.id().equals(this.draggingId)));
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        int mx = (int) event.x(), my = (int) event.y();
        List<LiteHudRenderer.HudModuleInfo> mods = LiteHudRenderer.MODULES;
        for (int i = mods.size() - 1; i >= 0; i--) {
            String id = mods.get(i).id();
            LiteHudRenderer.BoxBounds b = this.boxes.get(id);
            if (b != null && mx >= b.x() && mx <= b.x() + b.width() && my >= b.y() && my <= b.y() + b.height()) {
                this.draggingId = id; this.dragX = mx - b.x(); this.dragY = my - b.y(); return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.draggingId != null) {
            LiteConfig.HudWidgetConfig w = LiteConfig.get().widget(this.draggingId);
            LiteHudRenderer.BoxBounds b = this.boxes.get(this.draggingId);
            int bw = b != null ? b.width() : 60, bh = b != null ? b.height() : 16;
            w.x = Math.max(0, Math.min(this.width - bw, (int) event.x() - this.dragX));
            w.y = Math.max(0, Math.min(this.height - bh, (int) event.y() - this.dragY));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.draggingId != null) { this.draggingId = null; LiteConfig.save(); return true; }
        return super.mouseReleased(event);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { LiteConfig.save(); this.minecraft.gui.setScreen(this.parent); }
}
