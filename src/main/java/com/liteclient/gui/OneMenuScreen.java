package com.liteclient.gui;

import com.liteclient.compat.ModMenuBridge;
import com.liteclient.config.LiteConfig;
import com.liteclient.config.ModConfigFiles;
import com.liteclient.config.PackManager;
import com.liteclient.hud.LiteHudRenderer;
import com.liteclient.skin.ElyBySkinManager;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class OneMenuScreen extends Screen {
    public enum Tab { MODS, HUD, PACKS, CLIENT }
    private record ModEntry(String id, String name, String version, String nameLower, String idLower, String glyph, boolean hasNative, List<Path> files) {}

    private static final int HEADER_H = 38;
    private static final int MOD_ROW_H = 32;
    private static final int MOD_GAP = 5;
    private static final int HUD_ROW_H = 24;
    private static final int HUD_GAP = 5;

    private final Screen parent;
    private Tab currentTab = Tab.MODS;
    private String modSearch = "", hudSearch = "";
    private boolean showLibs = false;
    private int modsPage = 0, hudPage = 0;

    private final List<ModEntry> allMods = new ArrayList<>();
    private final List<ModEntry> filteredMods = new ArrayList<>();
    private final List<LiteHudRenderer.HudModuleInfo> filteredHuds = new ArrayList<>();
    private boolean modsLoaded = false;
    private boolean packFb, packCo, packCw;
    private String modCountText = "0", modsPageText = "", hudPageText = "";

    private long lastFrameNs = 0L;
    private int boxX, boxY, boxW, boxH, sidebarW, cx, cy, cw, contentBottom;
    private int searchX, searchY, searchW, searchH;
    private int qpX, qpY, qpW, qpH, msX, msY, msW, msH;
    private EditBox activeSearchBox, qpBox, msBox;

    // Header & sidebar buttons
    private final PolyUI.Btn btnEditHud = new PolyUI.Btn("Edit HUD", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnClose = new PolyUI.Btn("Close", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnPrev = new PolyUI.Btn("< Prev", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnNext = new PolyUI.Btn("Next >", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLibs = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnHudAlpha = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnHudDrag = new PolyUI.Btn("Drag Layout", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnZoomFov = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnAccounts = new PolyUI.Btn("Account Switcher", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnRefreshSkins = new PolyUI.Btn("Refresh Ely.by Skins", PolyUI.Btn.GHOST);

    private static final String[] TAB_LABELS = {"Mods", "HUD (28)", "Packs & QoL", "Client & UI"};
    private static final int[] TAB_COLORS = {PolyUI.ACCENT_HOVER, PolyUI.SKY, PolyUI.AMBER, PolyUI.GREEN};
    private final int[] tabY = new int[4];
    private final float[] tabHover = new float[4];

    private final List<ActionSlot> modBtnSlots = new ArrayList<>();
    private final List<ToggleSlot> toggleSlots = new ArrayList<>();

    public OneMenuScreen(Screen parent) {
        super(Component.literal("OneMenu"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.boxW = Math.min(580, this.width - 18);
        this.boxH = Math.min(346, this.height - 18);
        this.boxX = (this.width - this.boxW) / 2;
        this.boxY = (this.height - this.boxH) / 2;
        this.sidebarW = this.boxW >= 430 ? 124 : 96;
        this.cx = this.boxX + this.sidebarW + 12;
        this.cy = this.boxY + HEADER_H + 10;
        this.cw = this.boxW - this.sidebarW - 24;
        this.contentBottom = this.boxY + this.boxH - 12;

        // Header buttons
        setRect(this.btnClose, this.boxX + this.boxW - 60, this.boxY + 8, 50, 22);
        setRect(this.btnEditHud, this.boxX + this.boxW - 144, this.boxY + 8, 78, 22);

        // Sidebar tabs
        for (int i = 0; i < 4; i++) this.tabY[i] = this.boxY + HEADER_H + 12 + i * 28;

        this.activeSearchBox = null;
        this.qpBox = null;
        this.msBox = null;
        this.toggleSlots.clear();
        this.modBtnSlots.clear();

        if (!this.modsLoaded) reloadModsCache();
        refreshPackFlags();
        filterMods();
        filterHuds();

        LiteConfig cfg = LiteConfig.get();
        switch (this.currentTab) {
            case MODS -> initModsTab();
            case HUD -> initHudTab(cfg);
            case PACKS -> initPacksTab(cfg);
            case CLIENT -> initClientTab(cfg);
        }
    }

    private void switchTab(Tab next) {
        if (this.currentTab == next) return;
        this.currentTab = next;
        this.rebuildWidgets();
    }

    private void initModsTab() {
        int libW = Math.min(92, this.cw / 3);
        this.searchX = this.cx; this.searchY = this.cy; this.searchW = this.cw - libW - 6; this.searchH = 22;
        this.activeSearchBox = makeInput(this.searchX + 20, this.searchY + 7, this.searchW - 26, 48, "Search installed mods...", this.modSearch);
        this.activeSearchBox.setResponder(q -> {
            this.modSearch = q == null ? "" : q;
            this.modsPage = 0;
            filterMods();
            rebuildModSlots();
        });
        this.addRenderableWidget(this.activeSearchBox);
        setRect(this.btnLibs, this.cx + this.cw - libW, this.cy, libW, 22);
        this.btnLibs.enabled = true;
        rebuildModSlots();
    }

    private void initHudTab(LiteConfig cfg) {
        int third = (this.cw - 12) / 3;
        this.toggleSlots.add(new ToggleSlot(this.cx, this.cy, third, 22, "HUD", PolyUI.SKY, () -> cfg.hudEnabled, () -> {
            cfg.hudEnabled = !cfg.hudEnabled; LiteConfig.save();
        }));
        setRect(this.btnHudAlpha, this.cx + third + 6, this.cy, third, 22);
        setRect(this.btnHudDrag, this.cx + (third + 6) * 2, this.cy, this.cw - (third + 6) * 2, 22);

        this.searchX = this.cx; this.searchY = this.cy + 28; this.searchW = this.cw; this.searchH = 22;
        this.activeSearchBox = makeInput(this.searchX + 20, this.searchY + 7, this.searchW - 26, 32, "Search HUDs (fps, cps, armor...)", this.hudSearch);
        this.activeSearchBox.setResponder(q -> {
            this.hudSearch = q == null ? "" : q;
            this.hudPage = 0;
            filterHuds();
            rebuildHudSlots(cfg);
        });
        this.addRenderableWidget(this.activeSearchBox);
        rebuildHudSlots(cfg);
    }

    private void initPacksTab(LiteConfig cfg) {
        int half = (this.cw - 8) / 2;
        int y = this.cy + 14;
        this.toggleSlots.add(new ToggleSlot(this.cx, y, this.cw, 24, "Fullbright (Built-in Pack)", PolyUI.AMBER, () -> this.packFb, () -> {
            PackManager.togglePack("fullbright", false); refreshPackFlags();
        }));
        this.toggleSlots.add(new ToggleSlot(this.cx, y + 29, half, 24, "Clear Overlays", PolyUI.SKY, () -> this.packCo, () -> {
            PackManager.togglePack("clear_overlays", true); refreshPackFlags();
        }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, y + 29, this.cw - half - 8, 24, "Clear Weather", PolyUI.SKY, () -> this.packCw, () -> {
            PackManager.togglePack("clear_weather", true); refreshPackFlags();
        }));

        int qy = y + 72;
        this.toggleSlots.add(new ToggleSlot(this.cx, qy, half, 24, "Zoom Key", PolyUI.ACCENT_HOVER, () -> cfg.zoomEnabled, () -> {
            cfg.zoomEnabled = !cfg.zoomEnabled; LiteConfig.save();
        }));
        setRect(this.btnZoomFov, this.cx + half + 8, qy, this.cw - half - 8, 24);
        this.toggleSlots.add(new ToggleSlot(this.cx, qy + 29, half, 24, "Hide Potion Swirls", PolyUI.VIOLET, () -> cfg.hidePotionSwirls, () -> {
            cfg.hidePotionSwirls = !cfg.hidePotionSwirls; LiteConfig.save();
        }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, qy + 29, this.cw - half - 8, 24, "Toggle Sprint", PolyUI.GREEN, () -> cfg.toggleSprint, () -> {
            cfg.toggleSprint = !cfg.toggleSprint; LiteConfig.save();
        }));
        this.toggleSlots.add(new ToggleSlot(this.cx, qy + 58, this.cw, 24, "Compact Durability Tooltip", PolyUI.ACCENT_HOVER, () -> cfg.compactDurabilityTooltip, () -> {
            cfg.compactDurabilityTooltip = !cfg.compactDurabilityTooltip; LiteConfig.save();
        }));
    }

    private void initClientTab(LiteConfig cfg) {
        int half = (this.cw - 8) / 2;
        this.toggleSlots.add(new ToggleSlot(this.cx, this.cy, half, 24, "Low-Spec Mode", PolyUI.SKY, () -> cfg.lowSpecMode, () -> {
            cfg.lowSpecMode = !cfg.lowSpecMode; LiteConfig.save();
        }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, this.cy, this.cw - half - 8, 24, "Custom Title Screen", PolyUI.ACCENT_HOVER, () -> cfg.customTitleScreen, () -> {
            cfg.customTitleScreen = !cfg.customTitleScreen; LiteConfig.save();
        }));
        this.toggleSlots.add(new ToggleSlot(this.cx, this.cy + 29, half, 24, "Ely.by Skins", PolyUI.VIOLET, () -> cfg.elyBySkinsEnabled, () -> {
            cfg.elyBySkinsEnabled = !cfg.elyBySkinsEnabled; LiteConfig.save();
        }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, this.cy + 29, this.cw - half - 8, 24, "Ely.by For All", PolyUI.VIOLET, () -> cfg.elyBySkinsForAll, () -> {
            cfg.elyBySkinsForAll = !cfg.elyBySkinsForAll; LiteConfig.save();
        }));

        this.qpX = this.cx; this.qpY = this.cy + 72; this.qpW = this.cw; this.qpH = 22;
        this.qpBox = makeInput(this.qpX + 8, this.qpY + 7, this.qpW - 16, 128, "play.example.com", cfg.quickPlayServer);
        this.qpBox.setResponder(v -> { cfg.quickPlayServer = v == null ? "" : v.trim(); LiteConfig.save(); });
        this.addRenderableWidget(this.qpBox);

        this.msX = this.cx; this.msY = this.cy + 114; this.msW = this.cw; this.msH = 22;
        this.msBox = makeInput(this.msX + 8, this.msY + 7, this.msW - 16, 128, "Optional Azure Client ID", cfg.microsoftClientId);
        this.msBox.setResponder(v -> { cfg.microsoftClientId = v == null ? "" : v.trim(); LiteConfig.save(); });
        this.addRenderableWidget(this.msBox);

        setRect(this.btnAccounts, this.cx, this.cy + 148, half, 24);
        setRect(this.btnRefreshSkins, this.cx + half + 8, this.cy + 148, this.cw - half - 8, 24);
    }

    private EditBox makeInput(int x, int y, int w, int maxLen, String hint, String value) {
        EditBox box = new EditBox(this.font, x, y, Math.max(30, w), 12, Component.literal(hint));
        box.setBordered(false);
        box.setMaxLength(maxLen);
        box.setTextColor(PolyUI.TEXT_PRIMARY);
        box.setHint(Component.literal(hint));
        box.setValue(value == null ? "" : value);
        return box;
    }

    private void refreshPackFlags() {
        this.packFb = PackManager.isFullbrightActive();
        this.packCo = PackManager.isPackEnabled("clear_overlays");
        this.packCw = PackManager.isPackEnabled("clear_weather");
    }

    private void reloadModsCache() {
        this.modsLoaded = true;
        this.allMods.clear();
        for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
            ModMetadata meta = c.getMetadata();
            String id = meta.getId();
            String name = meta.getName() != null && !meta.getName().isEmpty() ? meta.getName() : id;
            String ver = meta.getVersion().getFriendlyString();
            boolean hasNative = ModMenuBridge.hasNativeScreen(id);
            List<Path> files = id.equals("liteclient") ? List.of() : ModConfigFiles.findForMod(id);
            this.allMods.add(new ModEntry(
                    id, name, ver,
                    name.toLowerCase(Locale.ROOT), id.toLowerCase(Locale.ROOT),
                    String.valueOf(Character.toUpperCase(name.charAt(0))),
                    hasNative, files
            ));
        }
        this.allMods.sort(Comparator.comparing((ModEntry m) -> !m.id().equals("liteclient"))
                .thenComparing(m -> !m.hasNative() && m.files().isEmpty())
                .thenComparing(ModEntry::name, String.CASE_INSENSITIVE_ORDER));
    }

    private static boolean isLibraryId(String id) {
        return id.equals("java") || id.equals("minecraft") || id.equals("fabricloader")
                || id.equals("fabric-api") || id.startsWith("fabric-") || id.equals("mixinextras");
    }

    private void filterMods() {
        String q = this.modSearch.toLowerCase(Locale.ROOT).trim();
        this.filteredMods.clear();
        for (int i = 0; i < this.allMods.size(); i++) {
            ModEntry m = this.allMods.get(i);
            if (!this.showLibs && isLibraryId(m.id())) continue;
            if (!q.isEmpty() && !m.nameLower().contains(q) && !m.idLower().contains(q)) continue;
            this.filteredMods.add(m);
        }
        this.modCountText = String.valueOf(this.filteredMods.size());
    }

    private void filterHuds() {
        String q = this.hudSearch.toLowerCase(Locale.ROOT).trim();
        this.filteredHuds.clear();
        for (int i = 0; i < LiteHudRenderer.MODULES.size(); i++) {
            LiteHudRenderer.HudModuleInfo m = LiteHudRenderer.MODULES.get(i);
            if (q.isEmpty() || m.displayName().toLowerCase(Locale.ROOT).contains(q) || m.id().toLowerCase(Locale.ROOT).contains(q)) {
                this.filteredHuds.add(m);
            }
        }
    }

    private int modsPerPage() {
        int top = this.cy + 30;
        return Math.max(3, (this.contentBottom - 26 - top) / (MOD_ROW_H + MOD_GAP));
    }

    private int hudRowsPerCol() {
        int top = this.cy + 58;
        return Math.max(3, (this.contentBottom - 26 - top) / (HUD_ROW_H + HUD_GAP));
    }

    private void rebuildModSlots() {
        this.modBtnSlots.clear();
        int perPage = modsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil(this.filteredMods.size() / (double) perPage));
        this.modsPage = Math.max(0, Math.min(this.modsPage, totalPages - 1));
        this.modsPageText = "Page " + (this.modsPage + 1) + " / " + totalPages;

        int s = this.modsPage * perPage, e = Math.min(this.filteredMods.size(), s + perPage);
        int top = this.cy + 30;
        for (int i = s; i < e; i++) {
            ModEntry m = this.filteredMods.get(i);
            int ry = top + (i - s) * (MOD_ROW_H + MOD_GAP);
            boolean self = m.id().equals("liteclient");
            boolean ok = self || m.hasNative() || !m.files().isEmpty();
            String lbl = self ? "Configure" : (m.hasNative() ? "Configure" : (!m.files().isEmpty() ? "Edit File" : "No Config"));
            int style = (self || m.hasNative()) ? PolyUI.Btn.PRIMARY : PolyUI.Btn.GHOST;
            PolyUI.Btn b = new PolyUI.Btn(lbl, style);
            b.enabled = ok;
            setRect(b, this.cx + this.cw - 78, ry + 5, 72, 22);
            this.modBtnSlots.add(new ActionSlot(m, b));
        }
        layoutPager(totalPages);
    }

    private void rebuildHudSlots(LiteConfig cfg) {
        this.toggleSlots.subList(1, this.toggleSlots.size()).clear();
        int rowsCol = hudRowsPerCol();
        int perPage = rowsCol * 2;
        int totalPages = Math.max(1, (int) Math.ceil(this.filteredHuds.size() / (double) perPage));
        this.hudPage = Math.max(0, Math.min(this.hudPage, totalPages - 1));
        this.hudPageText = "Page " + (this.hudPage + 1) + " / " + totalPages;

        int s = this.hudPage * perPage, e = Math.min(this.filteredHuds.size(), s + perPage);
        int top = this.cy + 58, colW = (this.cw - 8) / 2;
        for (int i = s; i < e; i++) {
            LiteHudRenderer.HudModuleInfo m = this.filteredHuds.get(i);
            int rel = i - s;
            int bx = this.cx + (rel / rowsCol) * (colW + 8);
            int by = top + (rel % rowsCol) * (HUD_ROW_H + HUD_GAP);
            LiteConfig.HudWidgetConfig wc = cfg.widget(m.id());
            this.toggleSlots.add(new ToggleSlot(bx, by, colW, HUD_ROW_H, m.displayName(), PolyUI.GREEN, () -> wc.enabled, () -> {
                wc.enabled = !wc.enabled; LiteConfig.save();
            }));
        }
        layoutPager(totalPages);
    }

    private void layoutPager(int totalPages) {
        int fy = this.contentBottom - 20;
        setRect(this.btnPrev, this.cx, fy, 62, 20);
        setRect(this.btnNext, this.cx + this.cw - 62, fy, 62, 20);
        int cur = this.currentTab == Tab.MODS ? this.modsPage : this.hudPage;
        this.btnPrev.enabled = totalPages > 1 && cur > 0;
        this.btnNext.enabled = totalPages > 1 && cur < totalPages - 1;
    }

    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    @FunctionalInterface private interface BoolGet { boolean get(); }
    private record ActionSlot(ModEntry mod, PolyUI.Btn btn) {}
    private static final class ToggleSlot {
        final int x, y, w, h, accent; final String label; final BoolGet getter; final Runnable onToggle;
        float knob = 0.0f, hover = 0.0f;
        ToggleSlot(int x, int y, int w, int h, String label, int accent, BoolGet getter, Runnable onToggle) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.label = label; this.accent = accent; this.getter = getter; this.onToggle = onToggle;
            this.knob = getter.get() ? 1.0f : 0.0f;
        }
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1_000_000_000.0f);
        this.lastFrameNs = now;

        LiteConfig cfg = LiteConfig.get();
        g.fill(0, 0, this.width, this.height, cfg.lowSpecMode ? 0xBB05070C : 0x9005070C);

        // Main rounded window shell
        PolyUI.drawCard(g, this.boxX, this.boxY, this.boxW, this.boxH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.fill(this.boxX + 1, this.boxY + HEADER_H, this.boxX + this.boxW - 1, this.boxY + HEADER_H + 1, PolyUI.BORDER);
        g.fill(this.boxX + this.sidebarW, this.boxY + HEADER_H + 1, this.boxX + this.sidebarW + 1, this.boxY + this.boxH - 1, PolyUI.BORDER);

        // Header brand + badge
        PolyUI.drawGlowDot(g, this.boxX + 14, this.boxY + 16, PolyUI.ACCENT);
        String brand = "LITECLIENT";
        g.text(this.font, brand, this.boxX + 24, this.boxY + 15, PolyUI.TEXT_PRIMARY, true);
        int pillX = this.boxX + 24 + this.font.width(brand) + 8;
        if (pillX + 54 < this.btnEditHud.x - 8) {
            PolyUI.drawPill(g, this.font, pillX, this.boxY + 11, 16, "OneMenu", PolyUI.ACCENT_HOVER, PolyUI.ACCENT_SOFT, PolyUI.withAlpha(PolyUI.ACCENT, 0x60));
        }
        this.btnEditHud.draw(g, this.font, mouseX, mouseY, true, dt);
        this.btnClose.draw(g, this.font, mouseX, mouseY, true, dt);

        // Sidebar tabs
        int tx = this.boxX + 8, tw = this.sidebarW - 16;
        for (int i = 0; i < 4; i++) {
            boolean active = this.currentTab.ordinal() == i;
            boolean hov = hit(mouseX, mouseY, tx, this.tabY[i], tw, 24);
            this.tabHover[i] += ((hov ? 1.0f : 0.0f) - this.tabHover[i]) * Math.min(1.0f, dt * 14.0f);
            int bg = active ? PolyUI.CARD_SELECTED : PolyUI.lerpColor(0x00181E2E, PolyUI.CARD_HOVER, this.tabHover[i]);
            int bd = active ? PolyUI.withAlpha(TAB_COLORS[i], 0x80) : (this.tabHover[i] > 0.1f ? PolyUI.BORDER : 0);
            PolyUI.drawCard(g, tx, this.tabY[i], tw, 24, 6, bg, bd, active ? PolyUI.SHEEN : 0, false);
            if (active) PolyUI.roundedFill(g, tx + 3, this.tabY[i] + 6, 2, 12, 1, TAB_COLORS[i]);
            PolyUI.drawGlowDot(g, tx + (active ? 10 : 8), this.tabY[i] + 9, active ? TAB_COLORS[i] : PolyUI.TEXT_DIM);
            g.text(this.font, this.font.plainSubstrByWidth(TAB_LABELS[i], tw - 24), tx + 19, this.tabY[i] + 8, active ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, active);
        }

        // Active tab body
        if (this.currentTab == Tab.MODS) renderModsTab(g, mouseX, mouseY, dt);
        else if (this.currentTab == Tab.HUD) renderHudTab(g, mouseX, mouseY, dt, cfg);
        else if (this.currentTab == Tab.PACKS) renderPacksTab(g, mouseX, mouseY, dt, cfg);
        else renderClientTab(g, mouseX, mouseY, dt);

        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void renderModsTab(GuiGraphicsExtractor g, int mx, int my, float dt) {
        boolean sf = this.activeSearchBox != null && this.activeSearchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, this.searchH, 6, PolyUI.INPUT_BG, sf ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 7, sf ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM);
        this.btnLibs.draw(g, this.font, mx, my, true, dt); g.centeredText(this.font, this.showLibs ? "Libs: ON" : "Libs: OFF", this.btnLibs.x + this.btnLibs.w / 2, this.btnLibs.y + 7, this.showLibs ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_MUTED);

        int top = this.cy + 30;
        for (int i = 0; i < this.modBtnSlots.size(); i++) {
            ActionSlot slot = this.modBtnSlots.get(i);
            ModEntry m = slot.mod();
            int ry = top + i * (MOD_ROW_H + MOD_GAP);
            int accent = m.id().equals("liteclient") ? PolyUI.ACCENT_HOVER : (m.hasNative() ? PolyUI.GREEN : (!m.files().isEmpty() ? PolyUI.SKY : PolyUI.TEXT_DIM));
            PolyUI.drawCard(g, this.cx, ry, this.cw, MOD_ROW_H, 6, PolyUI.CARD_BG, PolyUI.BORDER, PolyUI.SHEEN, false);
            PolyUI.drawCard(g, this.cx + 6, ry + 5, 22, 22, 5, PolyUI.withAlpha(accent, 0x24), PolyUI.withAlpha(accent, 0x70), 0, false);
            g.centeredText(this.font, m.glyph(), this.cx + 17, ry + 12, accent);

            int maxNameW = Math.max(40, slot.btn().x - (this.cx + 38) - 8);
            g.text(this.font, this.font.plainSubstrByWidth(m.name(), maxNameW), this.cx + 34, ry + 7, PolyUI.TEXT_PRIMARY, true);
            g.text(this.font, this.font.plainSubstrByWidth("v" + m.version() + " • " + m.id(), maxNameW), this.cx + 34, ry + 18, PolyUI.TEXT_DIM, false);
            slot.btn().draw(g, this.font, mx, my, true, dt);
        }
        renderPager(g, mx, my, dt, this.modsPageText + " (" + this.modCountText + ")", Math.max(1, (int) Math.ceil(this.filteredMods.size() / (double) modsPerPage())));
    }

    private void renderHudTab(GuiGraphicsExtractor g, int mx, int my, float dt, LiteConfig cfg) {
        if (!this.toggleSlots.isEmpty()) drawToggle(g, this.toggleSlots.get(0), mx, my, dt);
        this.btnHudAlpha.draw(g, this.font, mx, my, true, dt);
        this.btnHudDrag.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, "Alpha " + cfg.hudBgAlpha, this.btnHudAlpha.x + this.btnHudAlpha.w / 2, this.btnHudAlpha.y + 7, PolyUI.TEXT_PRIMARY);

        boolean sf = this.activeSearchBox != null && this.activeSearchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, this.searchH, 6, PolyUI.INPUT_BG, sf ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 7, sf ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM);

        for (int i = 1; i < this.toggleSlots.size(); i++) drawToggle(g, this.toggleSlots.get(i), mx, my, dt);
        renderPager(g, mx, my, dt, this.hudPageText, Math.max(1, (int) Math.ceil(this.filteredHuds.size() / (double) (hudRowsPerCol() * 2))));
    }

    private void renderPacksTab(GuiGraphicsExtractor g, int mx, int my, float dt, LiteConfig cfg) {
        g.text(this.font, "Built-in Resource Packs", this.cx, this.cy + 2, PolyUI.AMBER, true);
        g.text(this.font, "Zoom & Gameplay Tweaks (rebind in Controls)", this.cx, this.cy + 74, PolyUI.TEXT_MUTED, true);
        for (int i = 0; i < this.toggleSlots.size(); i++) drawToggle(g, this.toggleSlots.get(i), mx, my, dt);
        this.btnZoomFov.draw(g, this.font, mx, my, true, dt);
        String fovTxt = "Zoom FOV: " + Math.round(cfg.zoomFovMultiplier * 100f) + "%";
        g.centeredText(this.font, fovTxt, this.btnZoomFov.x + this.btnZoomFov.w / 2, this.btnZoomFov.y + 8, PolyUI.ACCENT_HOVER);
    }

    private void renderClientTab(GuiGraphicsExtractor g, int mx, int my, float dt) {
        for (int i = 0; i < this.toggleSlots.size(); i++) drawToggle(g, this.toggleSlots.get(i), mx, my, dt);
        g.text(this.font, "Default Quickplay Server", this.cx, this.cy + 60, PolyUI.TEXT_MUTED, false);
        PolyUI.drawCard(g, this.qpX, this.qpY, this.qpW, this.qpH, 6, PolyUI.INPUT_BG, this.qpBox != null && this.qpBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);

        g.text(this.font, "Microsoft Azure Client ID (Official Login)", this.cx, this.cy + 102, PolyUI.TEXT_MUTED, false);
        PolyUI.drawCard(g, this.msX, this.msY, this.msW, this.msH, 6, PolyUI.INPUT_BG, this.msBox != null && this.msBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);

        this.btnAccounts.draw(g, this.font, mx, my, true, dt);
        this.btnRefreshSkins.draw(g, this.font, mx, my, true, dt);
    }

    private void renderPager(GuiGraphicsExtractor g, int mx, int my, float dt, String label, int totalPages) {
        if (totalPages <= 1) return;
        this.btnPrev.draw(g, this.font, mx, my, true, dt);
        this.btnNext.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, label, this.cx + this.cw / 2, this.contentBottom - 14, PolyUI.TEXT_MUTED);
    }

    private void drawToggle(GuiGraphicsExtractor g, ToggleSlot t, int mx, int my, float dt) {
        boolean on = t.getter.get();
        boolean hov = t.hit(mx, my);
        float speed = Math.min(1.0f, dt * 15.0f);
        t.knob += ((on ? 1.0f : 0.0f) - t.knob) * speed;
        t.hover += ((hov ? 1.0f : 0.0f) - t.hover) * speed;

        int bg = PolyUI.lerpColor(on ? PolyUI.withAlpha(t.accent, 0x22) : PolyUI.CARD_BG, PolyUI.CARD_HOVER, t.hover * 0.7f);
        int bd = PolyUI.lerpColor(on ? PolyUI.withAlpha(t.accent, 0x70) : PolyUI.BORDER, on ? t.accent : PolyUI.BORDER_HOVER, t.hover);
        PolyUI.drawCard(g, t.x, t.y, t.w, t.h, 6, bg, bd, PolyUI.SHEEN, false);

        int sw = 26, sh = 12, sx = t.x + t.w - sw - 6, sy = t.y + (t.h - sh) / 2;
        int trackBg = PolyUI.lerpColor(PolyUI.INPUT_BG, t.accent, t.knob);
        PolyUI.roundedFill(g, sx, sy, sw, sh, 6, trackBg);
        PolyUI.roundedOutline(g, sx, sy, sw, sh, 6, on ? t.accent : PolyUI.BORDER_HOVER);
        int kx = sx + 2 + Math.round(t.knob * 14.0f);
        PolyUI.roundedFill(g, kx, sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);

        String txt = this.font.plainSubstrByWidth(t.label, Math.max(20, sx - t.x - 12));
        g.text(this.font, txt, t.x + 8, t.y + (t.h - 8) / 2, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (super.mouseClicked(event, doubleClick)) return true;
        if (this.activeSearchBox != null && !hit(mx, my, this.searchX, this.searchY, this.searchW, this.searchH)) this.activeSearchBox.setFocused(false);
        if (this.qpBox != null && !hit(mx, my, this.qpX, this.qpY, this.qpW, this.qpH)) this.qpBox.setFocused(false);
        if (this.msBox != null && !hit(mx, my, this.msX, this.msY, this.msW, this.msH)) this.msBox.setFocused(false);
        if (event.button() != 0) return false;

        if (this.btnClose.hit(mx, my)) { onClose(); return true; }
        if (this.btnEditHud.hit(mx, my)) { this.minecraft.gui.setScreen(new HudEditorScreen(this)); return true; }

        int tx = this.boxX + 8, tw = this.sidebarW - 16;
        for (int i = 0; i < 4; i++) if (hit(mx, my, tx, this.tabY[i], tw, 24)) { switchTab(Tab.values()[i]); return true; }

        for (int i = 0; i < this.toggleSlots.size(); i++) {
            ToggleSlot t = this.toggleSlots.get(i);
            if (t.hit(mx, my)) { t.onToggle.run(); return true; }
        }

        LiteConfig cfg = LiteConfig.get();
        if (this.currentTab == Tab.MODS) {
            if (this.btnLibs.hit(mx, my)) { this.showLibs = !this.showLibs; this.modsPage = 0; filterMods(); rebuildModSlots(); return true; }
            if (this.btnPrev.enabled && this.btnPrev.hit(mx, my)) { this.modsPage--; rebuildModSlots(); return true; }
            if (this.btnNext.enabled && this.btnNext.hit(mx, my)) { this.modsPage++; rebuildModSlots(); return true; }
            for (int i = 0; i < this.modBtnSlots.size(); i++) {
                ActionSlot slot = this.modBtnSlots.get(i);
                if (slot.btn().enabled && slot.btn().hit(mx, my)) {
                    ModEntry m = slot.mod();
                    if (m.id().equals("liteclient")) switchTab(Tab.HUD);
                    else {
                        Screen ns = m.hasNative() ? ModMenuBridge.createNativeScreen(m.id(), this) : null;
                        if (ns != null) this.minecraft.gui.setScreen(ns);
                        else if (!m.files().isEmpty()) this.minecraft.gui.setScreen(new ModFileConfigScreen(this, m.name(), m.files()));
                    }
                    return true;
                }
            }
        } else if (this.currentTab == Tab.HUD) {
            if (this.btnHudAlpha.hit(mx, my)) { cfg.hudBgAlpha = (cfg.hudBgAlpha + 30) % 270; if (cfg.hudBgAlpha > 255) cfg.hudBgAlpha = 0; LiteConfig.save(); return true; }
            if (this.btnHudDrag.hit(mx, my)) { this.minecraft.gui.setScreen(new HudEditorScreen(this)); return true; }
            if (this.btnPrev.enabled && this.btnPrev.hit(mx, my)) { this.hudPage--; rebuildHudSlots(cfg); return true; }
            if (this.btnNext.enabled && this.btnNext.hit(mx, my)) { this.hudPage++; rebuildHudSlots(cfg); return true; }
        } else if (this.currentTab == Tab.PACKS) {
            if (this.btnZoomFov.hit(mx, my)) { cfg.zoomFovMultiplier = cfg.zoomFovMultiplier <= 0.16f ? 0.50f : (cfg.zoomFovMultiplier - 0.10f); LiteConfig.save(); return true; }
        } else if (this.currentTab == Tab.CLIENT) {
            if (this.btnAccounts.hit(mx, my)) { this.minecraft.gui.setScreen(new AccountSwitcherScreen(this)); return true; }
            if (this.btnRefreshSkins.hit(mx, my)) { ElyBySkinManager.clearCache(); ElyBySkinManager.prefetch(this.minecraft.getUser().getName()); return true; }
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        return super.keyPressed(event);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { this.minecraft.gui.setScreen(this.parent); }
}
