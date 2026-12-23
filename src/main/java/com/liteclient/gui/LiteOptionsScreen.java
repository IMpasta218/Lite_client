package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.MouseSettingsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class LiteOptionsScreen extends Screen {
    public static boolean bypassRedirect = false;

    private static final int HEADER_H = 38;
    private static final int DOCK_H = 38;
    private static final int SLIDER_H = 30;
    private static final int SLIDER_GAP = 5;
    private static final int TOGGLE_H = 22;
    private static final int CAT_H = 22;
    private static final int CAT_GAP = 4;

    private final Screen parent;
    private final Options options;
    private final List<SliderItem> sliders = new ArrayList<>();
    private final List<ToggleItem> toggles = new ArrayList<>();
    private final List<CatItem> categories = new ArrayList<>();

    private SliderItem dragging = null;
    private long lastFrameNs = 0L;
    private boolean dirty = false;

    private int panelX, panelW, headerY, bodyY, bodyH, dockY, dockW, dockX;
    private int leftX, leftW, rightX, rightW;
    private boolean twoCol;
    private int guiScaleX, guiScaleY, guiScaleW, guiScaleH = 22;
    private float guiScaleHover = 0.0f;
    private String guiScaleLabel = "GUI Scale: Auto";

    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);

    public LiteOptionsScreen(Screen parent, Options options) {
        super(Component.literal("Options"));
        this.parent = parent;
        this.options = options != null ? options : Minecraft.getInstance().options;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(28, this.width / 26));
        this.panelW = Math.min(580, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10;
        this.bodyY = this.headerY + HEADER_H + 8;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(140, this.dockY - 8 - this.bodyY);
        this.twoCol = this.panelW >= 420;

        if (this.twoCol) {
            this.leftW = (int) ((this.panelW - 10) * 0.58f);
            this.rightW = this.panelW - 10 - this.leftW;
            this.leftX = this.panelX;
            this.rightX = this.panelX + this.leftW + 10;
        } else {
            this.leftX = this.panelX; this.leftW = this.panelW;
            this.rightX = this.panelX; this.rightW = this.panelW;
        }

        // Header buttons
        setRect(this.btnDone, this.panelX + this.panelW - 64, this.headerY + 8, 54, 22);
        setRect(this.btnVanilla, this.btnDone.x - 64, this.headerY + 8, 58, 22);

        this.dockW = Math.min(this.panelW, 180);
        this.dockX = (this.width - this.dockW) / 2;

        buildSliders();
        buildToggles();
        buildCategories();
        updateGuiScaleLabel();
    }

    private void buildSliders() {
        this.sliders.clear();
        int ix = this.leftX + 10, iw = this.leftW - 20;
        int y = this.bodyY + 22;

        addSlider(ix, y, iw, "FOV", 30, 110, 1,
                () -> this.options.fov().get(),
                v -> this.options.fov().set((int) v),
                v -> ((int) v) + "°", PolyUI.ACCENT);
        y += SLIDER_H + SLIDER_GAP;

        addSlider(ix, y, iw, "Render Distance", 2, 32, 1,
                () -> this.options.renderDistance().get(),
                v -> this.options.renderDistance().set((int) v),
                v -> ((int) v) + " chunks", PolyUI.SKY);
        y += SLIDER_H + SLIDER_GAP;

        addSlider(ix, y, iw, "Sim Distance", 5, 32, 1,
                () -> this.options.simulationDistance().get(),
                v -> this.options.simulationDistance().set((int) v),
                v -> ((int) v) + " chunks", PolyUI.SKY);
        y += SLIDER_H + SLIDER_GAP;

        addSlider(ix, y, iw, "Max FPS", 10, 260, 10,
                () -> this.options.framerateLimit().get(),
                v -> this.options.framerateLimit().set((int) v),
                v -> ((int) v) >= 260 ? "Unlimited" : ((int) v) + " fps", PolyUI.GREEN);
        y += SLIDER_H + SLIDER_GAP;

        addSlider(ix, y, iw, "Brightness", 0.0, 1.0, 0.01,
                () -> this.options.gamma().get(),
                v -> this.options.gamma().set(v),
                v -> Math.round(v * 100.0) + "%", PolyUI.AMBER);
        y += SLIDER_H + SLIDER_GAP;

        addSlider(ix, y, iw, "Master Volume", 0.0, 1.0, 0.01,
                () -> this.options.getSoundSourceOptionInstance(SoundSource.MASTER).get(),
                v -> this.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(v),
                v -> Math.round(v * 100.0) + "%", PolyUI.VIOLET);
    }

    private void addSlider(int x, int y, int w, String label, double min, double max, double step,
                           DblGet get, DblSet set, DblFmt fmt, int color) {
        SliderItem s = new SliderItem(x, y, w, SLIDER_H, label, min, max, step, get, set, fmt, color);
        s.refresh();
        this.sliders.add(s);
    }

    private void buildToggles() {
        this.toggles.clear();
        int ix = this.leftX + 10, iw = this.leftW - 20;
        int half = (iw - 6) / 2;
        int y = this.bodyY + 22 + 6 * (SLIDER_H + SLIDER_GAP) + 2;

        this.toggles.add(new ToggleItem(ix, y, half, TOGGLE_H, "Fullscreen", PolyUI.ACCENT_HOVER,
                () -> this.options.fullscreen().get(), v -> { this.options.fullscreen().set(v); this.dirty = true; }));
        this.toggles.add(new ToggleItem(ix + half + 6, y, iw - half - 6, TOGGLE_H, "View Bobbing", PolyUI.SKY,
                () -> this.options.bobView().get(), v -> { this.options.bobView().set(v); this.dirty = true; }));
        y += TOGGLE_H + 5;
        this.toggles.add(new ToggleItem(ix, y, half, TOGGLE_H, "Auto Jump", PolyUI.AMBER,
                () -> this.options.autoJump().get(), v -> { this.options.autoJump().set(v); this.dirty = true; }));
        this.toggles.add(new ToggleItem(ix + half + 6, y, iw - half - 6, TOGGLE_H, "Entity Shadows", PolyUI.GREEN,
                () -> this.options.entityShadows().get(), v -> { this.options.entityShadows().set(v); this.dirty = true; }));

        this.guiScaleX = ix;
        this.guiScaleY = y + TOGGLE_H + 5;
        this.guiScaleW = iw;
    }

    private void buildCategories() {
        this.categories.clear();
        if (!this.twoCol) return;
        int ix = this.rightX + 8, iw = this.rightW - 16, y = this.bodyY + 22;

        addCat(ix, y, iw, "Video Settings", PolyUI.ACCENT_HOVER, () -> new VideoSettingsScreen(this, this.minecraft, this.options)); y += CAT_H + CAT_GAP;
        addCat(ix, y, iw, "Sound & Music", PolyUI.SKY, () -> new LiteSoundScreen(this, this.options)); y += CAT_H + CAT_GAP;
        addCat(ix, y, iw, "Controls & Keys", PolyUI.GREEN, () -> new ControlsScreen(this, this.options)); y += CAT_H + CAT_GAP;
        addCat(ix, y, iw, "Mouse Settings", PolyUI.GREEN, () -> new LiteMouseScreen(this, this.options)); y += CAT_H + CAT_GAP;
        addCat(ix, y, iw, "Resource Packs", PolyUI.AMBER, () -> new PackSelectionScreen(
                this.minecraft.getResourcePackRepository(),
                repo -> { this.options.updateResourcePacks(repo); this.minecraft.gui.setScreen(this); },
                this.minecraft.getResourcePackDirectory(),
                Component.translatable("resourcePack.title"))); y += CAT_H + CAT_GAP;
        addCat(ix, y, iw, "Skin & Cape", PolyUI.VIOLET, () -> new LiteSkinScreen(this, this.options)); y += CAT_H + CAT_GAP;
        addCat(ix, y, iw, "Language", PolyUI.SKY, () -> new LanguageSelectScreen(this, this.options, this.minecraft.getLanguageManager())); y += CAT_H + CAT_GAP;
        addCat(ix, y, iw, "Chat Settings", PolyUI.AMBER, () -> new ChatOptionsScreen(this, this.options)); y += CAT_H + CAT_GAP;
        addCat(ix, y, iw, "Accessibility", PolyUI.VIOLET, () -> new AccessibilityOptionsScreen(this, this.options));
    }

    private void addCat(int x, int y, int w, String label, int color, ScreenSupplier supplier) {
        this.categories.add(new CatItem(x, y, w, CAT_H, label, color, supplier));
    }

    private void updateGuiScaleLabel() {
        int gs = this.options.guiScale().get();
        this.guiScaleLabel = gs == 0 ? "GUI Scale: Auto (Click to cycle)" : "GUI Scale: " + gs + "x (Click to cycle)";
    }

    private void saveIfDirty() {
        if (this.dirty) {
            this.options.save();
            this.dirty = false;
        }
    }

    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1_000_000_000.0f);
        this.lastFrameNs = now;

        LiteConfig cfg = LiteConfig.get();
        if (cfg.lowSpecMode) g.fill(0, 0, this.width, this.height, PolyUI.BG_BASE);
        else PolyUI.drawBackdrop(g, this.width, this.height);

        // Header bar
        PolyUI.drawCard(g, this.panelX, this.headerY, this.panelW, HEADER_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + (HEADER_H - 5) / 2, PolyUI.ACCENT);
        String title = "Options";
        g.text(this.font, title, this.panelX + 22, this.headerY + (HEADER_H - 8) / 2, PolyUI.TEXT_PRIMARY, true);
        int px = this.panelX + 22 + this.font.width(title) + 8;
        if (px + 66 < this.btnVanilla.x - 8) {
            PolyUI.drawPill(g, this.font, px, this.headerY + (HEADER_H - 16) / 2, 16, "Quick Hub", PolyUI.ACCENT_HOVER, PolyUI.ACCENT_SOFT, PolyUI.withAlpha(PolyUI.ACCENT, 0x60));
        }
        this.btnVanilla.draw(g, this.font, mouseX, mouseY, true, dt);
        this.btnDone.draw(g, this.font, mouseX, mouseY, true, dt);

        // Left panel: Quick sliders & toggles
        PolyUI.drawCard(g, this.leftX, this.bodyY, this.leftW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.text(this.font, "Quick Controls", this.leftX + 10, this.bodyY + 8, PolyUI.TEXT_MUTED, true);

        for (int i = 0; i < this.sliders.size(); i++) drawSlider(g, this.sliders.get(i), mouseX, mouseY, dt);
        for (int i = 0; i < this.toggles.size(); i++) drawToggle(g, this.toggles.get(i), mouseX, mouseY, dt);

        // GUI Scale cycle pill
        if (this.guiScaleY + this.guiScaleH <= this.bodyY + this.bodyH - 4) {
            boolean gh = hit(mouseX, mouseY, this.guiScaleX, this.guiScaleY, this.guiScaleW, this.guiScaleH);
            this.guiScaleHover += ((gh ? 1.0f : 0.0f) - this.guiScaleHover) * Math.min(1.0f, dt * 14.0f);
            PolyUI.drawCard(g, this.guiScaleX, this.guiScaleY, this.guiScaleW, this.guiScaleH, 6,
                    PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.guiScaleHover),
                    PolyUI.lerpColor(PolyUI.BORDER, PolyUI.ACCENT, this.guiScaleHover), PolyUI.SHEEN, false);
            g.centeredText(this.font, this.font.plainSubstrByWidth(this.guiScaleLabel, this.guiScaleW - 14),
                    this.guiScaleX + this.guiScaleW / 2, this.guiScaleY + (this.guiScaleH - 8) / 2, PolyUI.TEXT_PRIMARY);
        }

        // Right panel: Sub-menus
        if (this.twoCol) {
            PolyUI.drawCard(g, this.rightX, this.bodyY, this.rightW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
            g.text(this.font, "Categories", this.rightX + 10, this.bodyY + 8, PolyUI.TEXT_MUTED, true);
            for (int i = 0; i < this.categories.size(); i++) {
                CatItem c = this.categories.get(i);
                if (c.y + c.h > this.bodyY + this.bodyH - 4) break;
                boolean hov = hit(mouseX, mouseY, c.x, c.y, c.w, c.h);
                c.hover += ((hov ? 1.0f : 0.0f) - c.hover) * Math.min(1.0f, dt * 14.0f);
                PolyUI.drawCard(g, c.x, c.y, c.w, c.h, 6,
                        PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, c.hover),
                        PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(c.color, 0x90), c.hover), PolyUI.SHEEN, false);
                PolyUI.drawGlowDot(g, c.x + 8, c.y + (c.h - 5) / 2, c.color);
                g.text(this.font, this.font.plainSubstrByWidth(c.label, c.w - 30), c.x + 19, c.y + (c.h - 8) / 2, hov ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, hov);
                PolyUI.drawPlayTriangle(g, c.x + c.w - 11, c.y + (c.h - 7) / 2, hov ? c.color : PolyUI.TEXT_DIM);
            }
        }

        // Bottom dock hint
        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.centeredText(this.font, "Changes auto-save", this.width / 2, this.dockY + (DOCK_H - 8) / 2, PolyUI.TEXT_DIM);

        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void drawSlider(GuiGraphicsExtractor g, SliderItem s, int mx, int my, float dt) {
        boolean hov = this.dragging == s || hit(mx, my, s.x, s.y, s.w, s.h);
        s.hover += ((hov ? 1.0f : 0.0f) - s.hover) * Math.min(1.0f, dt * 14.0f);
        PolyUI.drawCard(g, s.x, s.y, s.w, s.h, 6,
                PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, s.hover * 0.6f),
                PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(s.color, 0x80), s.hover), PolyUI.SHEEN, false);

        g.text(this.font, s.label, s.x + 8, s.y + 5, PolyUI.TEXT_PRIMARY, false);
        int vw = this.font.width(s.cachedText);
        g.text(this.font, s.cachedText, s.x + s.w - vw - 8, s.y + 5, s.color, false);

        int tx = s.x + 8, tw = s.w - 16, ty = s.y + 19, th = 5;
        PolyUI.roundedFill(g, tx, ty, tw, th, 2, PolyUI.INPUT_BG);
        int fillW = Math.max(4, (int) Math.round(tw * s.norm));
        PolyUI.roundedFill(g, tx, ty, fillW, th, 2, s.color);
        int kx = Math.max(tx, Math.min(tx + tw - 8, tx + fillW - 4));
        PolyUI.roundedFill(g, kx, ty - 2, 8, 9, 4, PolyUI.TEXT_PRIMARY);
    }

    private void drawToggle(GuiGraphicsExtractor g, ToggleItem t, int mx, int my, float dt) {
        boolean on = t.get.get();
        boolean hov = hit(mx, my, t.x, t.y, t.w, t.h);
        float sp = Math.min(1.0f, dt * 15.0f);
        t.knob += ((on ? 1.0f : 0.0f) - t.knob) * sp;
        t.hover += ((hov ? 1.0f : 0.0f) - t.hover) * sp;
        int bg = PolyUI.lerpColor(on ? PolyUI.withAlpha(t.color, 0x22) : PolyUI.CARD_BG, PolyUI.CARD_HOVER, t.hover * 0.7f);
        int bd = PolyUI.lerpColor(on ? PolyUI.withAlpha(t.color, 0x70) : PolyUI.BORDER, on ? t.color : PolyUI.BORDER_HOVER, t.hover);
        PolyUI.drawCard(g, t.x, t.y, t.w, t.h, 6, bg, bd, PolyUI.SHEEN, false);

        int sw = 24, sh = 12, sx = t.x + t.w - sw - 6, sy = t.y + (t.h - sh) / 2;
        PolyUI.roundedFill(g, sx, sy, sw, sh, 6, PolyUI.lerpColor(PolyUI.INPUT_BG, t.color, t.knob));
        PolyUI.roundedOutline(g, sx, sy, sw, sh, 6, on ? t.color : PolyUI.BORDER_HOVER);
        PolyUI.roundedFill(g, sx + 2 + Math.round(t.knob * 12.0f), sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
        g.text(this.font, this.font.plainSubstrByWidth(t.label, Math.max(20, sx - t.x - 10)), t.x + 7, t.y + (t.h - 8) / 2, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();

        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnVanilla.hit(mx, my)) {
            saveIfDirty();
            bypassRedirect = true;
            this.minecraft.gui.setScreen(new OptionsScreen(this, this.options, false));
            return true;
        }

        for (int i = 0; i < this.sliders.size(); i++) {
            SliderItem s = this.sliders.get(i);
            if (hit(mx, my, s.x, s.y, s.w, s.h)) {
                this.dragging = s;
                s.setFromMouse(mx);
                this.dirty = true;
                return true;
            }
        }
        for (int i = 0; i < this.toggles.size(); i++) {
            ToggleItem t = this.toggles.get(i);
            if (hit(mx, my, t.x, t.y, t.w, t.h)) {
                t.set.set(!t.get.get());
                saveIfDirty();
                return true;
            }
        }
        if (hit(mx, my, this.guiScaleX, this.guiScaleY, this.guiScaleW, this.guiScaleH)) {
            int next = (this.options.guiScale().get() + 1) % 5;
            this.options.guiScale().set(next);
            this.dirty = true;
            saveIfDirty();
            updateGuiScaleLabel();
            return true;
        }
        for (int i = 0; i < this.categories.size(); i++) {
            CatItem c = this.categories.get(i);
            if (c.y + c.h <= this.bodyY + this.bodyH - 4 && hit(mx, my, c.x, c.y, c.w, c.h)) {
                saveIfDirty();
                this.minecraft.gui.setScreen(c.factory.create());
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.dragging != null && event.button() == 0) {
            this.dragging.setFromMouse(event.x());
            this.dirty = true;
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.dragging != null) {
            this.dragging = null;
            saveIfDirty();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        saveIfDirty();
        this.minecraft.gui.setScreen(this.parent);
    }

    @FunctionalInterface private interface DblGet { double get(); }
    @FunctionalInterface private interface DblSet { void set(double v); }
    @FunctionalInterface private interface DblFmt { String fmt(double v); }
    @FunctionalInterface private interface BoolGet { boolean get(); }
    @FunctionalInterface private interface BoolSet { void set(boolean v); }
    @FunctionalInterface private interface ScreenSupplier { Screen create(); }

    private static final class SliderItem {
        final int x, y, w, h, color;
        final String label;
        final double min, max, step;
        final DblGet get; final DblSet set; final DblFmt fmt;
        double norm, lastVal = Double.NaN;
        String cachedText = "";
        float hover = 0.0f;

        SliderItem(int x, int y, int w, int h, String label, double min, double max, double step,
                   DblGet get, DblSet set, DblFmt fmt, int color) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.label = label;
            this.min = min; this.max = max; this.step = step;
            this.get = get; this.set = set; this.fmt = fmt; this.color = color;
        }

        void refresh() {
            double v = Math.max(this.min, Math.min(this.max, this.get.get()));
            this.norm = (v - this.min) / (this.max - this.min);
            if (v != this.lastVal) { this.lastVal = v; this.cachedText = this.fmt.fmt(v); }
        }

        void setFromMouse(double mx) {
            double t = Math.max(0.0, Math.min(1.0, (mx - (this.x + 8)) / Math.max(1.0, this.w - 16)));
            double raw = this.min + t * (this.max - this.min);
            double snapped = Math.round(raw / this.step) * this.step;
            double clamped = Math.max(this.min, Math.min(this.max, snapped));
            this.set.set(clamped);
            refresh();
        }
    }

    private static final class ToggleItem {
        final int x, y, w, h, color; final String label; final BoolGet get; final BoolSet set;
        float knob, hover = 0.0f;
        ToggleItem(int x, int y, int w, int h, String label, int color, BoolGet get, BoolSet set) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.label = label; this.color = color; this.get = get; this.set = set;
            this.knob = get.get() ? 1.0f : 0.0f;
        }
    }

    private static final class CatItem {
        final int x, y, w, h, color; final String label; final ScreenSupplier factory;
        float hover = 0.0f;
        CatItem(int x, int y, int w, int h, String label, int color, ScreenSupplier factory) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.label = label; this.color = color; this.factory = factory;
        }
    }
}
