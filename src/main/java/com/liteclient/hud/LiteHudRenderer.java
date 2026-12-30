package com.liteclient.hud;

import com.liteclient.auth.AccountManager;
import com.liteclient.config.LiteConfig;
import com.liteclient.gui.PolyUI;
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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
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

    private static BoxBounds renderArmorSlotUku(GuiGraphicsExtractor g, Minecraft mc, EquipmentSlot slot, ItemStack defaultItem, String slotName, int x, int y, int alpha, boolean preview, boolean hi, float scale) {
        ItemStack st = mc.player != null ? mc.player.getItemBySlot(slot) : ItemStack.EMPTY;
        if (st.isEmpty()) {
            if (!preview) return new BoxBounds(x, y, 0, 0);
            st = defaultItem;
        }
        int cur = st.isDamageableItem() ? Math.max(0, st.getMaxDamage() - st.getDamageValue()) : st.getMaxDamage();
        int max = st.isDamageableItem() ? st.getMaxDamage() : cur;
        int deficit = Math.max(0, max - cur);
        int bottles = deficit > 0 ? Math.max(1, (int) Math.ceil(deficit / 14.4)) : 0;
        int pct = max > 0 ? (cur * 100) / max : 100;
        int col = pct > 60 ? PolyUI.GREEN : (pct >= 25 ? PolyUI.AMBER : PolyUI.DANGER);

        String duraTxt = String.valueOf(cur);
        String mendTxt = deficit == 0 ? "✔" : ("+" + bottles + "b");
        int w = 24 + mc.font.width(duraTxt) + 5 + mc.font.width(mendTxt) + 12;
        int h = 22;

        boolean scaled = Math.abs(scale - 1.0f) > 0.01f;
        if (scaled) {
            g.pose().pushMatrix();
            g.pose().translate((float) x, (float) y);
            g.pose().scale(scale, scale);
            g.pose().translate((float) -x, (float) -y);
        }

        if (alpha > 0 || preview) {
            int a = Math.max(preview ? 150 : 0, Math.min(255, alpha));
            int bg = PolyUI.withAlpha(PolyUI.BG_BASE, a);
            int bd = hi ? PolyUI.ACCENT_HOVER : (preview ? PolyUI.withAlpha(PolyUI.ACCENT, 0x99) : PolyUI.withAlpha(col, 0x85));
            PolyUI.drawCard(g, x, y, w, h, 5, bg, bd, PolyUI.SHEEN, false);
        }

        g.item(st, x + 3, y + 3);
        int tx = x + 22;
        g.text(mc.font, duraTxt, tx, y + 7, PolyUI.TEXT_PRIMARY, true);

        int bx = tx + mc.font.width(duraTxt) + 4;
        int bCol = deficit == 0 ? PolyUI.GREEN : (pct < 25 ? PolyUI.DANGER : PolyUI.SKY);
        PolyUI.drawPill(g, mc.font, bx, y + 4, 14, mendTxt, bCol, PolyUI.withAlpha(bCol, 0x22), PolyUI.withAlpha(bCol, 0x70));

        if (scaled) {
            g.pose().popMatrix();
        }

        return new BoxBounds(x, y, w, h);
    }

    private static BoxBounds renderFullArmorUku(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int alpha, boolean preview, boolean hi, float scale) {
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        ItemStack[] defs = {getPreviewHelm(), getPreviewChest(), getPreviewLegs(), getPreviewBoots()};
        int maxInnerW = 0, rowCount = 0;
        for (int i = 0; i < 4; i++) {
            ItemStack st = mc.player != null ? mc.player.getItemBySlot(slots[i]) : ItemStack.EMPTY;
            if (st.isEmpty()) {
                if (!preview) continue;
                st = defs[i];
            }
            rowCount++;
            int cur = st.isDamageableItem() ? Math.max(0, st.getMaxDamage() - st.getDamageValue()) : st.getMaxDamage();
            int max = st.isDamageableItem() ? st.getMaxDamage() : cur;
            int deficit = Math.max(0, max - cur);
            int bottles = deficit > 0 ? Math.max(1, (int) Math.ceil(deficit / 14.4)) : 0;
            String duraTxt = String.valueOf(cur);
            String mendTxt = deficit == 0 ? "✔" : ("+" + bottles + "b");
            int rowW = 24 + mc.font.width(duraTxt) + 5 + mc.font.width(mendTxt) + 8;
            maxInnerW = Math.max(maxInnerW, rowW);
        }
        if (rowCount == 0) return new BoxBounds(x, y, 0, 0);

        int w = maxInnerW + 8;
        int h = rowCount * 20 + 4;

        boolean scaled = Math.abs(scale - 1.0f) > 0.01f;
        if (scaled) {
            g.pose().pushMatrix();
            g.pose().translate((float) x, (float) y);
            g.pose().scale(scale, scale);
            g.pose().translate((float) -x, (float) -y);
        }

        if (alpha > 0 || preview) {
            int a = Math.max(preview ? 150 : 0, Math.min(255, alpha));
            int bg = PolyUI.withAlpha(PolyUI.BG_BASE, a);
            int bd = hi ? PolyUI.ACCENT_HOVER : (preview ? PolyUI.withAlpha(PolyUI.ACCENT, 0x99) : PolyUI.withAlpha(PolyUI.BORDER_HOVER, Math.min(220, a + 45)));
            PolyUI.drawCard(g, x, y, w, h, 6, bg, bd, PolyUI.SHEEN, false);
        }

        int ry = y + 3;
        for (int i = 0; i < 4; i++) {
            ItemStack st = mc.player != null ? mc.player.getItemBySlot(slots[i]) : ItemStack.EMPTY;
            if (st.isEmpty()) {
                if (!preview) continue;
                st = defs[i];
            }
            int cur = st.isDamageableItem() ? Math.max(0, st.getMaxDamage() - st.getDamageValue()) : st.getMaxDamage();
            int max = st.isDamageableItem() ? st.getMaxDamage() : cur;
            int deficit = Math.max(0, max - cur);
            int bottles = deficit > 0 ? Math.max(1, (int) Math.ceil(deficit / 14.4)) : 0;
            int pct = max > 0 ? (cur * 100) / max : 100;

            g.item(st, x + 4, ry);
            String duraTxt = String.valueOf(cur);
            g.text(mc.font, duraTxt, x + 23, ry + 4, PolyUI.TEXT_PRIMARY, true);

            String mendTxt = deficit == 0 ? "✔" : ("+" + bottles + "b");
            int bCol = deficit == 0 ? PolyUI.GREEN : (pct < 25 ? PolyUI.DANGER : PolyUI.SKY);
            int bx = x + w - mc.font.width(mendTxt) - 12;
            PolyUI.drawPill(g, mc.font, bx, ry + 1, 14, mendTxt, bCol, PolyUI.withAlpha(bCol, 0x22), PolyUI.withAlpha(bCol, 0x70));
            ry += 20;
        }

        if (scaled) {
            g.pose().popMatrix();
        }
        return new BoxBounds(x, y, w, h);
    }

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
            new HudModuleInfo("keystrokes", "Keystrokes"), new HudModuleInfo("account", "Account Tag"),
            new HudModuleInfo("totems", "Totem Counter"), new HudModuleInfo("arrows", "Arrow Counter"),
            new HudModuleInfo("pearls", "Ender Pearls"), new HudModuleInfo("gapples", "Gapples Counter"),
            new HudModuleInfo("blocks", "Block Counter"), new HudModuleInfo("xpLevel", "XP & Level"),
            new HudModuleInfo("netherCoords", "Nether / Portal Coords"), new HudModuleInfo("chunkCoords", "Chunk Coordinates"),
            new HudModuleInfo("daylight", "Daylight Countdown"), new HudModuleInfo("compass", "Compass Bar"),
            new HudModuleInfo("combatTarget", "Combat Target HP"), new HudModuleInfo("durabilityAlert", "Low Durability Alert"), new HudModuleInfo("perfectMend", "Perfect Mend (PvP)"),
            new HudModuleInfo("helmetDura", "Helmet Dura"),
            new HudModuleInfo("chestDura", "Chestplate Dura"),
            new HudModuleInfo("legsDura", "Leggings Dura"),
            new HudModuleInfo("bootsDura", "Boots Dura"),
            new HudModuleInfo("mediaPlayer", "Media Player (Auto)")
    );

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static ItemStack previewHelm, previewChest, previewLegs, previewBoots;
    private static ItemStack getPreviewHelm() { return previewHelm != null ? previewHelm : (previewHelm = new ItemStack(Items.DIAMOND_HELMET)); }
    private static ItemStack getPreviewChest() { return previewChest != null ? previewChest : (previewChest = new ItemStack(Items.DIAMOND_CHESTPLATE)); }
    private static ItemStack getPreviewLegs() { return previewLegs != null ? previewLegs : (previewLegs = new ItemStack(Items.DIAMOND_LEGGINGS)); }
    private static ItemStack getPreviewBoots() { return previewBoots != null ? previewBoots : (previewBoots = new ItemStack(Items.DIAMOND_BOOTS)); }
    private static final int CONNECT_GAP = 6, MAX_HUD = 48;
    private static final int[] HX = new int[MAX_HUD], HY = new int[MAX_HUD], HW = new int[MAX_HUD], HH = new int[MAX_HUD];
    private static final int[] HACC = new int[MAX_HUD], HPAR = new int[MAX_HUD];
    private static final boolean[] HSINGLE = new boolean[MAX_HUD], HVIS = new boolean[MAX_HUD];
    @SuppressWarnings("unchecked")
    private static final List<String>[] HLINES = new List[MAX_HUD];
    private static long lastSlowMs = 0L;
    private static String cachedMemory = "RAM: --", cachedIrlTime = "Time: --", cachedPlaytime = "Session: 00:00:00", cachedResources = "Fe:0 Au:0 Dia:0 Em:0";
    private static String cachedTotems = "Totems: 0", cachedArrows = "Arrows: 0", cachedPearls = "Pearls: 0", cachedGapples = "Gapples: 0", cachedBlocks = "Blocks: 0";

    private LiteHudRenderer() {}

    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        LiteConfig cfg = LiteConfig.get();
        if (LitePhotoMode.isCapturing()) return;
        if (!cfg.hudEnabled) { LitePhotoMode.renderToast(graphics, Minecraft.getInstance()); return; }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null || mc.gui.hud.isHidden()) return;
        refreshSlowSamples(mc);
        int count = 0;
        for (HudModuleInfo mod : MODULES) {
            LiteConfig.HudWidgetConfig wc = cfg.widget(mod.id());
            if (!wc.enabled) continue;
            if ("mediaPlayer".equals(mod.id())) {
                LiteMediaController.ensureStarted();
                LiteMediaController.renderWidget(graphics, mc, wc.x, wc.y, cfg.hudBgAlpha, false, false, 0, 0, wc.scale <= 0.1f ? 1.0f : wc.scale);
                continue;
            }
            if ("keystrokes".equals(mod.id())) {
                renderKeystrokes(graphics, mc, wc.x, wc.y, cfg.hudBgAlpha, false, false);
                continue;
            }
            if ("helmetDura".equals(mod.id()) || "chestDura".equals(mod.id()) || "legsDura".equals(mod.id()) || "bootsDura".equals(mod.id()) || "armor".equals(mod.id())) {
                renderModule(graphics, mc, mod.id(), wc.x, wc.y, cfg.hudBgAlpha, false, false, wc.scale <= 0.1f ? 1.0f : wc.scale);
                continue;
            }
            if (count >= MAX_HUD) continue;
            List<String> lines = buildLines(mc, mod.id(), false);
            if (lines.isEmpty()) continue;
            int maxW = 0;
            for (int i = 0; i < lines.size(); i++) maxW = Math.max(maxW, mc.font.width(lines.get(i)));
            boolean single = lines.size() == 1;
            HX[count] = wc.x; HY[count] = wc.y;
            HW[count] = maxW + (single ? 18 : 16); HH[count] = lines.size() * 11 + 7;
            HACC[count] = moduleAccent(mod.id()); HSINGLE[count] = single;
            HLINES[count] = lines; HPAR[count] = count; HVIS[count] = false;
            count++;
        }
        renderConnectedGroups(graphics, mc, count, cfg.hudBgAlpha);
        com.liteclient.script.LiteScriptEngine.renderHuds(graphics, mc, cfg.hudBgAlpha);
        LitePhotoMode.renderToast(graphics, mc);
    }

    private static int hudFind(int i) {
        while (HPAR[i] != i) { HPAR[i] = HPAR[HPAR[i]]; i = HPAR[i]; }
        return i;
    }

    private static int overlap(int a1, int a2, int b1, int b2) { return Math.min(a2, b2) - Math.max(a1, b1); }

    private static boolean shouldConnect(int a, int b) {
        int xOv = overlap(HX[a], HX[a] + HW[a], HX[b], HX[b] + HW[b]);
        int yOv = overlap(HY[a], HY[a] + HH[a], HY[b], HY[b] + HH[b]);
        int yGap = Math.max(HY[a], HY[b]) - Math.min(HY[a] + HH[a], HY[b] + HH[b]);
        if (yGap <= CONNECT_GAP && xOv >= Math.min(HW[a], HW[b]) / 3) return true;
        int xGap = Math.max(HX[a], HX[b]) - Math.min(HX[a] + HW[a], HX[b] + HW[b]);
        return xGap <= CONNECT_GAP && yOv >= Math.min(HH[a], HH[b]) / 2;
    }

    private static void renderConnectedGroups(GuiGraphicsExtractor g, Minecraft mc, int count, int alpha) {
        for (int i = 0; i < count; i++) {
            for (int j = i + 1; j < count; j++) {
                if (shouldConnect(i, j)) {
                    int ra = hudFind(i), rb = hudFind(j);
                    if (ra != rb) HPAR[rb] = ra;
                }
            }
        }
        int a = Math.max(0, Math.min(255, alpha));
        int bg = PolyUI.withAlpha(PolyUI.BG_BASE, a);
        int bd = PolyUI.withAlpha(PolyUI.BORDER_HOVER, Math.min(220, a + 45));
        int sheen = a >= 40 ? PolyUI.withAlpha(0xFFFFFF, Math.min(24, a / 8)) : 0;
        int divCol = PolyUI.withAlpha(0xFFFFFF, Math.min(34, Math.max(12, a / 6)));

        for (int i = 0; i < count; i++) {
            int root = hudFind(i);
            if (HVIS[root]) continue;
            HVIS[root] = true;
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, members = 0;
            for (int j = 0; j < count; j++) {
                if (hudFind(j) != root) continue;
                minX = Math.min(minX, HX[j]); minY = Math.min(minY, HY[j]);
                maxX = Math.max(maxX, HX[j] + HW[j]); maxY = Math.max(maxY, HY[j] + HH[j]);
                members++;
            }
            if (a > 0) {
                PolyUI.drawCard(g, minX, minY, maxX - minX, maxY - minY, members == 1 && HSINGLE[i] ? 5 : 6, bg, bd, sheen, false);
            }
            if (members > 1 && a > 0) {
                for (int p = 0; p < count; p++) {
                    if (hudFind(p) != root) continue;
                    for (int q = 0; q < count; q++) {
                        if (p == q || hudFind(q) != root) continue;
                        int yGap = HY[q] - (HY[p] + HH[p]);
                        if (yGap >= -2 && yGap <= CONNECT_GAP && overlap(HX[p], HX[p] + HW[p], HX[q], HX[q] + HW[q]) >= Math.min(HW[p], HW[q]) / 3) {
                            int dy = (HY[p] + HH[p] + HY[q]) / 2;
                            g.fill(minX + 6, dy, maxX - 6, dy + 1, divCol);
                        }
                        int xGap = HX[q] - (HX[p] + HW[p]);
                        if (xGap >= -2 && xGap <= CONNECT_GAP && overlap(HY[p], HY[p] + HH[p], HY[q], HY[q] + HH[q]) >= Math.min(HH[p], HH[q]) / 2) {
                            int dx = (HX[p] + HW[p] + HX[q]) / 2;
                            g.fill(dx, minY + 4, dx + 1, maxY - 4, divCol);
                        }
                    }
                }
            }
            for (int j = 0; j < count; j++) {
                if (hudFind(j) != root) continue;
                int x = HX[j], y = HY[j], h = HH[j], acc = HACC[j];
                boolean single = HSINGLE[j];
                if (a > 0) {
                    if (single) g.fill(x + 6, y + h / 2 - 1, x + 9, y + h / 2 + 2, acc);
                    else PolyUI.roundedFill(g, x + 4, y + 6, 2, h - 12, 1, acc);
                }
                int tx = x + (single ? 12 : 10), ty = y + 4;
                List<String> lines = HLINES[j];
                for (int k = 0; k < lines.size(); k++) { g.text(mc.font, lines.get(k), tx, ty, PolyUI.TEXT_PRIMARY, true); ty += 11; }
                HLINES[j] = null;
            }
        }
    }

    public static BoxBounds renderEditorPreview(GuiGraphicsExtractor g, Minecraft mc, String id, int x, int y, boolean highlight) {
        if (mc.player != null) refreshSlowSamples(mc);
        float sc = LiteConfig.get().widget(id).scale;
        return renderModule(g, mc, id, x, y, Math.max(120, LiteConfig.get().hudBgAlpha), true, highlight, sc <= 0.1f ? 1.0f : sc);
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
            int eGap = countItem(inv, Items.ENCHANTED_GOLDEN_APPLE);
            int arr = countItem(inv, Items.ARROW) + countItem(inv, Items.TIPPED_ARROW) + countItem(inv, Items.SPECTRAL_ARROW);
            int blk = 0;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (!st.isEmpty() && st.getItem() instanceof BlockItem) blk += st.getCount();
            }
            cachedTotems = "Totems: " + countItem(inv, Items.TOTEM_OF_UNDYING);
            cachedArrows = "Arrows: " + arr;
            cachedPearls = "Pearls: " + countItem(inv, Items.ENDER_PEARL);
            cachedGapples = eGap > 0 ? "Gapples: " + gap + " (+" + eGap + " EG)" : "Gapples: " + gap;
            cachedBlocks = "Blocks: " + blk;
        }
    }

    private static BoxBounds renderModule(GuiGraphicsExtractor g, Minecraft mc, String id, int x, int y, int alpha, boolean preview, boolean hi, float scale) {
        if ("helmetDura".equals(id)) return renderArmorSlotUku(g, mc, EquipmentSlot.HEAD, getPreviewHelm(), "Helm", x, y, alpha, preview, hi, scale);
        if ("chestDura".equals(id)) return renderArmorSlotUku(g, mc, EquipmentSlot.CHEST, getPreviewChest(), "Chest", x, y, alpha, preview, hi, scale);
        if ("legsDura".equals(id)) return renderArmorSlotUku(g, mc, EquipmentSlot.LEGS, getPreviewLegs(), "Legs", x, y, alpha, preview, hi, scale);
        if ("bootsDura".equals(id)) return renderArmorSlotUku(g, mc, EquipmentSlot.FEET, getPreviewBoots(), "Boots", x, y, alpha, preview, hi, scale);
        if ("armor".equals(id)) return renderFullArmorUku(g, mc, x, y, alpha, preview, hi, scale);
        if ("mediaPlayer".equals(id)) return LiteMediaController.renderWidget(g, mc, x, y, alpha, preview, false, 0, 0, scale);
        if ("keystrokes".equals(id)) return renderKeystrokes(g, mc, x, y, alpha, preview, hi);
        List<String> lines = buildLines(mc, id, preview);
        if (lines.isEmpty()) return new BoxBounds(x, y, 0, 0);
        int maxW = 0;
        for (String line : lines) maxW = Math.max(maxW, mc.font.width(line));
        boolean single = lines.size() == 1;
        int accent = moduleAccent(id);
        int textX = x + (single ? 12 : 10);
        int w = maxW + (single ? 18 : 16), h = lines.size() * 11 + 7;
        boolean scaled = Math.abs(scale - 1.0f) > 0.01f;
        if (scaled) {
            g.pose().pushMatrix();
            g.pose().translate((float) x, (float) y);
            g.pose().scale(scale, scale);
            g.pose().translate((float) -x, (float) -y);
        }
        try {
            if (alpha > 0 || preview) {
                int a = Math.max(preview ? 150 : 0, Math.min(255, alpha));
                int bg = PolyUI.withAlpha(PolyUI.BG_BASE, a);
                int bd = hi ? PolyUI.ACCENT_HOVER : (preview ? PolyUI.withAlpha(PolyUI.ACCENT, 0x99) : PolyUI.withAlpha(PolyUI.BORDER_HOVER, Math.min(220, a + 45)));
                int sheen = a >= 40 ? PolyUI.withAlpha(0xFFFFFF, Math.min(24, a / 8)) : 0;
                PolyUI.drawCard(g, x, y, w, h, single ? 5 : 6, bg, bd, sheen, false);
                if (single) {
                    g.fill(x + 6, y + h / 2 - 1, x + 9, y + h / 2 + 2, accent);
                } else {
                    PolyUI.roundedFill(g, x + 4, y + 6, 2, h - 12, 1, accent);
                }
            }
            int ty = y + 4;
            for (String line : lines) { g.text(mc.font, line, textX, ty, PolyUI.TEXT_PRIMARY, true); ty += 11; }
        } finally {
            if (scaled) g.pose().popMatrix();
        }
        return new BoxBounds(x, y, w, h);
    }

    private static int moduleAccent(String id) {
        return switch (id) {
            case "fps", "tps", "ping", "cps", "vitals", "saturation", "xpLevel", "combatTarget", "perfectMend" -> PolyUI.GREEN;
            case "coords", "direction", "biome", "speed", "sprintStatus", "gamemode", "serverIp", "netherCoords", "chunkCoords", "compass" -> PolyUI.SKY;
            case "combo", "reach", "resources", "day", "gameTime", "irlTime", "playtime", "lightLevel", "totems", "arrows", "gapples", "blocks", "daylight", "durabilityAlert" -> PolyUI.AMBER;
            case "potions", "account", "armor", "heldItem", "pearls" -> PolyUI.VIOLET;
            case "helmetDura", "chestDura", "legsDura", "bootsDura" -> {
                Minecraft m = Minecraft.getInstance();
                if (m.player == null) yield PolyUI.ACCENT_HOVER;
                EquipmentSlot slot = switch (id) {
                    case "helmetDura" -> EquipmentSlot.HEAD;
                    case "chestDura" -> EquipmentSlot.CHEST;
                    case "legsDura" -> EquipmentSlot.LEGS;
                    default -> EquipmentSlot.FEET;
                };
                ItemStack st = m.player.getItemBySlot(slot);
                if (st.isEmpty() || !st.isDamageableItem() || st.getMaxDamage() <= 0) yield PolyUI.ACCENT_HOVER;
                int pct = ((st.getMaxDamage() - st.getDamageValue()) * 100) / st.getMaxDamage();
                if (pct > 60) yield PolyUI.GREEN;
                if (pct >= 25) yield PolyUI.AMBER;
                yield PolyUI.DANGER;
            }
            default -> PolyUI.ACCENT_HOVER;
        };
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
        drawKey(g, mc, x, my + ks + gap, totalW, 12, "SPACE", !preview && mc.options.keyJump.isDown(), alpha);
        if (hi || preview) PolyUI.roundedOutline(g, x - 2, y - 2, totalW + 4, totalH + 4, 6, hi ? PolyUI.ACCENT_HOVER : PolyUI.withAlpha(PolyUI.ACCENT, 0x80));
        return new BoxBounds(x, y, totalW, totalH);
    }

    private static void drawKey(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h, String label, boolean down, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        int bg = down ? PolyUI.withAlpha(PolyUI.ACCENT, 0xE6) : PolyUI.withAlpha(PolyUI.BG_BASE, Math.max(90, a));
        int bd = down ? PolyUI.ACCENT_HOVER : PolyUI.withAlpha(PolyUI.BORDER_HOVER, Math.min(230, Math.max(120, a + 45)));
        int sheen = down ? PolyUI.SHEEN_BRIGHT : PolyUI.SHEEN;
        PolyUI.drawCard(g, x, y, w, h, 5, bg, bd, sheen, false);
        if ("SPACE".equals(label)) {
            int barCol = down ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED;
            PolyUI.roundedFill(g, x + 14, y + h / 2 - 1, Math.max(8, w - 28), 2, 1, barCol);
        } else {
            g.centeredText(mc.font, label, x + w / 2, y + (h - 8) / 2, down ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_PRIMARY);
        }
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
            case "helmetDura" -> {
                ItemStack st = mc.player.getItemBySlot(EquipmentSlot.HEAD);
                if (!st.isEmpty() && st.isDamageableItem()) out.add("Helm: " + slotDura(st));
                else if (preview) out.add("Helm: 342/363 (94%)");
            }
            case "chestDura" -> {
                ItemStack st = mc.player.getItemBySlot(EquipmentSlot.CHEST);
                if (!st.isEmpty() && st.isDamageableItem()) out.add("Chest: " + slotDura(st));
                else if (preview) out.add("Chest: 350/528 (66%)");
            }
            case "legsDura" -> {
                ItemStack st = mc.player.getItemBySlot(EquipmentSlot.LEGS);
                if (!st.isEmpty() && st.isDamageableItem()) out.add("Legs: " + slotDura(st));
                else if (preview) out.add("Legs: 348/495 (70%)");
            }
            case "bootsDura" -> {
                ItemStack st = mc.player.getItemBySlot(EquipmentSlot.FEET);
                if (!st.isEmpty() && st.isDamageableItem()) out.add("Boots: " + slotDura(st));
                else if (preview) out.add("Boots: 340/429 (79%)");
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
            case "totems" -> out.add(cachedTotems);
            case "arrows" -> out.add(cachedArrows);
            case "pearls" -> out.add(cachedPearls);
            case "gapples" -> out.add(cachedGapples);
            case "blocks" -> out.add(cachedBlocks);
            case "xpLevel" -> out.add("XP: Lv " + mc.player.experienceLevel + " (" + Math.round(mc.player.experienceProgress * 100f) + "%)");
            case "netherCoords" -> {
                if (mc.level != null && mc.level.dimension() == Level.NETHER) {
                    out.add("Overworld: " + (mc.player.getBlockX() * 8) + ", " + (mc.player.getBlockZ() * 8));
                } else {
                    out.add("Nether: " + Math.floorDiv(mc.player.getBlockX(), 8) + ", " + Math.floorDiv(mc.player.getBlockZ(), 8));
                }
            }
            case "chunkCoords" -> {
                int bx = mc.player.getBlockX(), by = mc.player.getBlockY(), bz = mc.player.getBlockZ();
                out.add("Chunk: " + (bx >> 4) + ", " + (bz >> 4) + " (" + (bx & 15) + "," + (by & 15) + "," + (bz & 15) + ")");
            }
            case "daylight" -> {
                if (mc.level != null) {
                    long tod = mc.level.getOverworldClockTime() % 24000L;
                    boolean day = tod < 12000L;
                    long remSec = ((day ? 12000L - tod : 24000L - tod)) / 20L;
                    out.add(String.format("%s in %02d:%02d", day ? "Sunset" : "Sunrise", remSec / 60L, remSec % 60L));
                }
            }
            case "compass" -> out.add(compassText(mc.player.getYRot()));
            case "combatTarget" -> {
                if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le) {
                    out.add(String.format(Locale.ROOT, "%s: %.1f/%.0f HP (%.1fm)", le.getDisplayName().getString(), le.getHealth(), le.getMaxHealth(), mc.player.distanceTo(le)));
                } else if (preview) {
                    out.add("Zombie: 16.0/20 HP (2.8m)");
                }
            }
            case "durabilityAlert" -> {
                EquipmentSlot[] slots = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                String[] names = {"Hand", "Helm", "Chest", "Legs", "Boots"};
                for (int i = 0; i < slots.length; i++) {
                    ItemStack st = mc.player.getItemBySlot(slots[i]);
                    if (!st.isEmpty() && st.isDamageableItem() && st.getMaxDamage() > 0) {
                        int pct = Math.max(0, ((st.getMaxDamage() - st.getDamageValue()) * 100) / st.getMaxDamage());
                        if (pct < 20) out.add("! " + names[i] + ": " + pct + "%");
                    }
                }
                if (out.isEmpty() && preview) out.add("! Boots: 12%");
            }
            case "perfectMend" -> {
                EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                String[] names = {"Helm", "Chest", "Legs", "Boots"};
                int[] curDuras = new int[4];
                int[] maxDuras = new int[4];
                int minD = Integer.MAX_VALUE, maxD = Integer.MIN_VALUE, minIdx = 0, count = 0;
                int setCeiling = Integer.MAX_VALUE; // Lowest max-durability in the set (always Helmet in vanilla)

                for (int i = 0; i < 4; i++) {
                    ItemStack st = mc.player.getItemBySlot(slots[i]);
                    if (!st.isEmpty() && st.isDamageableItem()) {
                        int max = st.getMaxDamage();
                        int cur = Math.max(0, max - st.getDamageValue());
                        curDuras[i] = cur;
                        maxDuras[i] = max;
                        count++;
                        if (cur < minD) { minD = cur; minIdx = i; }
                        if (cur > maxD) { maxD = cur; }
                        if (max < setCeiling) { setCeiling = max; }
                    } else {
                        curDuras[i] = -1;
                    }
                }

                if (count == 4) {
                    int delta = maxD - minD;
                    // Line 1: Live current durability readout
                    out.add(String.format("H:%d · C:%d · L:%d · B:%d", curDuras[0], curDuras[1], curDuras[2], curDuras[3]));

                    // 1 bottle drops avg 7.2 XP = ~14.4 durability repair on Mending
                    final double DURA_PER_BOTTLE = 14.4;

                    if (delta <= 18) {
                        // All pieces are closely matched!
                        if (minD >= setCeiling - 12) {
                            out.add(String.format("[PERFECT MEND ✔] Max Set Sync (%d)", setCeiling));
                        } else {
                            // Calculate bottles to push the whole synchronized set together up to setCeiling
                            int totalDuraNeeded = 0;
                            for (int d : curDuras) totalDuraNeeded += Math.max(0, setCeiling - d);
                            int pushBottles = Math.max(1, (int) Math.ceil(totalDuraNeeded / DURA_PER_BOTTLE));
                            out.add(String.format("[BALANCED ~%d ✔] (Δ%d)", minD, delta));
                            out.add(String.format("Push Set to %d max (+%db)", setCeiling, pushBottles));
                        }
                    } else {
                        // Imbalanced! Step 1: Equalize lowest piece to the current higher baseline
                        int targetBase = Math.min(maxD, setCeiling);
                        int duraToEqualize = Math.max(0, targetBase - minD);
                        int bottlesToEqualize = Math.max(1, (int) Math.ceil(duraToEqualize / DURA_PER_BOTTLE));

                        // Pieces to strip so 100% of bottles funnel strictly into the low piece
                        StringBuilder strip = new StringBuilder();
                        for (int i = 0; i < 4; i++) {
                            if (i != minIdx && curDuras[i] > minD + 25) {
                                if (strip.length() > 0) strip.append(", ");
                                strip.append(names[i]);
                            }
                        }

                        // Total bottles needed to bring entire set from current state up to safe set ceiling
                        int fullSetDeficit = 0;
                        for (int d : curDuras) fullSetDeficit += Math.max(0, setCeiling - d);
                        int totalBottles = Math.max(1, (int) Math.ceil(fullSetDeficit / DURA_PER_BOTTLE));

                        out.add(String.format("Sync: %s %d->%d (+%db)", names[minIdx], minD, targetBase, bottlesToEqualize));
                        if (strip.length() > 0) {
                            out.add("Take off: " + strip.toString());
                        }
                        out.add(String.format("Set Cap: %d | Full Sync: +%db", setCeiling, totalBottles));
                    }
                } else if (preview) {
                    out.add("H:70 · C:230 · L:215 · B:180");
                    out.add("Sync: Helm 70->230 (+11b)");
                    out.add("Take off: Chest, Legs");
                    out.add("Set Cap: 363 | Full Sync: +34b");
                }
            }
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
            case "totems" -> "Totems: 2"; case "arrows" -> "Arrows: 64"; case "pearls" -> "Pearls: 16";
            case "gapples" -> "Gapples: 8 (+1 EG)"; case "blocks" -> "Blocks: 192"; case "xpLevel" -> "XP: Lv 30 (64%)";
            case "netherCoords" -> "Nether: 15, -30"; case "chunkCoords" -> "Chunk: 7, -15 (8,0,0)";
            case "daylight" -> "Sunset in 04:12"; case "compass" -> "W · NW · [N] · NE · E";
            case "combatTarget" -> "Zombie: 16.0/20 HP (2.8m)"; case "durabilityAlert" -> "! Boots: 12%"; case "perfectMend" -> "[PERFECT MEND ✔]"; case "helmetDura" -> "Helm: 342/363 (94%)"; case "chestDura" -> "Chest: 350/528 (66%)"; case "legsDura" -> "Legs: 348/495 (70%)"; case "bootsDura" -> "Boots: 340/429 (79%)";
            default -> id;
        };
    }

    private static final String[] COMPASS_PTS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
    private static String compassText(float yaw) {
        int idx = Math.floorMod(Math.round((((yaw % 360f) + 360f) % 360f) / 45.0f), 8);
        return COMPASS_PTS[(idx + 6) % 8] + " · " + COMPASS_PTS[(idx + 7) % 8] + " · [" + COMPASS_PTS[idx] + "] · " + COMPASS_PTS[(idx + 1) % 8] + " · " + COMPASS_PTS[(idx + 2) % 8];
    }

    private static int countItem(Inventory inv, Item item) {
        int t = 0; for (int i = 0; i < inv.getContainerSize(); i++) { ItemStack s = inv.getItem(i); if (!s.isEmpty() && s.is(item)) t += s.getCount(); } return t;
    }
    private static String formatItem(ItemStack s) {
        String n = s.getHoverName().getString();
        return s.isDamageableItem() ? n + " (" + Math.max(0, s.getMaxDamage() - s.getDamageValue()) + "/" + s.getMaxDamage() + ")" : n + (s.getCount() > 1 ? " x" + s.getCount() : "");
    }
    private static String slotDura(ItemStack s) {
        int m = s.getMaxDamage(), r = Math.max(0, m - s.getDamageValue());
        int pct = m > 0 ? (r * 100) / m : 100;
        return r + "/" + m + " (" + pct + "%)";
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
