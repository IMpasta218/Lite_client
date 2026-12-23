package com.liteclient.hud;

import com.liteclient.auth.AccountManager;
import com.liteclient.config.LiteConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class LiteHudRenderer {
    public record HudModuleInfo(String id, String displayName) {}
    public record BoxBounds(int x, int y, int width, int height) {}

    public static final List<HudModuleInfo> MODULES = List.of(
            new HudModuleInfo("fps", "FPS"), new HudModuleInfo("memory", "RAM Usage"),
            new HudModuleInfo("ping", "Ping"), new HudModuleInfo("tps", "Server TPS"),
            new HudModuleInfo("cps", "CPS (LMB | RMB)"), new HudModuleInfo("combo", "Combo Counter"),
            new HudModuleInfo("reach", "Attack Reach"), new HudModuleInfo("coords", "Coordinates"),
            new HudModuleInfo("direction", "Direction"), new HudModuleInfo("biome", "Biome"),
            new HudModuleInfo("speed", "Movement Speed"), new HudModuleInfo("gamemode", "Game Mode"),
            new HudModuleInfo("serverIp", "Server IP"), new HudModuleInfo("day", "World Day"),
            new HudModuleInfo("gameTime", "In-Game Clock"), new HudModuleInfo("irlTime", "IRL Clock"),
            new HudModuleInfo("playtime", "Session Playtime"), new HudModuleInfo("lightLevel", "Light Level"),
            new HudModuleInfo("sprintStatus", "Sprint/Sneak Status"), new HudModuleInfo("vitals", "Vitals (HP/Arm/Air)"),
            new HudModuleInfo("saturation", "Food & Saturation"), new HudModuleInfo("lookingAt", "Looking At Target"),
            new HudModuleInfo("heldItem", "Held Item Durability"), new HudModuleInfo("armor", "Armor Status"),
            new HudModuleInfo("potions", "Potion Effects"), new HudModuleInfo("resources", "Bedwars/Resources"),
            new HudModuleInfo("keystrokes", "Keystrokes"), new HudModuleInfo("account", "Account Tag")
    );

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static long lastSlowMs = 0L;
    private static String cachedMemory = "RAM: --", cachedIrlTime = "Time: --", cachedPlaytime = "Session: 00:00:00", cachedResources = "Fe:0 Au:0 Dia:0 Em:0";

    private LiteHudRenderer() {}

    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        LiteConfig cfg = LiteConfig.get();
        if (!cfg.hudEnabled) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null || mc.gui.hud.isHidden()) return;
        refreshSlowSamples(mc);
        for (HudModuleInfo mod : MODULES) {
            LiteConfig.HudWidgetConfig w = cfg.widget(mod.id());
            if (w.enabled) renderModule(graphics, mc, mod.id(), w.x, w.y, cfg.hudBgAlpha, false, false);
        }
    }

    public static BoxBounds renderEditorPreview(GuiGraphicsExtractor g, Minecraft mc, String id, int x, int y, boolean highlight) {
        if (mc.player != null) refreshSlowSamples(mc);
        return renderModule(g, mc, id, x, y, Math.max(120, LiteConfig.get().hudBgAlpha), true, highlight);
    }

    private static void refreshSlowSamples(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - lastSlowMs < 250L) return;
        lastSlowMs = now;
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) >> 20, maxMb = rt.maxMemory() >> 20;
        int pct = maxMb > 0 ? (int) ((usedMb * 100L) / maxMb) : 0;
        cachedMemory = "RAM: " + pct + "% (" + usedMb + "/" + maxMb + " MB)";
        cachedIrlTime = "Time: " + LocalTime.now().format(TIME_FMT);
        long sec = HudTracker.getPlaytimeSeconds();
        cachedPlaytime = String.format("Session: %02d:%02d:%02d", sec / 3600L, (sec % 3600L) / 60L, sec % 60L);
        if (mc.player != null) {
            Inventory inv = mc.player.getInventory();
            int gap = countItem(inv, Items.GOLDEN_APPLE);
            cachedResources = "Fe:" + countItem(inv, Items.IRON_INGOT) + " Au:" + countItem(inv, Items.GOLD_INGOT)
                    + " Dia:" + countItem(inv, Items.DIAMOND) + " Em:" + countItem(inv, Items.EMERALD) + (gap > 0 ? " Gap:" + gap : "");
        }
    }

    private static BoxBounds renderModule(GuiGraphicsExtractor g, Minecraft mc, String id, int x, int y, int alpha, boolean preview, boolean hi) {
        if ("keystrokes".equals(id)) return renderKeystrokes(g, mc, x, y, alpha, preview, hi);
        List<String> lines = buildLines(mc, id, preview);
        if (lines.isEmpty()) return new BoxBounds(x, y, 0, 0);
        int maxW = 0;
        for (String line : lines) maxW = Math.max(maxW, mc.font.width(line));
        int w = maxW + 12, h = lines.size() * 11 + 7;
        if (alpha > 0 || preview) {
            g.fill(x, y, x + w, y + h, ((alpha & 0xFF) << 24) | 0x0B0F17);
            g.outline(x, y, w, h, hi ? 0xFF38BDF8 : (preview ? 0x8860A5FA : 0x5560A5FA));
        }
        int ty = y + 4;
        for (String line : lines) { g.text(mc.font, line, x + 6, ty, 0xFFE2E8F0, true); ty += 11; }
        return new BoxBounds(x, y, w, h);
    }

    private static BoxBounds renderKeystrokes(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int alpha, boolean preview, boolean hi) {
        int ks = 20, gap = 2, totalW = ks * 3 + gap * 2, totalH = ks * 3 + gap * 2 + 14;
        drawKey(g, mc, x + ks + gap, y, ks, ks, "W", !preview && mc.options.keyUp.isDown(), alpha);
        drawKey(g, mc, x, y + ks + gap, ks, ks, "A", !preview && mc.options.keyLeft.isDown(), alpha);
        drawKey(g, mc, x + ks + gap, y + ks + gap, ks, ks, "S", !preview && mc.options.keyDown.isDown(), alpha);
        drawKey(g, mc, x + (ks + gap) * 2, y + ks + gap, ks, ks, "D", !preview && mc.options.keyRight.isDown(), alpha);
        int my = y + (ks + gap) * 2, hw = (totalW - gap) / 2;
        drawKey(g, mc, x, my, hw, ks, "LMB", !preview && mc.options.keyAttack.isDown(), alpha);
        drawKey(g, mc, x + hw + gap, my, totalW - hw - gap, ks, "RMB", !preview && mc.options.keyUse.isDown(), alpha);
        drawKey(g, mc, x, my + ks + gap, totalW, 12, "-----", !preview && mc.options.keyJump.isDown(), alpha);
        if (hi || preview) g.outline(x - 1, y - 1, totalW + 2, totalH + 2, hi ? 0xFF38BDF8 : 0x6660A5FA);
        return new BoxBounds(x, y, totalW, totalH);
    }

    private static void drawKey(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h, String label, boolean down, int alpha) {
        g.fill(x, y, x + w, y + h, down ? 0xCC60A5FA : (((alpha & 0xFF) << 24) | 0x0B0F17));
        g.outline(x, y, w, h, down ? 0xFFFFFFFF : 0x5560A5FA);
        g.centeredText(mc.font, label, x + w / 2, y + (h - 8) / 2, down ? 0xFF0B0F17 : 0xFFE2E8F0);
    }

    private static List<String> buildLines(Minecraft mc, String id, boolean preview) {
        if (preview && mc.player == null) return List.of(previewSample(mc, id));
        List<String> out = new ArrayList<>(4);
        switch (id) {
            case "fps" -> out.add("FPS: " + mc.getFps());
            case "memory" -> out.add(cachedMemory);
            case "ping" -> {
                int ping = 0;
                if (mc.getConnection() != null && mc.player != null) {
                    PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                    if (info != null) ping = info.getLatency();
                }
                out.add("Ping: " + ping + " ms");
            }
            case "tps" -> out.add(String.format(Locale.ROOT, "TPS: %.1f", HudTracker.getTps()));
            case "cps" -> out.add("CPS: " + HudTracker.getLeftCps() + " | " + HudTracker.getRightCps());
            case "combo" -> out.add("Combo: " + HudTracker.getCombo());
            case "reach" -> { double r = HudTracker.getLastReach(); out.add(r > 0 ? String.format(Locale.ROOT, "Reach: %.2fm", r) : "Reach: --"); }
            case "coords" -> out.add("XYZ: " + mc.player.getBlockX() + ", " + mc.player.getBlockY() + ", " + mc.player.getBlockZ());
            case "direction" -> out.add("Dir: " + facingText(mc.player.getYRot()));
            case "biome" -> {
                if (mc.level != null) {
                    Holder<Biome> h = mc.level.getBiome(mc.player.blockPosition());
                    Optional<ResourceKey<Biome>> k = h.unwrapKey();
                    out.add("Biome: " + k.map(v -> prettifyId(v.identifier().getPath())).orElse("Unknown"));
                }
            }
            case "speed" -> out.add(String.format(Locale.ROOT, "Speed: %.2f m/s", Math.hypot(mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo) * 20.0));
            case "gamemode" -> out.add("Mode: " + (mc.gameMode != null ? prettifyId(mc.gameMode.getPlayerMode().getName()) : "Unknown"));
            case "serverIp" -> { ServerData s = mc.getCurrentServer(); out.add("Server: " + (s != null ? s.ip : "Singleplayer")); }
            case "day" -> out.add("Day: " + (mc.level != null ? (mc.level.getOverworldClockTime() / 24000L) : 0L));
            case "gameTime" -> {
                long t = mc.level != null ? ((mc.level.getOverworldClockTime() + 6000L) % 24000L) : 0L;
                out.add(String.format("MC Time: %02d:%02d", (int) (t / 1000L), (int) ((t % 1000L) * 60L / 1000L)));
            }
            case "irlTime" -> out.add(cachedIrlTime);
            case "playtime" -> out.add(cachedPlaytime);
            case "lightLevel" -> {
                if (mc.level != null) {
                    BlockPos p = mc.player.blockPosition();
                    int b = mc.level.getBrightness(LightLayer.BLOCK, p), s = mc.level.getBrightness(LightLayer.SKY, p);
                    out.add("Light: " + Math.max(b, s) + " (B:" + b + " S:" + s + ")");
                }
            }
            case "sprintStatus" -> {
                if (mc.player.getAbilities().flying) out.add("[Flying]");
                else if (mc.player.isShiftKeyDown()) out.add("[Sneaking]");
                else if (mc.player.isSprinting()) out.add("[Sprinting]");
                else if (preview) out.add("[Standing]");
            }
            case "vitals" -> {
                int air = mc.player.getMaxAirSupply() > 0 ? Math.max(0, (mc.player.getAirSupply() * 100) / mc.player.getMaxAirSupply()) : 100;
                out.add(String.format(Locale.ROOT, "HP: %.1f/%.0f | Arm: %d | Air: %d%%", mc.player.getHealth(), mc.player.getMaxHealth(), mc.player.getArmorValue(), air));
            }
            case "saturation" -> out.add(String.format(Locale.ROOT, "Food: %d | Sat: %.1f", mc.player.getFoodData().getFoodLevel(), mc.player.getFoodData().getSaturationLevel()));
            case "lookingAt" -> {
                HitResult hit = mc.hitResult;
                if (hit instanceof BlockHitResult bhr && mc.level != null) out.add("Target: " + mc.level.getBlockState(bhr.getBlockPos()).getBlock().getName().getString());
                else if (hit instanceof EntityHitResult ehr) out.add(ehr.getEntity() instanceof LivingEntity le ? String.format(Locale.ROOT, "Target: %s (%.1f HP)", le.getDisplayName().getString(), le.getHealth()) : "Target: " + ehr.getEntity().getDisplayName().getString());
                else if (preview) out.add("Target: None");
            }
            case "heldItem" -> {
                ItemStack hand = mc.player.getItemBySlot(EquipmentSlot.MAINHAND);
                if (!hand.isEmpty()) out.add(formatItem(hand)); else if (preview) out.add("Hand: Empty");
            }
            case "armor" -> {
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                String[] names = {"Helm", "Chest", "Legs", "Boots"};
                for (int i = 0; i < 4; i++) { ItemStack st = mc.player.getItemBySlot(slots[i]); if (!st.isEmpty()) out.add(names[i] + ": " + shortDur(st)); }
                if (out.isEmpty() && preview) out.add("Armor: None");
            }
            case "potions" -> {
                for (MobEffectInstance eff : mc.player.getActiveEffects()) {
                    String amp = eff.getAmplifier() > 0 ? " " + (eff.getAmplifier() + 1) : "";
                    String dur = eff.isInfiniteDuration() ? "inf" : String.format("%02d:%02d", Math.max(0, eff.getDuration() / 20) / 60, Math.max(0, eff.getDuration() / 20) % 60);
                    out.add(eff.getEffect().value().getDisplayName().getString() + amp + " " + dur);
                }
                if (out.isEmpty() && preview) out.add("Potions: None");
            }
            case "resources" -> out.add(cachedResources);
            case "account" -> out.add(mc.getUser().getName() + " (" + AccountManager.getCurrentModeLabel() + ")");
        }
        return out;
    }

    private static String previewSample(Minecraft mc, String id) {
        return switch (id) {
            case "fps" -> "FPS: " + mc.getFps(); case "memory" -> "RAM: 42% (1720/4096 MB)"; case "ping" -> "Ping: 24 ms";
            case "tps" -> "TPS: 20.0"; case "cps" -> "CPS: 8 | 4"; case "combo" -> "Combo: 3"; case "reach" -> "Reach: 2.95m";
            case "coords" -> "XYZ: 120, 64, -240"; case "direction" -> "Dir: North (-Z)"; case "biome" -> "Biome: Plains";
            case "speed" -> "Speed: 5.61 m/s"; case "gamemode" -> "Mode: Survival"; case "serverIp" -> "Server: Singleplayer";
            case "day" -> "Day: 1"; case "gameTime" -> "MC Time: 12:00"; case "irlTime" -> "Time: " + LocalTime.now().format(TIME_FMT);
            case "playtime" -> cachedPlaytime; case "lightLevel" -> "Light: 15 (B:0 S:15)"; case "sprintStatus" -> "[Sprinting]";
            case "vitals" -> "HP: 20.0/20 | Arm: 20 | Air: 100%"; case "saturation" -> "Food: 20 | Sat: 5.0"; case "lookingAt" -> "Target: Grass Block";
            case "heldItem" -> "Diamond Sword (1561/1561)"; case "armor" -> "Armor: 4/4 (100%)"; case "potions" -> "Speed II 01:42";
            case "resources" -> "Fe:16 Au:4 Dia:2 Em:1"; case "account" -> mc.getUser().getName() + " (" + AccountManager.getCurrentModeLabel() + ")";
            default -> id;
        };
    }

    private static int countItem(Inventory inv, Item item) {
        int t = 0; for (int i = 0; i < inv.getContainerSize(); i++) { ItemStack s = inv.getItem(i); if (!s.isEmpty() && s.is(item)) t += s.getCount(); } return t;
    }
    private static String formatItem(ItemStack s) {
        String n = s.getHoverName().getString();
        return s.isDamageableItem() ? n + " (" + Math.max(0, s.getMaxDamage() - s.getDamageValue()) + "/" + s.getMaxDamage() + ")" : n + (s.getCount() > 1 ? " x" + s.getCount() : "");
    }
    private static String shortDur(ItemStack s) {
        if (!s.isDamageableItem()) return s.getHoverName().getString();
        int m = s.getMaxDamage(), r = Math.max(0, m - s.getDamageValue());
        return r + "/" + m + " (" + (m > 0 ? (r * 100) / m : 100) + "%)";
    }
    private static String facingText(float yaw) {
        float n = ((yaw % 360f) + 360f) % 360f;
        if (n >= 337.5f || n < 22.5f) return "South (+Z)"; if (n < 67.5f) return "SW (-X/+Z)"; if (n < 112.5f) return "West (-X)";
        if (n < 157.5f) return "NW (-X/-Z)"; if (n < 202.5f) return "North (-Z)"; if (n < 247.5f) return "NE (+X/-Z)";
        return n < 292.5f ? "East (+X)" : "SE (+X/+Z)";
    }
    private static String prettifyId(String raw) {
        StringBuilder sb = new StringBuilder();
        for (String p : raw.split("_")) { if (!p.isEmpty()) { if (sb.length() > 0) sb.append(' '); sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)); } }
        return sb.toString();
    }
}
