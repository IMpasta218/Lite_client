package com.liteclient.gui;

import com.liteclient.compat.HotwireBridge;
import com.liteclient.compat.ModMenuBridge;
import com.liteclient.config.ModToggleManager;
import com.liteclient.config.LiteConfig;
import com.liteclient.config.ModConfigFiles;
import com.liteclient.config.PackManager;
import com.liteclient.config.ProfileManager;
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
    public enum Tab { MODS, HUD, PACKS, OVERLAYS, PROFILES, MUSIC, CLIENT }
    private record ModEntry(String id, String name, String version, String nameLower, String idLower, String glyph, boolean hasNative, List<Path> files, boolean loadedNow, Path jarPath, boolean canToggle) {}

    private static final int HEADER_H = 38, MOD_ROW_H = 32, MOD_GAP = 5, HUD_ROW_H = 24, HUD_GAP = 5, PROF_ROW_H = 30, PROF_GAP = 5;
    private final Screen parent;
    private Tab currentTab = Tab.MODS;
    private String modSearch = "", hudSearch = "", profileDraft = "", profileStatus = "";
    private boolean showLibs = false, modsLoaded = false, packFb, packCo, packCw;
    private int modsPage = 0, hudPage = 0, profPage = 0, dragOverlay = -1;

    private final List<ModEntry> allMods = new ArrayList<>();
    private final List<ModEntry> filteredMods = new ArrayList<>();
    private final List<LiteHudRenderer.HudModuleInfo> filteredHuds = new ArrayList<>();
    private final List<ProfileSlot> profileSlots = new ArrayList<>();
    private String modCountText = "0", modsPageText = "", hudPageText = "", profPageText = "";

    private long lastFrameNs = 0L;
    private int boxX, boxY, boxW, boxH, sidebarW, cx, cy, cw, contentBottom;
    private int searchX, searchY, searchW, searchH, qpX, qpY, qpW, qpH, msX, msY, msW, msH;
    private int b1X, b1Y, b1W, b2X, b2Y, b2W, pnX, pnY, pnW;
    private int fireY, shieldY, ovSlH = 28;
    private EditBox activeSearchBox, qpBox, msBox, bind1Box, bind2Box, profileBox;

    private final PolyUI.Btn btnHandPose = new PolyUI.Btn("Hand Pose", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnTextures = new PolyUI.Btn("Textures", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnScripts = new PolyUI.Btn("Scripts", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnEditHud = new PolyUI.Btn("Edit HUD", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnClose = new PolyUI.Btn("Close", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnPrev = new PolyUI.Btn("< Prev", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnNext = new PolyUI.Btn("Next >", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLibs = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnGetMods = new PolyUI.Btn("+ Get Mods", PolyUI.Btn.PRIMARY);
    private String modSwitchStatus = "";
    private final PolyUI.Btn btnHudAlpha = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnHudDrag = new PolyUI.Btn("Drag Layout", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnZoomFov = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnPhotoRes = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnGallery = new PolyUI.Btn("Open Screenshot Gallery", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnChatLimit = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnClearChat = new PolyUI.Btn("Clear Chat Now", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnSaveProfile = new PolyUI.Btn("+ Save", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnServerRules = new PolyUI.Btn("Server IPs", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnAccounts = new PolyUI.Btn("Account Switcher", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnRefreshSkins = new PolyUI.Btn("Refresh Ely.by Skins", PolyUI.Btn.GHOST);

    private static final String[] TAB_LABELS = {"Mods", "HUD", "Packs & QoL", "Overlays & Chat", "Profiles", "Music", "Client & UI"};
    private final LiteMusicTab musicTab = new LiteMusicTab();
    public void addInput(EditBox b) { this.addRenderableWidget(b); }
    private static final int[] TAB_COLORS = {PolyUI.ACCENT_HOVER, PolyUI.SKY, PolyUI.AMBER, PolyUI.VIOLET, PolyUI.GREEN, PolyUI.SKY, PolyUI.ACCENT_HOVER};
    private final int[] tabY = new int[7];
    private final float[] tabHover = new float[7];
    private final List<ActionSlot> modBtnSlots = new ArrayList<>();
    private final List<ToggleSlot> toggleSlots = new ArrayList<>();

    public OneMenuScreen(Screen parent) { super(Component.literal("LiteMenu")); this.parent = parent; }

    @Override
    protected void init() {
        TAB_LABELS[1] = "HUD (" + LiteHudRenderer.MODULES.size() + ")";
        this.boxW = Math.min(580, this.width - 18); this.boxH = Math.min(346, this.height - 18);
        this.boxX = (this.width - this.boxW) / 2; this.boxY = (this.height - this.boxH) / 2;
        this.sidebarW = this.boxW >= 430 ? 128 : 98;
        this.cx = this.boxX + this.sidebarW + 12; this.cy = this.boxY + HEADER_H + 10;
        this.cw = this.boxW - this.sidebarW - 24; this.contentBottom = this.boxY + this.boxH - 12;

        setRect(this.btnClose, this.boxX + this.boxW - 60, this.boxY + 8, 50, 22);
        setRect(this.btnEditHud, this.boxX + this.boxW - 134, this.boxY + 8, 68, 22);
        setRect(this.btnScripts, this.btnEditHud.x - 60, this.boxY + 8, 54, 22);
        setRect(this.btnTextures, this.btnScripts.x - 60, this.boxY + 8, 54, 22);
        setRect(this.btnHandPose, this.btnTextures.x - 66, this.boxY + 8, 60, 22);
        for (int i = 0; i < 7; i++) this.tabY[i] = this.boxY + HEADER_H + 12 + i * 28;

        this.activeSearchBox = null; this.qpBox = null; this.msBox = null;
        this.bind1Box = null; this.bind2Box = null; this.profileBox = null;
        this.toggleSlots.clear(); this.modBtnSlots.clear(); this.profileSlots.clear();

        if (!this.modsLoaded) reloadModsCache();
        refreshPackFlags(); filterMods(); filterHuds();

        LiteConfig cfg = LiteConfig.get();
        switch (this.currentTab) {
            case MODS -> initModsTab();
            case HUD -> initHudTab(cfg);
            case PACKS -> initPacksTab(cfg);
            case OVERLAYS -> initOverlaysTab(cfg);
            case PROFILES -> initProfilesTab();
            case MUSIC -> this.musicTab.init(this, this.font, this.cx, this.cy, this.cw, this.contentBottom);
            case CLIENT -> initClientTab(cfg);
        }
    }

    private void switchTab(Tab next) { if (this.currentTab != next) { this.currentTab = next; this.rebuildWidgets(); } }

    private void initModsTab() {
        int getW = 74, libW = 66;
        this.searchX = this.cx; this.searchY = this.cy; this.searchW = Math.max(60, this.cw - libW - getW - 10); this.searchH = 22;
        this.activeSearchBox = makeInput(this.searchX + 20, this.searchY + 7, this.searchW - 26, 48, "Search mods...", this.modSearch);
        this.activeSearchBox.setResponder(q -> { this.modSearch = q == null ? "" : q; this.modsPage = 0; filterMods(); rebuildModSlots(); });
        this.addRenderableWidget(this.activeSearchBox);
        setRect(this.btnLibs, this.searchX + this.searchW + 5, this.cy, libW, 22);
        setRect(this.btnGetMods, this.btnLibs.x + libW + 5, this.cy, getW, 22);
        rebuildModSlots();
    }

    private void initHudTab(LiteConfig cfg) {
        int third = (this.cw - 12) / 3;
        this.toggleSlots.add(new ToggleSlot(this.cx, this.cy, third, 22, "HUD", PolyUI.SKY, () -> cfg.hudEnabled, () -> { cfg.hudEnabled = !cfg.hudEnabled; LiteConfig.save(); }));
        setRect(this.btnHudAlpha, this.cx + third + 6, this.cy, third, 22);
        setRect(this.btnHudDrag, this.cx + (third + 6) * 2, this.cy, this.cw - (third + 6) * 2, 22);
        this.searchX = this.cx; this.searchY = this.cy + 28; this.searchW = this.cw; this.searchH = 22;
        this.activeSearchBox = makeInput(this.searchX + 20, this.searchY + 7, this.searchW - 26, 32, "Search HUDs (fps, cps, armor...)", this.hudSearch);
        this.activeSearchBox.setResponder(q -> { this.hudSearch = q == null ? "" : q; this.hudPage = 0; filterHuds(); rebuildHudSlots(cfg); });
        this.addRenderableWidget(this.activeSearchBox);
        rebuildHudSlots(cfg);
    }

    private void initPacksTab(LiteConfig cfg) {
        int half = (this.cw - 8) / 2, y = this.cy + 14;
        this.toggleSlots.add(new ToggleSlot(this.cx, y, this.cw, 24, "Fullbright (Built-in Pack)", PolyUI.AMBER, () -> this.packFb, () -> { PackManager.togglePack("fullbright", false); refreshPackFlags(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx, y + 29, half, 24, "Clear Overlays", PolyUI.SKY, () -> this.packCo, () -> { PackManager.togglePack("clear_overlays", true); refreshPackFlags(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, y + 29, this.cw - half - 8, 24, "Clear Weather", PolyUI.SKY, () -> this.packCw, () -> { PackManager.togglePack("clear_weather", true); refreshPackFlags(); }));
        int qy = y + 72;
        this.toggleSlots.add(new ToggleSlot(this.cx, qy, half, 24, "Zoom Key", PolyUI.ACCENT_HOVER, () -> cfg.zoomEnabled, () -> { cfg.zoomEnabled = !cfg.zoomEnabled; LiteConfig.save(); }));
        setRect(this.btnZoomFov, this.cx + half + 8, qy, this.cw - half - 8, 24);
        this.toggleSlots.add(new ToggleSlot(this.cx, qy + 29, half, 24, "Hide Potion Swirls", PolyUI.VIOLET, () -> cfg.hidePotionSwirls, () -> { cfg.hidePotionSwirls = !cfg.hidePotionSwirls; LiteConfig.save(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, qy + 29, this.cw - half - 8, 24, "Toggle Sprint", PolyUI.GREEN, () -> cfg.toggleSprint, () -> { cfg.toggleSprint = !cfg.toggleSprint; LiteConfig.save(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx, qy + 58, this.cw, 24, "Compact Durability Tooltip", PolyUI.ACCENT_HOVER, () -> cfg.compactDurabilityTooltip, () -> { cfg.compactDurabilityTooltip = !cfg.compactDurabilityTooltip; LiteConfig.save(); }));
        int py = qy + 100;
        this.toggleSlots.add(new ToggleSlot(this.cx, py, half, 22, "Photo FX (Bloom)", PolyUI.AMBER, () -> cfg.photoFxEnabled, () -> { cfg.photoFxEnabled = !cfg.photoFxEnabled; LiteConfig.save(); }));
        setRect(this.btnPhotoRes, this.cx + half + 8, py, this.cw - half - 8, 22);
        this.toggleSlots.add(new ToggleSlot(this.cx, py + 26, half, 22, "Hide HUD in Photo", PolyUI.SKY, () -> cfg.photoHideHud, () -> { cfg.photoHideHud = !cfg.photoHideHud; LiteConfig.save(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, py + 26, this.cw - half - 8, 22, "Enhance Vanilla F2", PolyUI.GREEN, () -> cfg.photoHookF2, () -> { cfg.photoHookF2 = !cfg.photoHookF2; LiteConfig.save(); }));
        setRect(this.btnGallery, this.cx, py + 54, this.cw, 22);
    }

    private void initOverlaysTab(LiteConfig cfg) {
        this.fireY = this.cy + 14; this.shieldY = this.fireY + this.ovSlH + 6;
        int chatY = this.shieldY + this.ovSlH + 18, half = (this.cw - 8) / 2;
        this.toggleSlots.add(new ToggleSlot(this.cx, chatY, half, 22, "Poly+ Chat & Emojis", PolyUI.ACCENT_HOVER, () -> cfg.chatPolyStyle, () -> { cfg.chatPolyStyle = !cfg.chatPolyStyle; LiteConfig.save(); }));
        setRect(this.btnChatLimit, this.cx + half + 8, chatY, this.cw - half - 8, 22);

        this.b1X = this.cx; this.b1Y = chatY + 38; this.b1W = half;
        this.bind1Box = makeInput(this.b1X + 8, this.b1Y + 7, this.b1W - 14, 48, "Quick Chat 1 (e.g. gg)", cfg.chatBind1);
        this.bind1Box.setResponder(v -> { cfg.chatBind1 = v == null ? "" : v; LiteConfig.save(); });
        this.addRenderableWidget(this.bind1Box);

        this.b2X = this.cx + half + 8; this.b2Y = this.b1Y; this.b2W = this.cw - half - 8;
        this.bind2Box = makeInput(this.b2X + 8, this.b2Y + 7, this.b2W - 14, 48, "Quick Chat 2 (e.g. /hub)", cfg.chatBind2);
        this.bind2Box.setResponder(v -> { cfg.chatBind2 = v == null ? "" : v; LiteConfig.save(); });
        this.addRenderableWidget(this.bind2Box);

        this.toggleSlots.add(new ToggleSlot(this.cx, this.b1Y + 30, half, 22, "Compact Chat", PolyUI.GREEN, () -> cfg.compactChat, () -> { cfg.compactChat = !cfg.compactChat; LiteConfig.save(); }));
        setRect(this.btnClearChat, this.cx + half + 8, this.b1Y + 30, this.cw - half - 8, 22);
        this.toggleSlots.add(new ToggleSlot(this.cx, this.b1Y + 57, half, 22, "Tab Ping (ms)", PolyUI.GREEN, () -> cfg.tabNumericPing, () -> { cfg.tabNumericPing = !cfg.tabNumericPing; LiteConfig.save(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, this.b1Y + 57, this.cw - half - 8, 22, "Chat Timestamps", PolyUI.SKY, () -> cfg.chatTimestamps, () -> { cfg.chatTimestamps = !cfg.chatTimestamps; LiteConfig.save(); }));
    }

    private void initProfilesTab() {
        int saveW = 58, srvW = 74;
        this.pnX = this.cx; this.pnY = this.cy + 18; this.pnW = this.cw - saveW - srvW - 10;
        this.profileBox = makeInput(this.pnX + 8, this.pnY + 7, this.pnW - 14, 24, "New profile name...", this.profileDraft);
        this.profileBox.setResponder(v -> this.profileDraft = v == null ? "" : v);
        this.addRenderableWidget(this.profileBox);
        setRect(this.btnSaveProfile, this.pnX + this.pnW + 5, this.pnY, saveW, 22);
        setRect(this.btnServerRules, this.btnSaveProfile.x + saveW + 5, this.pnY, srvW, 22);
        rebuildProfileSlots();
    }

    private void initClientTab(LiteConfig cfg) {
        int half = (this.cw - 8) / 2;
        this.toggleSlots.add(new ToggleSlot(this.cx, this.cy, half, 24, "Low-Spec Mode", PolyUI.SKY, () -> cfg.lowSpecMode, () -> { cfg.lowSpecMode = !cfg.lowSpecMode; LiteConfig.save(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, this.cy, this.cw - half - 8, 24, "Custom Title Screen", PolyUI.ACCENT_HOVER, () -> cfg.customTitleScreen, () -> { cfg.customTitleScreen = !cfg.customTitleScreen; LiteConfig.save(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx, this.cy + 29, half, 24, "Ely.by Skins", PolyUI.VIOLET, () -> cfg.elyBySkinsEnabled, () -> { cfg.elyBySkinsEnabled = !cfg.elyBySkinsEnabled; LiteConfig.save(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx + half + 8, this.cy + 29, this.cw - half - 8, 24, "Ely.by For All", PolyUI.VIOLET, () -> cfg.elyBySkinsForAll, () -> { cfg.elyBySkinsForAll = !cfg.elyBySkinsForAll; LiteConfig.save(); }));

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
        this.toggleSlots.add(new ToggleSlot(this.cx, this.cy + 209, this.cw, 24, "Global PolyUI Widgets (All Mods)", PolyUI.ACCENT_HOVER, () -> cfg.globalPolyUi, () -> { cfg.globalPolyUi = !cfg.globalPolyUi; LiteConfig.save(); }));
        this.toggleSlots.add(new ToggleSlot(this.cx, this.cy + 180, this.cw, 24, "Still Title Panorama", PolyUI.SKY, () -> cfg.titleStillPano, () -> { cfg.titleStillPano = !cfg.titleStillPano; LiteConfig.save(); }));
    }

    private EditBox makeInput(int x, int y, int w, int maxLen, String hint, String value) {
        EditBox box = new EditBox(this.font, x, y, Math.max(30, w), 12, Component.literal(hint));
        box.setBordered(false); box.setMaxLength(maxLen); box.setTextColor(PolyUI.TEXT_PRIMARY);
        box.setHint(Component.literal(hint)); box.setValue(value == null ? "" : value);
        return box;
    }

    private void refreshPackFlags() {
        this.packFb = PackManager.isFullbrightActive();
        this.packCo = PackManager.isPackEnabled("clear_overlays");
        this.packCw = PackManager.isPackEnabled("clear_weather");
    }

    private void reloadModsCache() {
        this.modsLoaded = true; this.allMods.clear();
        for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
            ModMetadata meta = c.getMetadata(); String id = meta.getId();
            String name = meta.getName() != null && !meta.getName().isEmpty() ? meta.getName() : id;
            Path jar = ModToggleManager.findActiveJar(id);
            boolean canTog = !ModToggleManager.isProtected(id) && (jar != null || HotwireBridge.isLiveSwitchable(id));
            this.allMods.add(new ModEntry(id, name, meta.getVersion().getFriendlyString(),
                    name.toLowerCase(Locale.ROOT), id.toLowerCase(Locale.ROOT),
                    String.valueOf(Character.toUpperCase(name.charAt(0))),
                    ModMenuBridge.hasNativeScreen(id), id.equals("liteclient") ? List.of() : ModConfigFiles.findForMod(id),
                    true, jar, canTog));
        }
        for (ModToggleManager.DisabledMod dm : ModToggleManager.listDisabledMods()) {
            this.allMods.add(new ModEntry(dm.id(), dm.name(), dm.version(),
                    dm.name().toLowerCase(Locale.ROOT), dm.id().toLowerCase(Locale.ROOT),
                    String.valueOf(Character.toUpperCase(dm.name().charAt(0))),
                    false, List.of(), false, dm.jarPath(), true));
        }
        this.allMods.sort(Comparator.comparing((ModEntry m) -> !m.id().equals("liteclient")).thenComparing(m -> !m.hasNative() && m.files().isEmpty()).thenComparing(ModEntry::name, String.CASE_INSENSITIVE_ORDER));
    }

    private static boolean isLibraryId(String id) {
        return id.equals("java") || id.equals("minecraft") || id.equals("fabricloader") || id.equals("fabric-api") || id.startsWith("fabric-") || id.equals("mixinextras");
    }

    private void filterMods() {
        String q = this.modSearch.toLowerCase(Locale.ROOT).trim(); this.filteredMods.clear();
        for (ModEntry m : this.allMods) {
            if (!this.showLibs && isLibraryId(m.id())) continue;
            if (q.isEmpty() || m.nameLower().contains(q) || m.idLower().contains(q)) this.filteredMods.add(m);
        }
        this.modCountText = String.valueOf(this.filteredMods.size());
    }

    private void filterHuds() {
        String q = this.hudSearch.toLowerCase(Locale.ROOT).trim(); this.filteredHuds.clear();
        for (LiteHudRenderer.HudModuleInfo m : LiteHudRenderer.MODULES) {
            if (q.isEmpty() || m.displayName().toLowerCase(Locale.ROOT).contains(q) || m.id().toLowerCase(Locale.ROOT).contains(q)) this.filteredHuds.add(m);
        }
    }

    private int modsPerPage() { return Math.max(3, (this.contentBottom - 26 - (this.cy + 30)) / (MOD_ROW_H + MOD_GAP)); }
    private int hudRowsPerCol() { return Math.max(3, (this.contentBottom - 26 - (this.cy + 58)) / (HUD_ROW_H + HUD_GAP)); }

    private void rebuildModSlots() {
        this.modBtnSlots.clear();
        int perPage = modsPerPage(), totalPages = Math.max(1, (int) Math.ceil(this.filteredMods.size() / (double) perPage));
        this.modsPage = Math.max(0, Math.min(this.modsPage, totalPages - 1));
        this.modsPageText = "Page " + (this.modsPage + 1) + " / " + totalPages;
        int s = this.modsPage * perPage, e = Math.min(this.filteredMods.size(), s + perPage), top = this.cy + 30;
        for (int i = s; i < e; i++) {
            ModEntry m = this.filteredMods.get(i);
            int ry = top + (i - s) * (MOD_ROW_H + MOD_GAP);
            boolean self = m.id().equals("liteclient"), ok = self || m.hasNative() || !m.files().isEmpty();
            String lbl = self ? "Configure" : (m.hasNative() ? "Configure" : (!m.files().isEmpty() ? "Edit File" : "No Config"));
            PolyUI.Btn b = new PolyUI.Btn(lbl, (self || m.hasNative()) ? PolyUI.Btn.PRIMARY : PolyUI.Btn.GHOST);
            b.enabled = m.loadedNow() && ok; setRect(b, this.cx + this.cw - (m.canToggle() ? 102 : 76), ry + 5, 64, 22);
            this.modBtnSlots.add(new ActionSlot(m, b));
        }
        layoutPager(totalPages, this.modsPage);
    }

    private void rebuildHudSlots(LiteConfig cfg) {
        this.toggleSlots.subList(1, this.toggleSlots.size()).clear();
        int rowsCol = hudRowsPerCol(), perPage = rowsCol * 2, totalPages = Math.max(1, (int) Math.ceil(this.filteredHuds.size() / (double) perPage));
        this.hudPage = Math.max(0, Math.min(this.hudPage, totalPages - 1));
        this.hudPageText = "Page " + (this.hudPage + 1) + " / " + totalPages;
        int s = this.hudPage * perPage, e = Math.min(this.filteredHuds.size(), s + perPage), top = this.cy + 58, colW = (this.cw - 8) / 2;
        for (int i = s; i < e; i++) {
            LiteHudRenderer.HudModuleInfo m = this.filteredHuds.get(i); int rel = i - s;
            LiteConfig.HudWidgetConfig wc = cfg.widget(m.id());
            this.toggleSlots.add(new ToggleSlot(this.cx + (rel / rowsCol) * (colW + 8), top + (rel % rowsCol) * (HUD_ROW_H + HUD_GAP), colW, HUD_ROW_H, m.displayName(), PolyUI.GREEN, () -> wc.enabled, () -> { wc.enabled = !wc.enabled; LiteConfig.save(); }));
        }
        layoutPager(totalPages, this.hudPage);
    }

    private void rebuildProfileSlots() {
        this.profileSlots.clear();
        List<String> names = ProfileManager.listProfiles();
        int top = this.pnY + 30, perPage = Math.max(3, (this.contentBottom - 26 - top) / (PROF_ROW_H + PROF_GAP));
        int totalPages = Math.max(1, (int) Math.ceil(names.size() / (double) perPage));
        this.profPage = Math.max(0, Math.min(this.profPage, totalPages - 1));
        this.profPageText = "Page " + (this.profPage + 1) + " / " + totalPages;
        int s = this.profPage * perPage, e = Math.min(names.size(), s + perPage);
        for (int i = s; i < e; i++) {
            String n = names.get(i);
            int ry = top + (i - s) * (PROF_ROW_H + PROF_GAP);
            PolyUI.Btn load = new PolyUI.Btn("Load", PolyUI.Btn.PRIMARY); setRect(load, this.cx + this.cw - 122, ry + 4, 42, 22);
            PolyUI.Btn save = new PolyUI.Btn("Save", PolyUI.Btn.GHOST); setRect(save, this.cx + this.cw - 76, ry + 4, 38, 22);
            PolyUI.Btn del = new PolyUI.Btn("Del", PolyUI.Btn.DANGER_STYLE); setRect(del, this.cx + this.cw - 34, ry + 4, 30, 22);
            this.profileSlots.add(new ProfileSlot(n, ry, load, save, del));
        }
        layoutPager(totalPages, this.profPage);
    }

    private void layoutPager(int totalPages, int cur) {
        int fy = this.contentBottom - 20;
        setRect(this.btnPrev, this.cx, fy, 62, 20); setRect(this.btnNext, this.cx + this.cw - 62, fy, 62, 20);
        this.btnPrev.enabled = totalPages > 1 && cur > 0; this.btnNext.enabled = totalPages > 1 && cur < totalPages - 1;
    }

    private void setOverlayFromMouse(int idx, double mx) {
        float t = (float) Math.max(0.0, Math.min(1.0, (mx - (this.cx + 8)) / Math.max(1.0, this.cw - 16)));
        float snapped = Math.round(t * 20.0f) / 20.0f;
        if (idx == 0) LiteConfig.get().lowFireOffset = snapped;
        else LiteConfig.get().lowShieldOffset = snapped;
    }

    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    @FunctionalInterface private interface BoolGet { boolean get(); }
    private record ActionSlot(ModEntry mod, PolyUI.Btn btn) {}
    private record ProfileSlot(String name, int y, PolyUI.Btn load, PolyUI.Btn save, PolyUI.Btn del) {}
    private static final class ToggleSlot {
        final int x, y, w, h, accent; final String label; final BoolGet getter; final Runnable onToggle; float knob, hover = 0.0f;
        ToggleSlot(int x, int y, int w, int h, String l, int a, BoolGet g, Runnable t) { this.x = x; this.y = y; this.w = w; this.h = h; this.label = l; this.accent = a; this.getter = g; this.onToggle = t; this.knob = g.get() ? 1.0f : 0.0f; }
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float d) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1e9f);
        this.lastFrameNs = now;
        LiteConfig cfg = LiteConfig.get();
        g.fill(0, 0, this.width, this.height, cfg.lowSpecMode ? 0xBB05070C : 0x9005070C);
        PolyUI.drawCard(g, this.boxX, this.boxY, this.boxW, this.boxH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.fill(this.boxX + 1, this.boxY + HEADER_H, this.boxX + this.boxW - 1, this.boxY + HEADER_H + 1, PolyUI.BORDER);
        g.fill(this.boxX + this.sidebarW, this.boxY + HEADER_H + 1, this.boxX + this.sidebarW + 1, this.boxY + this.boxH - 1, PolyUI.BORDER);

        PolyUI.drawGlowDot(g, this.boxX + 14, this.boxY + 16, PolyUI.ACCENT);
        String brand = "LITECLIENT";
        g.text(this.font, brand, this.boxX + 24, this.boxY + 15, PolyUI.TEXT_PRIMARY, true);
        int pillX = this.boxX + 24 + this.font.width(brand) + 8;
        if (pillX + 54 < this.btnHandPose.x - 8) PolyUI.drawPill(g, this.font, pillX, this.boxY + 11, 16, "LiteMenu", PolyUI.ACCENT_HOVER, PolyUI.ACCENT_SOFT, PolyUI.withAlpha(PolyUI.ACCENT, 0x60));
        this.btnHandPose.draw(g, this.font, mx, my, true, dt); this.btnTextures.draw(g, this.font, mx, my, true, dt); this.btnScripts.draw(g, this.font, mx, my, true, dt); this.btnEditHud.draw(g, this.font, mx, my, true, dt); this.btnClose.draw(g, this.font, mx, my, true, dt);

        int tx = this.boxX + 8, tw = this.sidebarW - 16;
        for (int i = 0; i < 7; i++) {
            boolean active = this.currentTab.ordinal() == i, hov = hit(mx, my, tx, this.tabY[i], tw, 24);
            this.tabHover[i] += ((hov ? 1.0f : 0.0f) - this.tabHover[i]) * Math.min(1.0f, dt * 14.0f);
            int bg = active ? PolyUI.CARD_SELECTED : PolyUI.lerpColor(0x00181E2E, PolyUI.CARD_HOVER, this.tabHover[i]);
            int bd = active ? PolyUI.withAlpha(TAB_COLORS[i], 0x80) : (this.tabHover[i] > 0.1f ? PolyUI.BORDER : 0);
            PolyUI.drawCard(g, tx, this.tabY[i], tw, 24, 6, bg, bd, active ? PolyUI.SHEEN : 0, false);
            if (active) PolyUI.roundedFill(g, tx + 3, this.tabY[i] + 6, 2, 12, 1, TAB_COLORS[i]);
            PolyUI.drawGlowDot(g, tx + (active ? 10 : 8), this.tabY[i] + 9, active ? TAB_COLORS[i] : PolyUI.TEXT_DIM);
            g.text(this.font, this.font.plainSubstrByWidth(TAB_LABELS[i], tw - 22), tx + 19, this.tabY[i] + 8, active ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, active);
        }

        switch (this.currentTab) {
            case MODS -> renderModsTab(g, mx, my, dt);
            case HUD -> renderHudTab(g, mx, my, dt, cfg);
            case PACKS -> renderPacksTab(g, mx, my, dt, cfg);
            case OVERLAYS -> renderOverlaysTab(g, mx, my, dt, cfg);
            case PROFILES -> renderProfilesTab(g, mx, my, dt, cfg);
            case MUSIC -> this.musicTab.render(g, this.font, mx, my, dt);
            case CLIENT -> renderClientTab(g, mx, my, dt);
        }
        super.extractRenderState(g, mx, my, d);
    }

    private void renderModsTab(GuiGraphicsExtractor g, int mx, int my, float dt) {
        boolean sf = this.activeSearchBox != null && this.activeSearchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, this.searchH, 6, PolyUI.INPUT_BG, sf ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 7, sf ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM);
        this.btnLibs.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, this.showLibs ? "Libs: ON" : "Libs: OFF", this.btnLibs.x + this.btnLibs.w / 2, this.btnLibs.y + 7, this.showLibs ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_MUTED);
        this.btnGetMods.draw(g, this.font, mx, my, true, dt);
        int top = this.cy + 30;
        for (int i = 0; i < this.modBtnSlots.size(); i++) {
            ActionSlot slot = this.modBtnSlots.get(i); ModEntry m = slot.mod(); int ry = top + i * (MOD_ROW_H + MOD_GAP);
            int acc = m.id().equals("liteclient") ? PolyUI.ACCENT_HOVER : (m.hasNative() ? PolyUI.GREEN : (!m.files().isEmpty() ? PolyUI.SKY : PolyUI.TEXT_DIM));
            PolyUI.drawCard(g, this.cx, ry, this.cw, MOD_ROW_H, 6, PolyUI.CARD_BG, PolyUI.BORDER, PolyUI.SHEEN, false);
            PolyUI.drawCard(g, this.cx + 6, ry + 5, 22, 22, 5, PolyUI.withAlpha(acc, 0x24), PolyUI.withAlpha(acc, 0x70), 0, false);
            g.centeredText(this.font, m.glyph(), this.cx + 17, ry + 12, acc);
            int mw = Math.max(40, slot.btn().x - (this.cx + 38) - 8);
            g.text(this.font, this.font.plainSubstrByWidth(m.name(), mw), this.cx + 34, ry + 7, PolyUI.TEXT_PRIMARY, true);
            g.text(this.font, this.font.plainSubstrByWidth("v" + m.version() + " • " + m.id(), mw), this.cx + 34, ry + 18, PolyUI.TEXT_DIM, false);
            slot.btn().draw(g, this.font, mx, my, true, dt);
            if (m.canToggle()) {
                boolean on = ModToggleManager.isEnabledEffective(m.id(), m.loadedNow());
                boolean pend = ModToggleManager.hasPendingChange(m.id());
                int sx = this.cx + this.cw - 32, sy = ry + 10;
                int tc = pend ? PolyUI.AMBER : (on ? PolyUI.GREEN : PolyUI.BORDER_HOVER);
                PolyUI.roundedFill(g, sx, sy, 26, 12, 6, on ? tc : PolyUI.INPUT_BG);
                PolyUI.roundedOutline(g, sx, sy, 26, 12, 6, tc);
                PolyUI.roundedFill(g, sx + (on ? 16 : 2), sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
            }
        }
        String foot = !this.modSwitchStatus.isEmpty() ? this.modSwitchStatus : (this.modsPageText + " (" + this.modCountText + ")");
        renderPager(g, mx, my, dt, foot, Math.max(1, (int) Math.ceil(this.filteredMods.size() / (double) modsPerPage())));
    }

    private void renderHudTab(GuiGraphicsExtractor g, int mx, int my, float dt, LiteConfig cfg) {
        if (!this.toggleSlots.isEmpty()) drawToggle(g, this.toggleSlots.get(0), mx, my, dt);
        this.btnHudAlpha.draw(g, this.font, mx, my, true, dt); this.btnHudDrag.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, "Alpha " + cfg.hudBgAlpha, this.btnHudAlpha.x + this.btnHudAlpha.w / 2, this.btnHudAlpha.y + 7, PolyUI.TEXT_PRIMARY);
        boolean sf = this.activeSearchBox != null && this.activeSearchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, this.searchH, 6, PolyUI.INPUT_BG, sf ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 7, sf ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM);
        for (int i = 1; i < this.toggleSlots.size(); i++) drawToggle(g, this.toggleSlots.get(i), mx, my, dt);
        renderPager(g, mx, my, dt, this.hudPageText, Math.max(1, (int) Math.ceil(this.filteredHuds.size() / (double) (hudRowsPerCol() * 2))));
    }

    private void renderPacksTab(GuiGraphicsExtractor g, int mx, int my, float dt, LiteConfig cfg) {
        g.text(this.font, "Built-in Resource Packs", this.cx, this.cy + 2, PolyUI.AMBER, true);
        g.text(this.font, "Zoom & Gameplay Tweaks", this.cx, this.cy + 74, PolyUI.TEXT_MUTED, true);
        for (ToggleSlot t : this.toggleSlots) drawToggle(g, t, mx, my, dt);
        this.btnZoomFov.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, "Zoom FOV: " + Math.round(cfg.zoomFovMultiplier * 100f) + "%", this.btnZoomFov.x + this.btnZoomFov.w / 2, this.btnZoomFov.y + 8, PolyUI.ACCENT_HOVER);
        g.text(this.font, "Photo Studio (F9 Key)", this.cx, this.cy + 174, PolyUI.AMBER, true);
        this.btnPhotoRes.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, "Res: " + com.liteclient.hud.LitePhotoMode.resName(cfg.photoResMode), this.btnPhotoRes.x + this.btnPhotoRes.w / 2, this.btnPhotoRes.y + 7, PolyUI.SKY);
        this.btnGallery.draw(g, this.font, mx, my, true, dt);
    }

    private void renderOverlaysTab(GuiGraphicsExtractor g, int mx, int my, float dt, LiteConfig cfg) {
        g.text(this.font, "First-Person Overlays", this.cx, this.cy + 2, PolyUI.VIOLET, true);
        drawOvSlider(g, this.fireY, "Low Fire Height", cfg.lowFireOffset >= 0.99f ? "Hidden" : Math.round(cfg.lowFireOffset * 100f) + "% lower", cfg.lowFireOffset, PolyUI.AMBER, this.dragOverlay == 0 || hit(mx, my, this.cx, this.fireY, this.cw, this.ovSlH));
        drawOvSlider(g, this.shieldY, "Low Shield Height", Math.round(cfg.lowShieldOffset * 100f) + "% lower", cfg.lowShieldOffset, PolyUI.SKY, this.dragOverlay == 1 || hit(mx, my, this.cx, this.shieldY, this.cw, this.ovSlH));

        g.text(this.font, "Chat+ & Keybinds (Hold F3 + Clear Chat key)", this.cx, this.shieldY + this.ovSlH + 6, PolyUI.TEXT_MUTED, true);
        for (ToggleSlot t : this.toggleSlots) drawToggle(g, t, mx, my, dt);
        this.btnChatLimit.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, "History: " + cfg.chatHistoryLimit + " lines", this.btnChatLimit.x + this.btnChatLimit.w / 2, this.btnChatLimit.y + 7, PolyUI.SKY);

        g.text(this.font, "Quick Bind 1", this.b1X, this.b1Y - 10, PolyUI.TEXT_DIM, false);
        PolyUI.drawCard(g, this.b1X, this.b1Y, this.b1W, 22, 6, PolyUI.INPUT_BG, this.bind1Box != null && this.bind1Box.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        g.text(this.font, "Quick Bind 2", this.b2X, this.b2Y - 10, PolyUI.TEXT_DIM, false);
        PolyUI.drawCard(g, this.b2X, this.b2Y, this.b2W, 22, 6, PolyUI.INPUT_BG, this.bind2Box != null && this.bind2Box.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        this.btnClearChat.draw(g, this.font, mx, my, true, dt);
    }

    private void drawOvSlider(GuiGraphicsExtractor g, int y, String lbl, String val, float norm, int col, boolean hov) {
        PolyUI.drawCard(g, this.cx, y, this.cw, this.ovSlH, 6, hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, hov ? col : PolyUI.BORDER, PolyUI.SHEEN, false);
        g.text(this.font, lbl, this.cx + 8, y + 4, PolyUI.TEXT_PRIMARY, false);
        g.text(this.font, val, this.cx + this.cw - this.font.width(val) - 8, y + 4, col, false);
        int tx = this.cx + 8, tw = this.cw - 16, ty = y + 18;
        PolyUI.roundedFill(g, tx, ty, tw, 4, 2, PolyUI.INPUT_BG);
        int fw = norm <= 0.001f ? 0 : Math.max(4, Math.round(tw * norm));
        if (fw > 0) PolyUI.roundedFill(g, tx, ty, fw, 4, 2, col);
        PolyUI.roundedFill(g, Math.max(tx, Math.min(tx + tw - 6, tx + fw - 3)), ty - 2, 6, 8, 3, PolyUI.TEXT_PRIMARY);
    }

    private void renderProfilesTab(GuiGraphicsExtractor g, int mx, int my, float dt, LiteConfig cfg) {
        g.text(this.font, "Active: " + cfg.activeProfile, this.cx, this.cy + 4, PolyUI.GREEN, true);
        if (!this.profileStatus.isEmpty()) g.text(this.font, this.profileStatus, this.cx + this.cw - this.font.width(this.profileStatus), this.cy + 4, PolyUI.ACCENT_HOVER, false);
        PolyUI.drawCard(g, this.pnX, this.pnY, this.pnW, 22, 6, PolyUI.INPUT_BG, this.profileBox != null && this.profileBox.isFocused() ? PolyUI.GREEN : PolyUI.BORDER, 0, false);
        this.btnSaveProfile.draw(g, this.font, mx, my, true, dt);
        this.btnServerRules.draw(g, this.font, mx, my, true, dt);
        for (ProfileSlot ps : this.profileSlots) {
            boolean act = ps.name().equalsIgnoreCase(cfg.activeProfile);
            PolyUI.drawCard(g, this.cx, ps.y(), this.cw, PROF_ROW_H, 6, act ? PolyUI.CARD_SELECTED : PolyUI.CARD_BG, act ? PolyUI.GREEN : PolyUI.BORDER, PolyUI.SHEEN, act);
            PolyUI.drawGlowDot(g, this.cx + 9, ps.y() + 12, act ? PolyUI.GREEN : PolyUI.TEXT_DIM);
            g.text(this.font, this.font.plainSubstrByWidth(ps.name(), Math.max(30, ps.load().x - this.cx - 24)), this.cx + 19, ps.y() + 11, PolyUI.TEXT_PRIMARY, act);
            ps.load().draw(g, this.font, mx, my, true, dt); ps.save().draw(g, this.font, mx, my, true, dt); ps.del().draw(g, this.font, mx, my, true, dt);
        }
        int perPage = Math.max(3, (this.contentBottom - 26 - (this.pnY + 30)) / (PROF_ROW_H + PROF_GAP));
        renderPager(g, mx, my, dt, this.profPageText, Math.max(1, (int) Math.ceil(ProfileManager.listProfiles().size() / (double) perPage)));
    }

    private void renderClientTab(GuiGraphicsExtractor g, int mx, int my, float dt) {
        for (ToggleSlot t : this.toggleSlots) drawToggle(g, t, mx, my, dt);
        g.text(this.font, "Default Quickplay Server", this.cx, this.cy + 60, PolyUI.TEXT_MUTED, false);
        PolyUI.drawCard(g, this.qpX, this.qpY, this.qpW, this.qpH, 6, PolyUI.INPUT_BG, this.qpBox != null && this.qpBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        g.text(this.font, "Microsoft Azure Client ID (Official Login)", this.cx, this.cy + 102, PolyUI.TEXT_MUTED, false);
        PolyUI.drawCard(g, this.msX, this.msY, this.msW, this.msH, 6, PolyUI.INPUT_BG, this.msBox != null && this.msBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        this.btnAccounts.draw(g, this.font, mx, my, true, dt); this.btnRefreshSkins.draw(g, this.font, mx, my, true, dt);
    }

    private void renderPager(GuiGraphicsExtractor g, int mx, int my, float dt, String label, int totalPages) {
        if (totalPages <= 1) return;
        this.btnPrev.draw(g, this.font, mx, my, true, dt); this.btnNext.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, label, this.cx + this.cw / 2, this.contentBottom - 14, PolyUI.TEXT_MUTED);
    }

    private void drawToggle(GuiGraphicsExtractor g, ToggleSlot t, int mx, int my, float dt) {
        boolean on = t.getter.get(), hov = t.hit(mx, my); float sp = Math.min(1.0f, dt * 15.0f);
        t.knob += ((on ? 1.0f : 0.0f) - t.knob) * sp; t.hover += ((hov ? 1.0f : 0.0f) - t.hover) * sp;
        PolyUI.drawCard(g, t.x, t.y, t.w, t.h, 6, PolyUI.lerpColor(on ? PolyUI.withAlpha(t.accent, 0x22) : PolyUI.CARD_BG, PolyUI.CARD_HOVER, t.hover * 0.7f), PolyUI.lerpColor(on ? PolyUI.withAlpha(t.accent, 0x70) : PolyUI.BORDER, on ? t.accent : PolyUI.BORDER_HOVER, t.hover), PolyUI.SHEEN, false);
        int sw = 26, sh = 12, sx = t.x + t.w - sw - 6, sy = t.y + (t.h - sh) / 2;
        PolyUI.roundedFill(g, sx, sy, sw, sh, 6, PolyUI.lerpColor(PolyUI.INPUT_BG, t.accent, t.knob));
        PolyUI.roundedOutline(g, sx, sy, sw, sh, 6, on ? t.accent : PolyUI.BORDER_HOVER);
        PolyUI.roundedFill(g, sx + 2 + Math.round(t.knob * 14.0f), sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
        g.text(this.font, this.font.plainSubstrByWidth(t.label, Math.max(20, sx - t.x - 12)), t.x + 8, t.y + (t.h - 8) / 2, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean dbl) {
        double mx = event.x(), my = event.y();
        if (super.mouseClicked(event, dbl)) return true;
        if (this.activeSearchBox != null && !hit(mx, my, this.searchX, this.searchY, this.searchW, this.searchH)) this.activeSearchBox.setFocused(false);
        if (this.qpBox != null && !hit(mx, my, this.qpX, this.qpY, this.qpW, this.qpH)) this.qpBox.setFocused(false);
        if (this.msBox != null && !hit(mx, my, this.msX, this.msY, this.msW, this.msH)) this.msBox.setFocused(false);
        if (this.bind1Box != null && !hit(mx, my, this.b1X, this.b1Y, this.b1W, 22)) this.bind1Box.setFocused(false);
        if (this.bind2Box != null && !hit(mx, my, this.b2X, this.b2Y, this.b2W, 22)) this.bind2Box.setFocused(false);
        if (this.profileBox != null && !hit(mx, my, this.pnX, this.pnY, this.pnW, 22)) this.profileBox.setFocused(false);
        if (event.button() != 0) return false;
        if (this.btnClose.hit(mx, my)) { onClose(); return true; }
        if (this.btnHandPose.hit(mx, my)) { this.minecraft.gui.setScreen(new LiteHandPoseScreen(this)); return true; }
        if (this.btnTextures.hit(mx, my)) { this.minecraft.gui.setScreen(new LiteTextureEditorScreen(this)); return true; }
        if (this.btnScripts.hit(mx, my)) { this.minecraft.gui.setScreen(new LiteScriptsScreen(this)); return true; }
        if (this.btnEditHud.hit(mx, my)) { this.minecraft.gui.setScreen(new HudEditorScreen(this)); return true; }
        int tx = this.boxX + 8, tw = this.sidebarW - 16;
        for (int i = 0; i < 7; i++) if (hit(mx, my, tx, this.tabY[i], tw, 24)) { switchTab(Tab.values()[i]); return true; }
        for (ToggleSlot t : this.toggleSlots) if (t.hit(mx, my)) { t.onToggle.run(); return true; }

        LiteConfig cfg = LiteConfig.get();
        if (this.currentTab == Tab.MODS) {
            if (this.btnGetMods.hit(mx, my)) { this.minecraft.gui.setScreen(new LiteModBrowserScreen(this)); return true; }
            if (this.btnLibs.hit(mx, my)) { this.showLibs = !this.showLibs; this.modsPage = 0; filterMods(); rebuildModSlots(); return true; }
            if (this.btnPrev.enabled && this.btnPrev.hit(mx, my)) { this.modsPage--; rebuildModSlots(); return true; }
            if (this.btnNext.enabled && this.btnNext.hit(mx, my)) { this.modsPage++; rebuildModSlots(); return true; }
            int topM = this.cy + 30;
            for (int i = 0; i < this.modBtnSlots.size(); i++) {
                ActionSlot slot = this.modBtnSlots.get(i); ModEntry m = slot.mod();
                int ry = topM + i * (MOD_ROW_H + MOD_GAP);
                if (m.canToggle() && hit(mx, my, this.cx + this.cw - 34, ry + 6, 30, 20)) {
                    boolean nextOn = !ModToggleManager.isEnabledEffective(m.id(), m.loadedNow());
                    if (HotwireBridge.isLiveSwitchable(m.id())) {
                        this.modSwitchStatus = "Switching " + m.name() + "...";
                        HotwireBridge.toggleLive(m.id(), nextOn, msg -> { if (this.minecraft != null) this.minecraft.execute(() -> this.modSwitchStatus = msg); });
                    } else if (ModToggleManager.setStagedEnabled(m.id(), m.jarPath(), nextOn)) {
                        this.modSwitchStatus = m.name() + (nextOn ? " enabled (Restart)" : " disabled (Restart)");
                    }
                    return true;
                }
            }
            for (ActionSlot slot : this.modBtnSlots) if (slot.btn().enabled && slot.btn().hit(mx, my)) {
                ModEntry m = slot.mod();
                if (m.id().equals("liteclient")) switchTab(Tab.HUD);
                else { Screen ns = m.hasNative() ? ModMenuBridge.createNativeScreen(m.id(), this) : null; if (ns != null) this.minecraft.gui.setScreen(ns); else if (!m.files().isEmpty()) this.minecraft.gui.setScreen(new ModFileConfigScreen(this, m.name(), m.files())); }
                return true;
            }
        } else if (this.currentTab == Tab.HUD) {
            if (this.btnHudAlpha.hit(mx, my)) { cfg.hudBgAlpha = (cfg.hudBgAlpha + 30) % 270; if (cfg.hudBgAlpha > 255) cfg.hudBgAlpha = 0; LiteConfig.save(); return true; }
            if (this.btnHudDrag.hit(mx, my)) { this.minecraft.gui.setScreen(new HudEditorScreen(this)); return true; }
            if (this.btnPrev.enabled && this.btnPrev.hit(mx, my)) { this.hudPage--; rebuildHudSlots(cfg); return true; }
            if (this.btnNext.enabled && this.btnNext.hit(mx, my)) { this.hudPage++; rebuildHudSlots(cfg); return true; }
        } else if (this.currentTab == Tab.PACKS) {
            if (this.btnZoomFov.hit(mx, my)) { cfg.zoomFovMultiplier = cfg.zoomFovMultiplier <= 0.16f ? 0.50f : (cfg.zoomFovMultiplier - 0.10f); LiteConfig.save(); return true; }
            if (this.btnPhotoRes.hit(mx, my)) { cfg.photoResMode = (cfg.photoResMode + 1) % 4; LiteConfig.save(); return true; }
            if (this.btnGallery.hit(mx, my)) { this.minecraft.gui.setScreen(new LiteScreenshotsScreen(this)); return true; }
        } else if (this.currentTab == Tab.OVERLAYS) {
            if (hit(mx, my, this.cx, this.fireY, this.cw, this.ovSlH)) { this.dragOverlay = 0; setOverlayFromMouse(0, mx); return true; }
            if (hit(mx, my, this.cx, this.shieldY, this.cw, this.ovSlH)) { this.dragOverlay = 1; setOverlayFromMouse(1, mx); return true; }
            if (this.btnChatLimit.hit(mx, my)) { cfg.chatHistoryLimit = cfg.chatHistoryLimit >= 2000 ? 100 : (cfg.chatHistoryLimit >= 1000 ? 2000 : (cfg.chatHistoryLimit >= 500 ? 1000 : 500)); LiteConfig.save(); return true; }
            if (this.btnClearChat.hit(mx, my)) { if (this.minecraft != null) this.minecraft.gui.hud.getChat().clearMessages(false); return true; }
        } else if (this.currentTab == Tab.PROFILES) {
            if (this.btnServerRules.hit(mx, my)) { this.minecraft.gui.setScreen(new LiteServerProfilesScreen(this)); return true; }
            if (this.btnSaveProfile.hit(mx, my)) {
                String n = this.profileBox != null ? this.profileBox.getValue() : this.profileDraft;
                if (ProfileManager.saveProfile(n)) { this.profileDraft = ""; if (this.profileBox != null) this.profileBox.setValue(""); this.profileStatus = "Saved!"; rebuildProfileSlots(); }
                else this.profileStatus = "Enter name";
                return true;
            }
            if (this.btnPrev.enabled && this.btnPrev.hit(mx, my)) { this.profPage--; rebuildProfileSlots(); return true; }
            if (this.btnNext.enabled && this.btnNext.hit(mx, my)) { this.profPage++; rebuildProfileSlots(); return true; }
            for (ProfileSlot ps : this.profileSlots) {
                if (ps.load().hit(mx, my)) { if (ProfileManager.loadProfile(ps.name())) { this.profileStatus = "Loaded " + ps.name(); this.rebuildWidgets(); } return true; }
                if (ps.save().hit(mx, my)) { ProfileManager.saveProfile(ps.name()); this.profileStatus = "Updated " + ps.name(); return true; }
                if (ps.del().hit(mx, my)) { ProfileManager.deleteProfile(ps.name()); this.profileStatus = "Deleted " + ps.name(); rebuildProfileSlots(); return true; }
            }
        } else if (this.currentTab == Tab.MUSIC) {
            if (this.musicTab.mouseClicked(this.minecraft, mx, my)) return true;
        } else if (this.currentTab == Tab.CLIENT) {
            if (this.btnAccounts.hit(mx, my)) { this.minecraft.gui.setScreen(new AccountSwitcherScreen(this)); return true; }
            if (this.btnRefreshSkins.hit(mx, my)) { ElyBySkinManager.clearCache(); ElyBySkinManager.prefetch(this.minecraft.getUser().getName()); return true; }
        }
        return false;
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { if (this.currentTab == Tab.MUSIC && e.button() == 0 && this.musicTab.mouseDragged(e.x())) return true;
        if (this.dragOverlay >= 0 && e.button() == 0) { setOverlayFromMouse(this.dragOverlay, e.x()); return true; } return super.mouseDragged(e, dx, dy); }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (this.currentTab == Tab.MUSIC && this.musicTab.mouseReleased()) return true;
        if (this.dragOverlay >= 0) { this.dragOverlay = -1; LiteConfig.save(); return true; } return super.mouseReleased(e); }
    @Override public boolean keyPressed(KeyEvent event) { if (event.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(event); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { this.minecraft.gui.setScreen(this.parent); }
}
