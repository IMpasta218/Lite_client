package com.liteclient.gui;

import com.liteclient.compat.ModMenuBridge;
import com.liteclient.config.LiteConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class LiteVideoScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38, SL_H = 26, TG_H = 22, GAP = 5, MOD_H = 28, MOD_GAP = 4;
    private static final Set<String> PRIORITY_IDS = Set.of(
            "sodium", "sodium-extra", "reeses-sodium-options", "grassify", "iris",
            "continuity", "lambdynlights", "dynamic_fps", "entityculling", "immediatelyfast",
            "moreculling", "enhancedblockentities", "indium", "nvidium", "cubes-without-borders",
            "borderlessmining", "bobby", "distanthorizons", "lithium", "cullleaves",
            "badoptimizations", "exordium", "polytone", "subtle_effects", "particle_rain", "betterf3"
    );
    private static final String[] VIDEO_KEYS = {
            "sodium", "grass", "video", "graphic", "shader", "iris", "render", "cull",
            "light", "fps", "fog", "cloud", "particle", "borderless", "cube", "sky",
            "water", "leaf", "leaves", "detail", "lod", "distant", "chunk", "anim",
            "visual", "opti", "embeddium", "vulkan", "gamma", "bright", "shadow", "zoom"
    };

    private final Screen parent;
    private final Options options;
    private final boolean sodiumLoaded;
    private final boolean modMenuLoaded;
    private final List<SlItem> sliders = new ArrayList<>();
    private final List<TgItem> toggles = new ArrayList<>();
    private final List<CycItem> cycles = new ArrayList<>();
    private final List<ModPanel> modPanels = new ArrayList<>();
    private boolean panelsLoaded = false;
    private String panelCountText = "0";
    private SlItem dragging = null;
    private double scrollOffset = 0.0, maxScroll = 0.0, rightScroll = 0.0, rightMax = 0.0;
    private long lastFrameNs = 0L;
    private boolean dirty = false, twoCol = true;
    private int panelX, panelW, headerY, bodyY, bodyH, dockY, dockW, dockX;
    private int leftX, leftW, leftTop, leftBot, rightX, rightW, rightListTop, rightListBot;
    private final PolyUI.Btn btnVanilla;
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnFullTabs;
    private final PolyUI.Btn btnAllMods = new PolyUI.Btn("All Mod Configs", PolyUI.Btn.GHOST);

    public LiteVideoScreen(Screen parent, Options options) {
        super(Component.literal("Video Settings"));
        this.parent = parent; this.options = options;
        this.sodiumLoaded = FabricLoader.getInstance().isModLoaded("sodium");
        this.modMenuLoaded = FabricLoader.getInstance().isModLoaded("modmenu");
        this.btnVanilla = new PolyUI.Btn(this.sodiumLoaded ? "Sodium" : "Vanilla", this.sodiumLoaded ? PolyUI.Btn.PRIMARY : PolyUI.Btn.GHOST);
        this.btnFullTabs = new PolyUI.Btn(this.sodiumLoaded ? "Open Sodium UI" : "Vanilla Video UI", PolyUI.Btn.PRIMARY);
    }

    @Override
    protected void init() {
        int padX = Math.max(10, Math.min(26, this.width / 28));
        this.panelW = Math.min(620, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.bodyY = this.headerY + HEADER_H + 8;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(110, this.dockY - 8 - this.bodyY);
        this.dockW = Math.min(this.panelW, 180); this.dockX = (this.width - this.dockW) / 2;
        setRect(this.btnDone, this.panelX + this.panelW - 64, this.headerY + 8, 54, 22);
        setRect(this.btnVanilla, this.btnDone.x - 66, this.headerY + 8, 60, 22);

        this.twoCol = this.panelW >= 420;
        if (this.twoCol) {
            this.rightW = Math.max(150, Math.min(198, (int) ((this.panelW - 10) * 0.34f)));
            this.leftW = this.panelW - 10 - this.rightW;
            this.leftX = this.panelX; this.rightX = this.panelX + this.leftW + 10;
            setRect(this.btnFullTabs, this.rightX + 8, this.bodyY + 22, this.rightW - 16, 22);
            setRect(this.btnAllMods, this.rightX + 8, this.bodyY + this.bodyH - 28, this.rightW - 16, 20);
            this.rightListTop = this.btnFullTabs.y + this.btnFullTabs.h + 6;
            this.rightListBot = this.btnAllMods.y - 6;
        } else {
            this.leftX = this.panelX; this.leftW = this.panelW;
        }
        this.leftTop = this.bodyY + 20; this.leftBot = this.bodyY + this.bodyH - 4;

        if (!this.panelsLoaded) loadModPanels();
        if (this.twoCol) {
            int rh = Math.max(0, this.rightListBot - this.rightListTop);
            int contentR = this.modPanels.isEmpty() ? 0 : this.modPanels.size() * (MOD_H + MOD_GAP) - MOD_GAP;
            this.rightMax = Math.max(0.0, contentR - rh);
            this.rightScroll = Math.max(0.0, Math.min(this.rightMax, this.rightScroll));
        }

        this.sliders.clear(); this.toggles.clear(); this.cycles.clear();
        int ix = this.leftX + 10, iw = this.leftW - 24, y = this.leftTop + 2;
        boolean two = iw >= 290;
        int cw = two ? (iw - GAP) / 2 : iw, x1 = ix, x2 = two ? ix + cw + GAP : ix;

        addSl(x1, y, cw, "FOV", 30, 110, 1, () -> options.fov().get(), v -> options.fov().set((int) v), v -> ((int) v) + "°", PolyUI.ACCENT);
        addSl(x2, two ? y : y + SL_H + GAP, cw, "Max FPS", 10, 260, 10, () -> options.framerateLimit().get(), v -> options.framerateLimit().set((int) v), v -> ((int) v) >= 260 ? "Unlimited" : ((int) v) + " fps", PolyUI.GREEN);
        y += (two ? 1 : 2) * (SL_H + GAP);
        addSl(x1, y, cw, "Render Dist", 2, 32, 1, () -> options.renderDistance().get(), v -> options.renderDistance().set((int) v), v -> ((int) v) + " ch", PolyUI.SKY);
        addSl(x2, two ? y : y + SL_H + GAP, cw, "Sim Distance", 5, 32, 1, () -> options.simulationDistance().get(), v -> options.simulationDistance().set((int) v), v -> ((int) v) + " ch", PolyUI.SKY);
        y += (two ? 1 : 2) * (SL_H + GAP);
        addSl(x1, y, cw, "Brightness", 0, 1, 0.01, () -> options.gamma().get(), v -> options.gamma().set(v), LiteVideoScreen::pct, PolyUI.AMBER);
        addSl(x2, two ? y : y + SL_H + GAP, cw, "Entity Dist", 0.5, 5.0, 0.25, () -> options.entityDistanceScaling().get(), v -> options.entityDistanceScaling().set(v), LiteVideoScreen::pct, PolyUI.AMBER);
        y += (two ? 1 : 2) * (SL_H + GAP);
        addSl(x1, y, cw, "Mipmaps", 0, 4, 1, () -> options.mipmapLevels().get(), v -> options.mipmapLevels().set((int) v), v -> ((int) v) == 0 ? "OFF" : String.valueOf((int) v), PolyUI.VIOLET);
        addSl(x2, two ? y : y + SL_H + GAP, cw, "Biome Blend", 0, 7, 1, () -> options.biomeBlendRadius().get(), v -> options.biomeBlendRadius().set((int) v), v -> { int n = (int) v; return n == 0 ? "OFF" : (n * 2 + 1) + "x" + (n * 2 + 1); }, PolyUI.VIOLET);
        y += (two ? 1 : 2) * (SL_H + GAP);
        addSl(x1, y, cw, "Chunk Fade", 0, 2, 0.1, () -> options.chunkSectionFadeInTime().get(), v -> options.chunkSectionFadeInTime().set(v), v -> String.format(Locale.ROOT, "%.1fs", v), PolyUI.SKY);
        addSl(x2, two ? y : y + SL_H + GAP, cw, "FOV Effects", 0, 1, 0.01, () -> options.fovEffectScale().get(), v -> options.fovEffectScale().set(v), LiteVideoScreen::pct, PolyUI.ACCENT_HOVER);
        y += (two ? 1 : 2) * (SL_H + GAP);
        addSl(x1, y, cw, "Distortion", 0, 1, 0.01, () -> options.screenEffectScale().get(), v -> options.screenEffectScale().set(v), LiteVideoScreen::pct, PolyUI.ACCENT_HOVER);
        addSl(x2, two ? y : y + SL_H + GAP, cw, "Glint", 0, 1, 0.01, () -> options.glintStrength().get(), v -> options.glintStrength().set(v), LiteVideoScreen::pct, PolyUI.VIOLET);
        y += (two ? 1 : 2) * (SL_H + GAP) + 4;
        this.toggles.add(new TgItem(x1, y, cw, TG_H, "VSync", PolyUI.GREEN, () -> options.enableVsync().get(), v -> options.enableVsync().set(v)));
        this.toggles.add(new TgItem(x2, two ? y : y + TG_H + GAP, cw, TG_H, "Fullscreen", PolyUI.ACCENT_HOVER, () -> options.fullscreen().get(), v -> options.fullscreen().set(v)));
        y += (two ? 1 : 2) * (TG_H + GAP);
        this.toggles.add(new TgItem(x1, y, cw, TG_H, "View Bobbing", PolyUI.SKY, () -> options.bobView().get(), v -> options.bobView().set(v)));
        this.toggles.add(new TgItem(x2, two ? y : y + TG_H + GAP, cw, TG_H, "Entity Shadows", PolyUI.AMBER, () -> options.entityShadows().get(), v -> options.entityShadows().set(v)));
        y += (two ? 1 : 2) * (TG_H + GAP) + 4;

        addCyc(x1, y, cw, "GUI Scale", PolyUI.SKY, () -> { int gs = options.guiScale().get(); return gs == 0 ? "Auto" : gs + "x"; }, () -> options.guiScale().set((options.guiScale().get() + 1) % 5));
        addCyc(x2, two ? y : y + TG_H + GAP, cw, "Clouds", PolyUI.ACCENT_HOVER, () -> pretty(options.cloudStatus().get()), () -> options.cloudStatus().set(nextEnum(CloudStatus.values(), options.cloudStatus().get())));
        y += (two ? 1 : 2) * (TG_H + GAP);
        addCyc(x1, y, cw, "Particles", PolyUI.AMBER, () -> pretty(options.particles().get()), () -> options.particles().set(nextEnum(ParticleStatus.values(), options.particles().get())));
        addCyc(x2, two ? y : y + TG_H + GAP, cw, "Chunks", PolyUI.GREEN, () -> pretty(options.prioritizeChunkUpdates().get()), () -> options.prioritizeChunkUpdates().set(nextEnum(PrioritizeChunkUpdates.values(), options.prioritizeChunkUpdates().get())));
        y += (two ? 1 : 2) * (TG_H + GAP);
        addCyc(x1, y, iw, "Texture Filter", PolyUI.VIOLET, () -> pretty(options.textureFiltering().get()), () -> options.textureFiltering().set(nextEnum(TextureFilteringMethod.values(), options.textureFiltering().get())));
        y += TG_H + 8;

        this.maxScroll = Math.max(0.0, (y - this.leftTop) - (this.leftBot - this.leftTop));
        this.scrollOffset = Math.max(0.0, Math.min(this.maxScroll, this.scrollOffset));
    }

    private void loadModPanels() {
        this.panelsLoaded = true;
        this.modPanels.clear();
        for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
            ModMetadata meta = c.getMetadata();
            String id = meta.getId();
            if (id.equals("liteclient") || id.equals("minecraft") || id.equals("java") || id.equals("fabricloader") || id.startsWith("fabric-")) continue;
            if (!ModMenuBridge.hasNativeScreen(id)) continue;
            String name = meta.getName() != null && !meta.getName().isEmpty() ? meta.getName() : id;
            String hay = (id + " " + name).toLowerCase(Locale.ROOT);
            boolean match = PRIORITY_IDS.contains(id);
            if (!match) for (String k : VIDEO_KEYS) if (hay.contains(k)) { match = true; break; }
            if (!match) continue;
            int col = hay.contains("grass") || hay.contains("leaf") ? 0xFF4ADE80
                    : (hay.contains("sodium-extra") || hay.contains("reeses") ? PolyUI.SKY
                    : (hay.contains("sodium") || hay.contains("iris") || hay.contains("embeddium") || hay.contains("vulkan") ? PolyUI.GREEN
                    : (hay.contains("light") || hay.contains("gamma") || hay.contains("bright") ? PolyUI.AMBER : PolyUI.VIOLET)));
            this.modPanels.add(new ModPanel(id, name, String.valueOf(Character.toUpperCase(name.charAt(0))), col, PRIORITY_IDS.contains(id)));
        }
        this.modPanels.sort(Comparator.comparing((ModPanel p) -> !p.priority).thenComparing(p -> p.name, String.CASE_INSENSITIVE_ORDER));
        this.panelCountText = String.valueOf(this.modPanels.size());
    }

    private void addSl(int x, int y, int w, String l, double mn, double mx, double st, DGet g, DSet s, DFmt f, int c) { SlItem it = new SlItem(x, y, w, SL_H, l, mn, mx, st, g, s, f, c); it.refresh(); this.sliders.add(it); }
    private void addCyc(int x, int y, int w, String l, int c, StrGet g, Runnable step) { CycItem it = new CycItem(x, y, w, TG_H, l, c, g, step); it.refresh(); this.cycles.add(it); }
    private static <E extends Enum<E>> E nextEnum(E[] vals, E cur) { return vals[(cur.ordinal() + 1) % vals.length]; }
    private static String pretty(Enum<?> e) { String n = e.name().toLowerCase(Locale.ROOT).replace('_', ' '); return Character.toUpperCase(n.charAt(0)) + n.substring(1); }
    private static String pct(double v) { return Math.round(v * 100.0) + "%"; }
    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, this.sodiumLoaded ? PolyUI.GREEN : PolyUI.ACCENT);
        g.text(this.font, "Video Settings", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        this.btnVanilla.draw(g, this.font, mx, my, true, dt);
        this.btnDone.draw(g, this.font, mx, my, true, dt);

        // Left column: Quick Video
        PolyUI.drawCard(g, this.leftX, this.bodyY, this.leftW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.text(this.font, "Quick Video", this.leftX + 10, this.bodyY + 7, PolyUI.TEXT_MUTED, true);
        int so = (int) this.scrollOffset;
        g.enableScissor(this.leftX + 2, this.leftTop, this.leftX + this.leftW - 2, this.leftBot);
        for (SlItem s : this.sliders) {
            int sy = s.y - so; if (sy > this.leftBot || sy + s.h < this.leftTop) continue;
            boolean hov = this.dragging == s || (my >= this.leftTop && my < this.leftBot && hit(mx, my, s.x, sy, s.w, s.h));
            s.hov += ((hov ? 1.0f : 0.0f) - s.hov) * Math.min(1.0f, dt * 14.0f);
            PolyUI.drawCard(g, s.x, sy, s.w, s.h, 6, PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, s.hov * 0.65f), PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(s.col, 0x85), s.hov), PolyUI.SHEEN, false);
            g.text(this.font, this.font.plainSubstrByWidth(s.label, s.w - this.font.width(s.txt) - 20), s.x + 8, sy + 4, PolyUI.TEXT_PRIMARY, false);
            g.text(this.font, s.txt, s.x + s.w - this.font.width(s.txt) - 8, sy + 4, s.col, false);
            int tx = s.x + 8, tw = s.w - 16, ty = sy + 17;
            PolyUI.roundedFill(g, tx, ty, tw, 4, 2, PolyUI.INPUT_BG);
            int fw = s.norm <= 0.001 ? 0 : Math.max(4, (int) Math.round(tw * s.norm));
            if (fw > 0) PolyUI.roundedFill(g, tx, ty, fw, 4, 2, s.col);
            PolyUI.roundedFill(g, Math.max(tx, Math.min(tx + tw - 6, tx + fw - 3)), ty - 2, 6, 8, 3, PolyUI.TEXT_PRIMARY);
        }
        float sp = Math.min(1.0f, dt * 15.0f);
        for (TgItem t : this.toggles) {
            int ty = t.y - so; if (ty > this.leftBot || ty + t.h < this.leftTop) continue;
            boolean on = t.get.get(), hov = my >= this.leftTop && my < this.leftBot && hit(mx, my, t.x, ty, t.w, t.h);
            t.knob += ((on ? 1.0f : 0.0f) - t.knob) * sp; t.hov += ((hov ? 1.0f : 0.0f) - t.hov) * sp;
            PolyUI.drawCard(g, t.x, ty, t.w, t.h, 6, PolyUI.lerpColor(on ? PolyUI.withAlpha(t.col, 0x22) : PolyUI.CARD_BG, PolyUI.CARD_HOVER, t.hov * 0.7f), PolyUI.lerpColor(on ? PolyUI.withAlpha(t.col, 0x70) : PolyUI.BORDER, on ? t.col : PolyUI.BORDER_HOVER, t.hov), PolyUI.SHEEN, false);
            int sx = t.x + t.w - 30, sy = ty + 5;
            PolyUI.roundedFill(g, sx, sy, 24, 12, 6, PolyUI.lerpColor(PolyUI.INPUT_BG, t.col, t.knob));
            PolyUI.roundedOutline(g, sx, sy, 24, 12, 6, on ? t.col : PolyUI.BORDER_HOVER);
            PolyUI.roundedFill(g, sx + 2 + Math.round(t.knob * 12.0f), sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
            g.text(this.font, this.font.plainSubstrByWidth(t.label, sx - t.x - 12), t.x + 8, ty + 7, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
        }
        for (CycItem c : this.cycles) {
            int cy = c.y - so; if (cy > this.leftBot || cy + c.h < this.leftTop) continue;
            boolean hov = my >= this.leftTop && my < this.leftBot && hit(mx, my, c.x, cy, c.w, c.h);
            c.hov += ((hov ? 1.0f : 0.0f) - c.hov) * sp;
            PolyUI.drawCard(g, c.x, cy, c.w, c.h, 6, PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, c.hov), PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(c.col, 0x90), c.hov), PolyUI.SHEEN, false);
            int pw = this.font.width(c.txt) + 12;
            PolyUI.drawPill(g, this.font, c.x + c.w - pw - 5, cy + 3, 16, c.txt, c.col, PolyUI.withAlpha(c.col, 0x20), PolyUI.withAlpha(c.col, 0x6A));
            g.text(this.font, this.font.plainSubstrByWidth(c.label, c.w - pw - 18), c.x + 8, cy + 7, PolyUI.TEXT_PRIMARY, false);
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, this.leftX + this.leftW - 6, this.leftTop, this.leftBot, this.scrollOffset, this.maxScroll, (this.leftBot - this.leftTop) + (int) this.maxScroll);

        // Right column: Sodium + Video Mod Panels
        if (this.twoCol) {
            PolyUI.drawCard(g, this.rightX, this.bodyY, this.rightW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
            g.text(this.font, "Panels & Mods", this.rightX + 9, this.bodyY + 7, PolyUI.TEXT_MUTED, true);
            PolyUI.drawPill(g, this.font, this.rightX + this.rightW - this.font.width(this.panelCountText) - 20, this.bodyY + 4, 14, this.panelCountText, PolyUI.GREEN, PolyUI.withAlpha(PolyUI.GREEN, 0x22), PolyUI.withAlpha(PolyUI.GREEN, 0x60));
            this.btnFullTabs.draw(g, this.font, mx, my, true, dt);
            this.btnAllMods.draw(g, this.font, mx, my, true, dt);

            int rso = (int) this.rightScroll, rcw = this.rightW - (this.rightMax > 0.0 ? 22 : 16);
            g.enableScissor(this.rightX + 2, this.rightListTop, this.rightX + this.rightW - 2, this.rightListBot);
            if (this.modPanels.isEmpty()) {
                String msg = this.modMenuLoaded ? "No video mod panels" : "Install ModMenu for panels";
                g.centeredText(this.font, this.font.plainSubstrByWidth(msg, this.rightW - 16), this.rightX + this.rightW / 2, this.rightListTop + Math.max(8, (this.rightListBot - this.rightListTop) / 2 - 4), PolyUI.TEXT_DIM);
            } else {
                int step = MOD_H + MOD_GAP, first = Math.max(0, rso / step);
                for (int i = first; i < this.modPanels.size(); i++) {
                    int ry = this.rightListTop + i * step - rso;
                    if (ry > this.rightListBot) break;
                    if (ry + MOD_H < this.rightListTop) continue;
                    ModPanel m = this.modPanels.get(i);
                    boolean hov = my >= this.rightListTop && my < this.rightListBot && hit(mx, my, this.rightX + 8, ry, rcw, MOD_H);
                    m.hov += ((hov ? 1.0f : 0.0f) - m.hov) * sp;
                    PolyUI.drawCard(g, this.rightX + 8, ry, rcw, MOD_H, 6, PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, m.hov), PolyUI.lerpColor(PolyUI.BORDER, PolyUI.withAlpha(m.color, 0x90), m.hov), PolyUI.SHEEN, false);
                    PolyUI.drawCard(g, this.rightX + 13, ry + 5, 18, 18, 5, PolyUI.withAlpha(m.color, 0x26), PolyUI.withAlpha(m.color, 0x76), 0, false);
                    g.centeredText(this.font, m.glyph, this.rightX + 22, ry + 10, m.color);
                    g.text(this.font, this.font.plainSubstrByWidth(m.name, Math.max(30, rcw - 42)), this.rightX + 36, ry + 10, hov ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, hov);
                    PolyUI.drawPlayTriangle(g, this.rightX + 8 + rcw - 10, ry + 10, hov ? m.color : PolyUI.TEXT_DIM);
                }
            }
            g.disableScissor();
            PolyUI.drawScrollbar(g, this.rightX + this.rightW - 6, this.rightListTop, this.rightListBot, this.rightScroll, this.rightMax, this.modPanels.size() * (MOD_H + MOD_GAP));
        }

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.centeredText(this.font, "Changes auto-save", this.width / 2, this.dockY + 15, PolyUI.TEXT_DIM);
        super.extractRenderState(g, mx, my, d);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        double mx = e.x(), my = e.y();
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnVanilla.hit(mx, my) || (this.twoCol && this.btnFullTabs.hit(mx, my))) {
            saveIfDirty(); this.minecraft.gui.setScreen(new VideoSettingsScreen(this, this.minecraft, this.options)); return true;
        }
        if (this.twoCol && this.btnAllMods.hit(mx, my)) {
            saveIfDirty(); this.minecraft.gui.setScreen(new OneMenuScreen(this)); return true;
        }
        if (this.twoCol && my >= this.rightListTop && my < this.rightListBot && mx >= this.rightX + 8 && mx < this.rightX + this.rightW - 8) {
            int step = MOD_H + MOD_GAP, idx = (int) ((my - this.rightListTop + this.rightScroll) / step), ly = (int) ((my - this.rightListTop + this.rightScroll) % step);
            if (idx >= 0 && idx < this.modPanels.size() && ly <= MOD_H) {
                ModPanel m = this.modPanels.get(idx);
                saveIfDirty();
                Screen ns = ModMenuBridge.createNativeScreen(m.id, this);
                if (ns != null) this.minecraft.gui.setScreen(ns);
                return true;
            }
        }
        if (my >= this.leftTop && my < this.leftBot && mx >= this.leftX && mx < this.leftX + this.leftW) {
            int so = (int) this.scrollOffset;
            for (SlItem s : this.sliders) if (hit(mx, my, s.x, s.y - so, s.w, s.h)) { this.dragging = s; s.fromMouse(mx); this.dirty = true; return true; }
            for (TgItem t : this.toggles) if (hit(mx, my, t.x, t.y - so, t.w, t.h)) { t.set.set(!t.get.get()); this.dirty = true; saveIfDirty(); return true; }
            for (CycItem c : this.cycles) if (hit(mx, my, c.x, c.y - so, c.w, c.h)) { c.step.run(); c.refresh(); this.dirty = true; saveIfDirty(); return true; }
        }
        return super.mouseClicked(e, dbl);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (this.dragging != null && e.button() == 0) { this.dragging.fromMouse(e.x()); this.dirty = true; return true; } return super.mouseDragged(e, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (this.dragging != null) { this.dragging = null; saveIfDirty(); return true; } return super.mouseReleased(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.twoCol && this.rightMax > 0.0 && mx >= this.rightX && my >= this.rightListTop && my < this.rightListBot) { this.rightScroll = Math.max(0.0, Math.min(this.rightMax, this.rightScroll - sy * 24.0)); return true; }
        if (this.maxScroll > 0.0 && my >= this.leftTop && my < this.leftBot) { this.scrollOffset = Math.max(0.0, Math.min(this.maxScroll, this.scrollOffset - sy * 24.0)); return true; }
        return super.mouseScrolled(mx, my, sx, sy);
    }
    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { saveIfDirty(); this.minecraft.gui.setScreen(this.parent); }

    @FunctionalInterface private interface DGet { double get(); } @FunctionalInterface private interface DSet { void set(double v); } @FunctionalInterface private interface DFmt { String fmt(double v); }
    @FunctionalInterface private interface BoolGet { boolean get(); } @FunctionalInterface private interface BoolSet { void set(boolean v); } @FunctionalInterface private interface StrGet { String get(); }
    private static final class SlItem {
        final int x, y, w, h, col; final String label; final double min, max, step; final DGet get; final DSet set; final DFmt fmt; double norm, last = Double.NaN; String txt = ""; float hov = 0.0f;
        SlItem(int x, int y, int w, int h, String l, double mn, double mx, double st, DGet g, DSet s, DFmt f, int c) { this.x = x; this.y = y; this.w = w; this.h = h; this.label = l; this.min = mn; this.max = mx; this.step = st; this.get = g; this.set = s; this.fmt = f; this.col = c; }
        void refresh() { double v = Math.max(this.min, Math.min(this.max, this.get.get())); this.norm = (v - this.min) / (this.max - this.min); if (v != this.last) { this.last = v; this.txt = this.fmt.fmt(v); } }
        void fromMouse(double mx) { double t = Math.max(0.0, Math.min(1.0, (mx - (this.x + 8)) / Math.max(1.0, this.w - 16))); this.set.set(Math.max(this.min, Math.min(this.max, Math.round((this.min + t * (this.max - this.min)) / this.step) * this.step))); refresh(); }
    }
    private static final class TgItem { final int x, y, w, h, col; final String label; final BoolGet get; final BoolSet set; float knob, hov = 0.0f; TgItem(int x, int y, int w, int h, String l, int c, BoolGet g, BoolSet s) { this.x = x; this.y = y; this.w = w; this.h = h; this.label = l; this.col = c; this.get = g; this.set = s; this.knob = g.get() ? 1.0f : 0.0f; } }
    private static final class CycItem { final int x, y, w, h, col; final String label; final StrGet get; final Runnable step; String txt = ""; float hov = 0.0f; CycItem(int x, int y, int w, int h, String l, int c, StrGet g, Runnable s) { this.x = x; this.y = y; this.w = w; this.h = h; this.label = l; this.col = c; this.get = g; this.step = s; } void refresh() { this.txt = this.get.get(); } }
    private static final class ModPanel { final String id, name, glyph; final int color; final boolean priority; float hov = 0.0f; ModPanel(String id, String name, String glyph, int color, boolean priority) { this.id = id; this.name = name; this.glyph = glyph; this.color = color; this.priority = priority; } }
}
