package com.liteclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.liteclient.gui.PolyUI;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ProfileManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("liteclient_profiles");
    private static boolean seeded = false;

    private ProfileManager() {}

    public static void ensureStarterPresets() {
        if (seeded && Files.isDirectory(DIR)) return;
        seeded = true;
        try {
            boolean fresh = !Files.isDirectory(DIR);
            Files.createDirectories(DIR);
            if (fresh) {
                writePreset("PvP", makePvp());
                writePreset("Survival", makeSurvival());
                writePreset("Low-Spec", makeLowSpec());
            }
        } catch (Exception ignored) {}
    }

    public static List<String> listProfiles() {
        ensureStarterPresets();
        List<String> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(DIR, "*.json")) {
            for (Path p : ds) {
                String fn = p.getFileName().toString();
                out.add(fn.substring(0, fn.length() - 5));
            }
        } catch (Exception ignored) {}
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static String sanitize(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("[^a-zA-Z0-9 _-]", "").trim();
    }

    public static boolean saveProfile(String rawName) {
        String name = sanitize(rawName);
        if (name.isEmpty()) return false;
        ensureStarterPresets();
        try {
            LiteConfig cfg = LiteConfig.get();
            cfg.activeProfile = name;
            LiteConfig.save();
            Files.writeString(DIR.resolve(name + ".json"), GSON.toJson(cfg));
            return true;
        } catch (Exception e) { return false; }
    }

    public static boolean loadProfile(String name) {
        if (name == null || name.isEmpty()) return false;
        Path p = DIR.resolve(name + ".json");
        if (!Files.exists(p)) return false;
        try {
            LiteConfig snap = GSON.fromJson(Files.readString(p), LiteConfig.class);
            if (snap == null) return false;
            LiteConfig cur = LiteConfig.get();
            cur.lowSpecMode = snap.lowSpecMode;
            cur.customTitleScreen = snap.customTitleScreen;
            cur.fullbright = snap.fullbright;
            cur.elyBySkinsEnabled = snap.elyBySkinsEnabled;
            cur.elyBySkinsForAll = snap.elyBySkinsForAll;
            cur.zoomEnabled = snap.zoomEnabled;
            cur.zoomFovMultiplier = Math.max(0.10f, Math.min(0.80f, snap.zoomFovMultiplier));
            cur.hidePotionSwirls = snap.hidePotionSwirls;
            cur.compactDurabilityTooltip = snap.compactDurabilityTooltip;
            cur.toggleSprint = snap.toggleSprint;
            cur.hudEnabled = snap.hudEnabled;
            cur.hudBgAlpha = Math.max(0, Math.min(255, snap.hudBgAlpha));
            cur.themeAccent = snap.themeAccent;
            cur.themeBg = snap.themeBg;
            cur.themeBackdropGlow = snap.themeBackdropGlow;
            cur.globalPolyUi = snap.globalPolyUi;
            cur.lowFireOffset = Math.max(0.0f, Math.min(1.0f, snap.lowFireOffset));
            cur.lowShieldOffset = Math.max(0.0f, Math.min(1.0f, snap.lowShieldOffset));
            cur.vmEnabled = snap.vmEnabled; cur.vmSync = snap.vmSync;
            cur.vmMainX = snap.vmMainX; cur.vmMainY = snap.vmMainY; cur.vmMainZ = snap.vmMainZ;
            cur.vmMainScale = snap.vmMainScale <= 0.1f ? 1.0f : snap.vmMainScale;
            cur.vmMainRotX = snap.vmMainRotX; cur.vmMainRotY = snap.vmMainRotY; cur.vmMainRotZ = snap.vmMainRotZ;
            cur.vmOffX = snap.vmOffX; cur.vmOffY = snap.vmOffY; cur.vmOffZ = snap.vmOffZ;
            cur.vmOffScale = snap.vmOffScale <= 0.1f ? 1.0f : snap.vmOffScale;
            cur.vmOffRotX = snap.vmOffRotX; cur.vmOffRotY = snap.vmOffRotY; cur.vmOffRotZ = snap.vmOffRotZ;
            cur.chatHistoryLimit = Math.max(100, Math.min(2000, snap.chatHistoryLimit));
            cur.chatPolyStyle = snap.chatPolyStyle;
            cur.compactChat = snap.compactChat;
            cur.chatTimestamps = snap.chatTimestamps;
            cur.tabNumericPing = snap.tabNumericPing;
            cur.photoResMode = Math.max(0, Math.min(3, snap.photoResMode));
            cur.photoFxEnabled = snap.photoFxEnabled;
            cur.photoHideHud = snap.photoHideHud;
            cur.photoHookF2 = snap.photoHookF2;
            cur.compactChatWindow = Math.max(1, Math.min(50, snap.compactChatWindow));
            if (snap.chatBind1 != null) cur.chatBind1 = snap.chatBind1;
            if (snap.chatBind2 != null) cur.chatBind2 = snap.chatBind2;
            if (snap.hudWidgets != null && !snap.hudWidgets.isEmpty()) {
                cur.hudWidgets = new LinkedHashMap<>();
                for (Map.Entry<String, LiteConfig.HudWidgetConfig> e : snap.hudWidgets.entrySet()) {
                    LiteConfig.HudWidgetConfig w = e.getValue();
                    if (w != null) cur.hudWidgets.put(e.getKey(), new LiteConfig.HudWidgetConfig(w.enabled, w.x, w.y));
                }
            }
            cur.activeProfile = name;
            LiteConfig.save();
            PolyUI.applyTheme(cur.themeAccent, cur.themeBg, cur.themeBackdropGlow);
            return true;
        } catch (Exception e) { return false; }
    }

    public static void deleteProfile(String name) {
        if (name == null || name.isEmpty()) return;
        try { Files.deleteIfExists(DIR.resolve(name + ".json")); } catch (Exception ignored) {}
    }

    private static void writePreset(String name, LiteConfig cfg) throws Exception {
        cfg.activeProfile = name;
        Files.writeString(DIR.resolve(name + ".json"), GSON.toJson(cfg));
    }

    private static LiteConfig makePvp() {
        LiteConfig c = new LiteConfig();
        c.lowFireOffset = 0.72f; c.lowShieldOffset = 0.55f; c.toggleSprint = true;
        c.hidePotionSwirls = true; c.themeAccent = 0x3B6FF5; c.themeBg = 0x0A0D14;
        for (String id : List.of("fps", "ping", "cps", "combo", "reach", "armor", "potions", "keystrokes")) c.widget(id).enabled = true;
        return c;
    }

    private static LiteConfig makeSurvival() {
        LiteConfig c = new LiteConfig();
        c.lowFireOffset = 0.25f; c.lowShieldOffset = 0.20f; c.themeAccent = 0x2DD47E; c.themeBg = 0x09130F;
        for (String id : List.of("fps", "coords", "direction", "biome", "day", "armor", "heldItem")) c.widget(id).enabled = true;
        return c;
    }

    private static LiteConfig makeLowSpec() {
        LiteConfig c = new LiteConfig();
        c.lowSpecMode = true; c.lowFireOffset = 1.0f; c.lowShieldOffset = 0.65f; c.hudBgAlpha = 115;
        c.themeAccent = 0x38BDF8; c.themeBg = 0x030305; c.themeBackdropGlow = false;
        for (String id : List.of("fps", "memory", "coords", "ping")) c.widget(id).enabled = true;
        return c;
    }

    private static String lastSeenServerIp = "";

    public static String normalizeIp(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (s.endsWith(":25565")) s = s.substring(0, s.length() - 6);
        return s;
    }

    public static synchronized void setServerProfile(String rawIp, String profileName) {
        String ip = normalizeIp(rawIp);
        if (ip.isEmpty()) return;
        LiteConfig cfg = LiteConfig.get();
        if (profileName == null || profileName.isEmpty()) cfg.serverProfiles.remove(ip);
        else cfg.serverProfiles.put(ip, profileName);
        LiteConfig.save();
    }

    public static synchronized void removeServerProfile(String rawIp) {
        String ip = normalizeIp(rawIp);
        if (LiteConfig.get().serverProfiles.remove(ip) != null) LiteConfig.save();
    }

    public static synchronized String getServerProfile(String rawIp) {
        String ip = normalizeIp(rawIp);
        if (ip.isEmpty()) return null;
        Map<String, String> map = LiteConfig.get().serverProfiles;
        String exact = map.get(ip);
        if (exact != null) return exact;
        int colon = ip.indexOf(':');
        return colon > 0 ? map.get(ip.substring(0, colon)) : null;
    }

    public static void tickAutoSwitch(net.minecraft.client.Minecraft mc) {
        if (mc == null) return;
        net.minecraft.client.multiplayer.ServerData cur = mc.getCurrentServer();
        if (cur == null || cur.ip == null || cur.ip.isEmpty()) {
            lastSeenServerIp = "";
            return;
        }
        String norm = normalizeIp(cur.ip);
        if (norm.equals(lastSeenServerIp)) return;
        lastSeenServerIp = norm;
        String target = getServerProfile(norm);
        if (target != null && !target.isEmpty() && !target.equalsIgnoreCase(LiteConfig.get().activeProfile)) {
            loadProfile(target);
        }
    }
}
