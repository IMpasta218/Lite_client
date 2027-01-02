package com.liteclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LiteConfig {
    public static final class HudWidgetConfig {
        public boolean enabled;
        public int x, y;
        public float scale = 1.0f;
        public HudWidgetConfig() {}
        public HudWidgetConfig(boolean enabled, int x, int y) { this.enabled = enabled; this.x = x; this.y = y; this.scale = 1.0f; }
        public HudWidgetConfig(boolean enabled, int x, int y, float scale) { this.enabled = enabled; this.x = x; this.y = y; this.scale = scale; }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("liteclient.json");
    private static LiteConfig INSTANCE = new LiteConfig();

    public boolean customTitleScreen = true;
    public boolean fullbright = false;
    public boolean lowSpecMode = false;
    public boolean elyBySkinsEnabled = true;
    public boolean elyBySkinsForAll = false;
    public boolean zoomEnabled = true;
    public float zoomFovMultiplier = 0.30f;
    public boolean hidePotionSwirls = false;
    public boolean compactDurabilityTooltip = true;
    public boolean toggleSprint = false;
    public boolean hudEnabled = true;
    public int hudBgAlpha = 153;
    public String quickPlayServer = "localhost";
    public String microsoftClientId = "";
    public String pinnedPanorama = "";
    public List<String> pinnedPacks = new ArrayList<>();
    public int lastPlayedType = 0;
    public String lastPlayedName = "";
    public String lastPlayedTarget = "";
    public String curseForgeApiKey = "";
    public int themeAccent = 0x3B6FF5;
    public int themeBg = 0x0A0D14;
    public boolean themeBackdropGlow = true;
    public boolean globalPolyUi = true;
    public float lowFireOffset = 0.0f;
    public float lowShieldOffset = 0.0f;
    public boolean vmEnabled = true;
    public boolean vmSync = false;
    public float vmMainX = 0f, vmMainY = 0f, vmMainZ = 0f, vmMainScale = 1f, vmMainRotX = 0f, vmMainRotY = 0f, vmMainRotZ = 0f;
    public float vmOffX = 0f, vmOffY = 0f, vmOffZ = 0f, vmOffScale = 1f, vmOffRotX = 0f, vmOffRotY = 0f, vmOffRotZ = 0f;
    public int chatHistoryLimit = 1000;
    public boolean chatPolyStyle = true;
    public boolean compactChat = true;
    public boolean chatTimestamps = true;
    public boolean tabNumericPing = true;
    public int photoResMode = 2; // 0=Native, 1=2K, 2=4K, 3=8K
    public boolean photoFxEnabled = true;
    public boolean photoHideHud = true;
    public boolean photoHookF2 = false;
    public int compactChatWindow = 12;
    public String chatBind1 = "";
    public String chatBind2 = "";
    public String activeProfile = "Default";
    public boolean titleShowSkin = true;
    public boolean titleShowQuickplay = true;
    public boolean titleSidebarRight = false;
    public boolean titleStillPano = false;
    public int titleStillScene = 0; // 0=Plains Village, 1=Snowy Village
    public int titleSkinPos = 2;
    public int titleTopBarPos = 0;
    public int titleSkinOffsetX = 0;
    public int titleSkinOffsetY = 0;
    public int titleQpOffsetX = 0;
    public int titleQpOffsetY = 0;
    // OverflowParticles
    public boolean opEnabled = true;
    public boolean opAlwaysCrit = false;
    public boolean opAlwaysSharp = false;
    public boolean opHideBlockBreak = false;
    public boolean opHideExplosions = false;
    public boolean opHideRain = false;
    public boolean opHidePortal = false;
    public boolean opHideSmoke = false;
    public boolean opFullbright = false;
    public float opScale = 1.0f;
    public int opMultiplier = 1;
    // Chatting / Chat Tweaks
    public boolean chatPersist = false;
    public boolean chatShiftUp = false;
    public boolean chatCopyDelete = true;
    public boolean chatAnimEnabled = true;
    public int chatAnimStyle = 0; // 0=Slide & Fade, 1=Smooth Fade, 2=Pop & Slide
    public float chatAnimSpeed = 1.0f;
    // Lightweight PolyBlur
    public boolean blurEnabled = false;
    public float blurStrength = 0.35f;
    public int blurStyle = 1; // 0=Soft Blur, 1=Turn Vignette, 2=Speed Focus, 3=Hybrid
    public boolean blurTurnOnly = true;
    public float blurTurnThreshold = 0.25f;
    public boolean blurHideInGui = true;
    public int guiThemeMode = 0; // 0=Vanilla, 1=Dark, 2=Light, 3=Glass Dark, 4=Glass Light
    public boolean instantCombatFlush = true;
    public boolean noMissDelay = false;
    public boolean crystalOptimizer = false;
    public boolean anchorOptimizer = false;
    public Map<String, HudWidgetConfig> hudWidgets = new LinkedHashMap<>();
    public Map<String, String> serverProfiles = new LinkedHashMap<>();

    public static LiteConfig get() { return INSTANCE; }

    public static void load() {
        if (!Files.exists(CONFIG_PATH)) {
            INSTANCE = new LiteConfig();
            INSTANCE.ensureDefaults(false);
            save();
            return;
        }
        try {
            LiteConfig loaded = GSON.fromJson(Files.readString(CONFIG_PATH), LiteConfig.class);
            if (loaded != null) {
                if (loaded.quickPlayServer == null) loaded.quickPlayServer = "localhost";
                if (loaded.microsoftClientId == null) loaded.microsoftClientId = "";
                if (loaded.curseForgeApiKey == null) loaded.curseForgeApiKey = "";
                if (loaded.hudWidgets == null) loaded.hudWidgets = new LinkedHashMap<>();
                if (loaded.serverProfiles == null) loaded.serverProfiles = new LinkedHashMap<>();
                if (loaded.pinnedPacks == null) loaded.pinnedPacks = new ArrayList<>();
                loaded.zoomFovMultiplier = Math.max(0.10f, Math.min(0.80f, loaded.zoomFovMultiplier));
                loaded.hudBgAlpha = Math.max(0, Math.min(255, loaded.hudBgAlpha));
                INSTANCE = loaded;
                INSTANCE.ensureDefaults(false);
            }
        } catch (Exception ignored) {
        }
    }

    public void resetHudPositions() { ensureDefaults(true); save(); }

    public void ensureDefaults(boolean resetPos) {
        reg("fps", true, 8, 8, resetPos);           reg("memory", true, 8, 30, resetPos);
        reg("coords", true, 8, 52, resetPos);       reg("account", true, 8, 74, resetPos);
        reg("ping", false, 8, 96, resetPos);        reg("cps", false, 8, 118, resetPos);
        reg("tps", false, 8, 140, resetPos);        reg("direction", false, 8, 162, resetPos);
        reg("biome", false, 8, 184, resetPos);      reg("speed", false, 8, 206, resetPos);
        reg("combo", false, 150, 8, resetPos);      reg("reach", false, 150, 30, resetPos);
        reg("gamemode", false, 150, 52, resetPos);  reg("serverIp", false, 150, 74, resetPos);
        reg("day", false, 150, 96, resetPos);       reg("gameTime", false, 150, 118, resetPos);
        reg("irlTime", false, 150, 140, resetPos);  reg("playtime", false, 150, 162, resetPos);
        reg("lightLevel", false, 150, 184, resetPos); reg("sprintStatus", false, 150, 206, resetPos);
        reg("vitals", false, 300, 8, resetPos);     reg("saturation", false, 300, 30, resetPos);
        reg("lookingAt", false, 300, 52, resetPos); reg("heldItem", false, 300, 74, resetPos);
        reg("armor", false, 300, 98, resetPos);     reg("potions", false, 300, 160, resetPos);
        reg("resources", false, 460, 8, resetPos);  reg("keystrokes", false, 460, 44, resetPos);
        reg("totems", false, 460, 134, resetPos);      reg("arrows", false, 460, 156, resetPos);
        reg("pearls", false, 460, 178, resetPos);      reg("gapples", false, 460, 200, resetPos);
        reg("blocks", false, 460, 222, resetPos);      reg("xpLevel", false, 300, 198, resetPos);
        reg("netherCoords", false, 8, 228, resetPos);  reg("chunkCoords", false, 8, 250, resetPos);
        reg("daylight", false, 150, 228, resetPos);    reg("compass", false, 220, 8, resetPos);
        reg("combatTarget", false, 300, 220, resetPos); reg("durabilityAlert", false, 300, 242, resetPos);
        reg("perfectMend", false, 300, 264, resetPos);
        reg("helmetDura", false, 300, 100, resetPos);
        reg("chestDura", false, 300, 122, resetPos);
        reg("legsDura", false, 300, 144, resetPos);
        reg("bootsDura", false, 300, 166, resetPos);
        reg("mediaPlayer", true, 320, 8, resetPos);
    }

    private void reg(String id, boolean defOn, int dx, int dy, boolean reset) {
        HudWidgetConfig w = this.hudWidgets.get(id);
        if (w == null) this.hudWidgets.put(id, new HudWidgetConfig(defOn, dx, dy));
        else if (reset) { w.x = dx; w.y = dy; w.scale = 1.0f; }
    }

    public HudWidgetConfig widget(String id) {
        return this.hudWidgets.computeIfAbsent(id, k -> new HudWidgetConfig(false, 8, 8));
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(INSTANCE));
        } catch (Exception ignored) {}
    }
}
