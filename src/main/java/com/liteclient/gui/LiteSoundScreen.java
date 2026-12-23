package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class LiteSoundScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38, SLIDER_H = 30, GAP = 6;
    private static final SoundSource[] CHANNELS = {
            SoundSource.MUSIC, SoundSource.RECORDS, SoundSource.WEATHER, SoundSource.BLOCKS, SoundSource.HOSTILE,
            SoundSource.NEUTRAL, SoundSource.PLAYERS, SoundSource.AMBIENT, SoundSource.VOICE, SoundSource.UI
    };

    private final Screen parent;
    private final Options options;
    private final List<ChannelSlider> sliders = new ArrayList<>();
    private ChannelSlider dragging = null;
    private double lastMaster = 1.0, scrollOffset = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;
    private boolean dirty = false;

    private int panelX, panelW, headerY, bodyY, bodyH, dockY, dockW, dockX;
    private final PolyUI.Btn btnMute = new PolyUI.Btn("Mute", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);

    public LiteSoundScreen(Screen parent, Options options) {
        super(Component.literal("Sound & Music"));
        this.parent = parent; this.options = options;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(30, this.width / 24));
        this.panelW = Math.min(540, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.bodyY = this.headerY + HEADER_H + 8;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(80, this.dockY - 8 - this.bodyY);
        this.dockW = Math.min(this.panelW, 180); this.dockX = (this.width - this.dockW) / 2;

        setRect(this.btnDone, this.panelX + this.panelW - 64, this.headerY + 8, 54, 22);
        setRect(this.btnVanilla, this.btnDone.x - 62, this.headerY + 8, 56, 22);
        setRect(this.btnMute, this.btnVanilla.x - 58, this.headerY + 8, 52, 22);

        this.sliders.clear();
        int ix = this.panelX + 10, iw = this.panelW - 20, y = this.bodyY + 10;
        ChannelSlider master = new ChannelSlider(ix, y, iw, 34, SoundSource.MASTER, "Master Volume", PolyUI.ACCENT);
        master.refresh(this.options);
        if (master.value > 0.01) this.lastMaster = master.value;
        this.sliders.add(master);
        y += 42;

        boolean twoCol = iw >= 280;
        int colW = twoCol ? (iw - GAP) / 2 : iw;
        for (int i = 0; i < CHANNELS.length; i++) {
            SoundSource src = CHANNELS[i];
            int sx = ix + (twoCol ? (i % 2) * (colW + GAP) : 0);
            int sy = y + (twoCol ? (i / 2) : i) * (SLIDER_H + GAP);
            ChannelSlider s = new ChannelSlider(sx, sy, colW, SLIDER_H, src, labelFor(src), colorFor(src));
            s.refresh(this.options); this.sliders.add(s);
        }
        int rows = twoCol ? (CHANNELS.length + 1) / 2 : CHANNELS.length;
        this.maxScroll = Math.max(0.0, (y - this.bodyY) + rows * (SLIDER_H + GAP) + 6 - this.bodyH);
        this.scrollOffset = Math.min(this.scrollOffset, this.maxScroll);
    }

    private static String labelFor(SoundSource s) {
        return switch (s) {
            case MASTER -> "Master Volume"; case MUSIC -> "Music"; case RECORDS -> "Jukebox / Note Blocks";
            case WEATHER -> "Weather"; case BLOCKS -> "Blocks"; case HOSTILE -> "Hostile Creatures";
            case NEUTRAL -> "Friendly Creatures"; case PLAYERS -> "Players";
            case AMBIENT -> "Ambient / Environment"; case VOICE -> "Voice / Speech"; case UI -> "UI Sounds";
        };
    }

    private static int colorFor(SoundSource s) {
        return switch (s) {
            case MASTER -> PolyUI.ACCENT; case MUSIC, RECORDS -> PolyUI.VIOLET;
            case WEATHER, AMBIENT -> PolyUI.SKY; case BLOCKS, PLAYERS -> PolyUI.GREEN;
            case HOSTILE -> PolyUI.DANGER; case NEUTRAL -> PolyUI.AMBER; default -> PolyUI.ACCENT_HOVER;
        };
    }

    private void saveIfDirty() { if (this.dirty) { this.options.save(); this.dirty = false; } }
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, PolyUI.SKY);
        g.text(this.font, "Sound & Music", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        this.btnMute.draw(g, this.font, mx, my, true, dt);
        this.btnVanilla.draw(g, this.font, mx, my, true, dt);
        this.btnDone.draw(g, this.font, mx, my, true, dt);

        PolyUI.drawCard(g, this.panelX, this.bodyY, this.panelW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        int so = (int) this.scrollOffset;
        g.enableScissor(this.panelX + 2, this.bodyY + 2, this.panelX + this.panelW - 2, this.bodyY + this.bodyH - 2);
        for (int i = 0; i < this.sliders.size(); i++) {
            ChannelSlider s = this.sliders.get(i);
            int sy = s.y - so;
            if (sy > this.bodyY + this.bodyH || sy + s.h < this.bodyY) continue;
            boolean hov = this.dragging == s || (my >= this.bodyY && my < this.bodyY + this.bodyH && hit(mx, my, s.x, sy, s.w, s.h));
            s.hover += ((hov ? 1.0f : 0.0f) - s.hover) * Math.min(1.0f, dt * 14.0f);
            PolyUI.drawCard(g, s.x, sy, s.w, s.h, 6, PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, s.hover * 0.65f),
                    PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(s.color, 0x90), s.hover), PolyUI.SHEEN, i == 0);
            g.text(this.font, s.label, s.x + 8, sy + (i == 0 ? 7 : 5), PolyUI.TEXT_PRIMARY, i == 0);
            g.text(this.font, s.cachedText, s.x + s.w - this.font.width(s.cachedText) - 8, sy + (i == 0 ? 7 : 5), s.value <= 0.001 ? PolyUI.TEXT_DIM : s.color, false);
            int tx = s.x + 8, tw = s.w - 16, ty = sy + (i == 0 ? 22 : 19), th = i == 0 ? 6 : 5;
            PolyUI.roundedFill(g, tx, ty, tw, th, 2, PolyUI.INPUT_BG);
            int fw = s.value <= 0.001 ? 0 : Math.max(4, (int) Math.round(tw * s.value));
            if (fw > 0) PolyUI.roundedFill(g, tx, ty, fw, th, 2, s.color);
            PolyUI.roundedFill(g, Math.max(tx, Math.min(tx + tw - 8, tx + fw - 4)), ty - 2, 8, th + 4, 4, PolyUI.TEXT_PRIMARY);
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 6, this.bodyY + 6, this.bodyY + this.bodyH - 6, this.scrollOffset, this.maxScroll, this.bodyH + (int) this.maxScroll);

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.centeredText(this.font, "Changes auto-save", this.width / 2, this.dockY + 15, PolyUI.TEXT_DIM);
        super.extractRenderState(g, mx, my, d);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        double mx = e.x(), my = e.y();
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnVanilla.hit(mx, my)) { saveIfDirty(); this.minecraft.gui.setScreen(new SoundOptionsScreen(this, this.options)); return true; }
        if (this.btnMute.hit(mx, my) && !this.sliders.isEmpty()) {
            ChannelSlider m = this.sliders.get(0);
            if (m.value > 0.001) { this.lastMaster = m.value; m.apply(this.options, 0.0); }
            else m.apply(this.options, this.lastMaster > 0.05 ? this.lastMaster : 1.0);
            this.dirty = true; saveIfDirty(); return true;
        }
        if (my >= this.bodyY && my < this.bodyY + this.bodyH) {
            int so = (int) this.scrollOffset;
            for (ChannelSlider s : this.sliders) {
                if (hit(mx, my, s.x, s.y - so, s.w, s.h)) {
                    this.dragging = s; s.setFromMouse(this.options, mx);
                    if (s.source == SoundSource.MASTER && s.value > 0.01) this.lastMaster = s.value;
                    this.dirty = true; return true;
                }
            }
        }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (this.dragging != null && e.button() == 0) {
            this.dragging.setFromMouse(this.options, e.x());
            if (this.dragging.source == SoundSource.MASTER && this.dragging.value > 0.01) this.lastMaster = this.dragging.value;
            this.dirty = true; return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (this.dragging != null) { this.dragging = null; saveIfDirty(); return true; }
        return super.mouseReleased(e);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.maxScroll > 0.0 && my >= this.bodyY && my < this.bodyY + this.bodyH) {
            this.scrollOffset = Math.max(0.0, Math.min(this.maxScroll, this.scrollOffset - sy * 24.0)); return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { saveIfDirty(); this.minecraft.gui.setScreen(this.parent); }

    private static final class ChannelSlider {
        final int x, y, w, h, color; final SoundSource source; final String label;
        double value = 1.0; int lastPct = -1; String cachedText = "100%"; float hover = 0.0f;
        ChannelSlider(int x, int y, int w, int h, SoundSource src, String lbl, int col) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.source = src; this.label = lbl; this.color = col;
        }
        void refresh(Options o) {
            this.value = Math.max(0.0, Math.min(1.0, o.getSoundSourceOptionInstance(this.source).get()));
            int pct = (int) Math.round(this.value * 100.0);
            if (pct != this.lastPct) { this.lastPct = pct; this.cachedText = pct == 0 ? "OFF" : pct + "%"; }
        }
        void apply(Options o, double v) { o.getSoundSourceOptionInstance(this.source).set(Math.max(0.0, Math.min(1.0, Math.round(v * 100.0) / 100.0))); refresh(o); }
        void setFromMouse(Options o, double mx) { apply(o, (mx - (this.x + 8)) / Math.max(1.0, this.w - 16)); }
    }
}
