package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.config.LiteTextureListStore;
import com.liteclient.config.LiteTexturePackStore;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

public class LiteTextureEditorScreen extends Screen {
    private static final int[] PALETTE = {
            0xFF38BDF8, 0xFF0EA5E9, 0xFF1D4ED8, 0xFF2DD47E, 0xFF16A34A, 0xFF14532D,
            0xFFFACC15, 0xFFF59E0B, 0xFFEA580C, 0xFFEF4444, 0xFF991B1B, 0xFFF472B6,
            0xFFA855F7, 0xFF6D28D9, 0xFF4F46E5, 0xFF14B8A6, 0xFFFFFFFF, 0xFFCBD5E1,
            0xFF94A3B8, 0xFF475569, 0xFF1E293B, 0xFF9A6A3A, 0xFF5C3A21, 0xFF0A0D14
    };
    private static final String[] TOOLS = {"Brush", "Erase", "Fill", "Pick"};
    private static final int[] BRUSH_SIZES = {1, 2, 4, 8};
    private static final AtomicInteger TEX_SEQ = new AtomicInteger(0);

    private final Screen parent;
    private final List<String> allItems = new ArrayList<>();
    private record ListRow(boolean header, int cat, int indent, String label, String key, String colKey, LiteTextureListStore.CustomList custom) {}
    private static final String[] CAT_NAMES = {"Combat", "Tools", "Food", "Potions", "Ingred.", "Redstone", "Decor", "Other"};
    private static final int[] CAT_COLS = {0xFFEF4444, 0xFF38BDF8, 0xFF2DD47E, 0xFFA855F7, 0xFFFACC15, 0xFFF97316, 0xFFF472B6, 0xFF94A3B8};
    private final List<ListRow> displayRows = new ArrayList<>();
    private final List<List<String>> byCat = new ArrayList<>();
    private final boolean[] collapsed = new boolean[8];
    private int catFilter = -1;
    private final java.util.Set<String> closedCustom = new java.util.HashSet<>();
    private String listDraft = "", listParentPick = "";
    private EditBox listNameBox;
    private final PolyUI.Btn btnCat = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLists = new PolyUI.Btn("+ List", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnListParent = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnListCreate = new PolyUI.Btn("Create", PolyUI.Btn.PRIMARY);
    private final List<int[]> frames = new ArrayList<>();
    private final List<int[]> cleanFrames = new ArrayList<>();
    private int cleanSize = 16;
    private final List<LiteTexturePackStore.PackHit> packHits = new ArrayList<>();
    private final List<String> variants = new ArrayList<>();
    private final int[] recentColors = {0xFF38BDF8, 0xFF2DD47E, 0xFFFACC15, 0xFFEF4444, 0xFFA855F7, 0xFFFFFFFF, 0xFF475569, 0xFF0A0D14};
    private int[] undoBuf = null;

    private String query = "", activeItem = "diamond_sword", status = "Pick an item & paint!", variantDraft = "";
    private int statusCol = PolyUI.TEXT_MUTED, canvasSize = 16, frameIdx = 0, tool = 0, brushIdx = 0, frameTime = 4;
    private int activeColor = 0xFF38BDF8, oldColor = 0xFF38BDF8, listScroll = 0, modal = 0; // 0=none,1=pack,2=var,3=color
    private int lastGx = -1, lastGy = -1, prevLastFrame = -1, cDrag = -1; // cDrag: 0=SV,1=Hue,2=R,3=G,4=B,5=A
    private float hue = 0.55f, sat = 0.77f, val = 0.97f, zoom = 1.0f, panX = 0.0f, panY = 0.0f, animClock = 0.0f;
    private boolean mirrorX = false, interpolate = false, painting = false, erasing = false, panning = false, canvasDirty = true;
    private double panLastX = 0, panLastY = 0;
    private long lastFrameNs = 0L;

    private DynamicTexture canvasTex = null, previewTex = null;
    private Identifier canvasId = null, previewId = null;
    private int canvasTexSize = 0;

    private EditBox searchBox, delayBox, varBox, hexBox;
    private int panelX, panelW, headerY, bodyY, bodyH, dockY, leftW, rightW, gridX, gridY, gridSize;
    private int rx, palY, prevX, prevY, prevS, frY, tbY, colBtnY;

    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnFromPack = new PolyUI.Btn("From Pack", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnVariants = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnSize = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnBrush = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnUndo = new PolyUI.Btn("Undo", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnClear = new PolyUI.Btn("Clear", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnMirror = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnFPrev = new PolyUI.Btn("< Prev", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnFNext = new PolyUI.Btn("Next >", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnAddFrame = new PolyUI.Btn("+ Add", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnDelFrame = new PolyUI.Btn("- Del", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnDelayMinus = new PolyUI.Btn("-", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDelayPlus = new PolyUI.Btn("+", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnInterp = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnSaveVar = new PolyUI.Btn("+ Save", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnRevert = new PolyUI.Btn("Revert Item", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnSave = new PolyUI.Btn("Save & Apply", PolyUI.Btn.PRIMARY);

    public LiteTextureEditorScreen(Screen parent) {
        super(Component.literal("Texture & Sprite Editor"));
        this.parent = parent;
        this.frames.add(new int[16 * 16]);
        syncHsvFromColor();
    }

    @Override
    protected void init() {
        int padX = Math.max(8, Math.min(20, this.width / 32));
        this.panelW = Math.min(620, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 8; this.bodyY = 48; this.dockY = this.height - 38;
        this.bodyH = Math.max(180, this.dockY - 6 - this.bodyY);
        this.leftW = Math.min(132, Math.max(102, this.panelW / 4));
        this.rightW = Math.min(174, Math.max(144, (int) (this.panelW * 0.28f)));

        setRect(this.btnBack, this.panelX + this.panelW - 50, this.headerY + 6, 42, 22);
        setRect(this.btnVariants, this.btnBack.x - 84, this.headerY + 6, 78, 22);
        setRect(this.btnFromPack, this.btnVariants.x - 68, this.headerY + 6, 62, 22);
        setRect(this.btnSave, this.panelX + this.panelW - 94, this.dockY + 5, 86, 22);
        setRect(this.btnRevert, this.btnSave.x - 78, this.dockY + 5, 72, 22);

        String prevQ = this.searchBox != null ? this.searchBox.getValue() : this.query;
        this.searchBox = makeBox(this.panelX + 24, this.bodyY + 12, this.leftW - 34, 36, "Search item...", prevQ);
        this.searchBox.setResponder(v -> { this.query = v == null ? "" : v.trim().toLowerCase(Locale.ROOT); this.listScroll = 0; filterItems(); });
        setRect(this.btnCat, this.panelX + 6, this.bodyY + 29, this.leftW - 50, 16);
        setRect(this.btnLists, this.btnCat.x + this.btnCat.w + 3, this.bodyY + 29, 35, 16);
        int lmw = Math.min(316, this.panelW - 24), lmx = (this.width - lmw) / 2, lmy = Math.max(20, (this.height - 208) / 2);
        this.listNameBox = makeBox(lmx + 14, lmy + 36, lmw - 156, 24, "List / sublist name...", this.listDraft);
        this.listNameBox.setResponder(v -> this.listDraft = v == null ? "" : v);
        this.listNameBox.setVisible(this.modal == 4);
        this.addRenderableWidget(this.listNameBox);
        setRect(this.btnListParent, lmx + lmw - 134, lmy + 32, 74, 20);
        setRect(this.btnListCreate, lmx + lmw - 56, lmy + 32, 46, 20);
        this.addRenderableWidget(this.searchBox);

        int midX = this.panelX + this.leftW + 6, midW = this.panelW - this.leftW - this.rightW - 12;
        this.gridSize = Math.max(96, Math.min(midW - 16, this.bodyH - 52));
        this.gridX = midX + (midW - this.gridSize) / 2; this.gridY = this.bodyY + 26;
        this.tbY = this.gridY + this.gridSize + 6;
        int tw = (midW - 28) / 5;
        setRect(this.btnSize, midX + 6, this.tbY, tw, 18);
        setRect(this.btnBrush, this.btnSize.x + tw + 4, this.tbY, tw, 18);
        setRect(this.btnMirror, this.btnBrush.x + tw + 4, this.tbY, tw, 18);
        setRect(this.btnUndo, this.btnMirror.x + tw + 4, this.tbY, tw, 18);
        setRect(this.btnClear, this.btnUndo.x + tw + 4, this.tbY, midW - 12 - (tw + 4) * 4, 18);

        this.rx = this.panelX + this.panelW - this.rightW;
        this.prevS = 40; this.prevX = this.rx + (this.rightW - this.prevS) / 2; this.prevY = this.bodyY + 18;
        this.frY = this.prevY + this.prevS + 6;
        int rw = this.rightW - 16;
        setRect(this.btnFPrev, this.rx + 8, this.frY, 44, 18);
        setRect(this.btnFNext, this.rx + this.rightW - 52, this.frY, 44, 18);
        setRect(this.btnAddFrame, this.rx + 8, this.frY + 22, (rw - 4) / 2, 17);
        setRect(this.btnDelFrame, this.btnAddFrame.x + this.btnAddFrame.w + 4, this.frY + 22, (rw - 4) / 2, 17);

        int dy = this.frY + 43;
        setRect(this.btnDelayMinus, this.rx + 8, dy, 18, 17);
        setRect(this.btnDelayPlus, this.rx + 56, dy, 18, 17);
        this.delayBox = makeBox(this.rx + 29, dy + 4, 24, 3, "4", String.valueOf(this.frameTime));
        this.delayBox.setResponder(v -> { try { this.frameTime = Math.max(1, Math.min(200, Integer.parseInt(v.trim()))); } catch (Exception ignored) {} });
        this.addRenderableWidget(this.delayBox);
        setRect(this.btnInterp, this.btnDelayPlus.x + 22, dy, this.rx + this.rightW - 8 - (this.btnDelayPlus.x + 22), 17);

        this.colBtnY = dy + 22;
        this.palY = this.colBtnY + 26;

        int mw = Math.min(300, this.panelW - 30), mx = (this.width - mw) / 2, my = Math.max(24, (this.height - 200) / 2);
        this.varBox = makeBox(mx + 14, my + 34, mw - 86, 28, "Variant name...", this.variantDraft);
        this.varBox.setResponder(v -> this.variantDraft = v == null ? "" : v);
        this.varBox.setVisible(this.modal == 2);
        this.addRenderableWidget(this.varBox);
        setRect(this.btnSaveVar, mx + mw - 64, my + 29, 54, 20);

        int cmw = Math.min(320, this.panelW - 24), cmx = (this.width - cmw) / 2, cmy = Math.max(18, (this.height - 216) / 2);
        this.hexBox = makeBox(cmx + 148, cmy + 145, 74, 9, "#38BDF8", fmtHex(this.activeColor));
        this.hexBox.setResponder(v -> {
            String h = v == null ? "" : v.replace("#", "").trim();
            if (h.length() == 6 || h.length() == 8) {
                try { int p = (int) Long.parseLong(h, 16); this.activeColor = h.length() == 6 ? (0xFF000000 | p) : p; syncHsvFromColor(); } catch (Exception ignored) {}
            }
        });
        this.hexBox.setVisible(this.modal == 3);
        this.addRenderableWidget(this.hexBox);

        if (this.allItems.isEmpty()) { discoverItems(); filterItems(); loadItem(this.activeItem); }
        this.canvasDirty = true;
    }

    private EditBox makeBox(int x, int y, int w, int max, String hint, String val) {
        EditBox b = new EditBox(this.font, x, y, Math.max(16, w), 12, Component.literal(hint));
        b.setBordered(false); b.setMaxLength(max); b.setTextColor(PolyUI.TEXT_PRIMARY);
        b.setHint(Component.literal(hint)); b.setValue(val == null ? "" : val); return b;
    }

    private void discoverItems() {
        this.allItems.clear(); this.byCat.clear();
        try {
            Map<Identifier, Resource> res = this.minecraft.getResourceManager().listResources("textures/item",
                    id -> id.getNamespace().equals("minecraft") && id.getPath().endsWith(".png"));
            for (Identifier id : res.keySet()) {
                String p = id.getPath();
                if (p.startsWith("textures/item/") && p.endsWith(".png")) {
                    String k = p.substring("textures/item/".length(), p.length() - 4);
                    if (!k.contains("/")) this.allItems.add(k);
                }
            }
            this.allItems.sort(String.CASE_INSENSITIVE_ORDER);
        } catch (Throwable ignored) {}
        if (this.allItems.isEmpty()) this.allItems.addAll(List.of("diamond_sword", "diamond_pickaxe", "diamond_axe", "ender_pearl", "golden_apple", "totem_of_undying", "water_bucket", "bow", "apple"));
    }

    private void filterItems() {
        if (this.byCat.isEmpty()) {
            for (int i = 0; i < 8; i++) this.byCat.add(new ArrayList<>());
            for (String k : this.allItems) this.byCat.get(categorize(k)).add(k);
        }
        this.displayRows.clear();
        List<LiteTextureListStore.CustomList> topCustom = LiteTextureListStore.topLevel();
        for (int c = 0; c < 8; c++) {
            if (this.catFilter >= 0 && this.catFilter != c) continue;
            List<LiteTextureListStore.CustomList> subs = LiteTextureListStore.childrenOf(CAT_NAMES[c]);
            List<String> hits = new ArrayList<>();
            for (String k : this.byCat.get(c)) if (this.query.isEmpty() || k.contains(this.query)) hits.add(k);
            if (hits.isEmpty() && subs.isEmpty()) continue;
            if (this.catFilter < 0) {
                boolean shut = this.collapsed[c] && this.query.isEmpty();
                this.displayRows.add(new ListRow(true, c, 0, (shut ? "▸ " : "▾ ") + CAT_NAMES[c] + " (" + hits.size() + ")", "", CAT_NAMES[c], null));
                if (shut) continue;
            }
            for (LiteTextureListStore.CustomList sub : subs) appendCustomList(sub, 1, c);
            for (String k : hits) this.displayRows.add(new ListRow(false, c, 0, k, k, "", null));
        }
        for (int i = 0; i < topCustom.size(); i++) {
            int fIdx = 8 + i;
            if (this.catFilter >= 0 && this.catFilter != fIdx) continue;
            appendCustomList(topCustom.get(i), 0, -1);
        }
    }

    private void appendCustomList(LiteTextureListStore.CustomList cl, int indent, int parentCat) {
        List<String> hits = new ArrayList<>();
        for (String k : cl.items) if (this.query.isEmpty() || k.contains(this.query)) hits.add(k);
        List<LiteTextureListStore.CustomList> subs = LiteTextureListStore.childrenOf(cl.name);
        if (!this.query.isEmpty() && hits.isEmpty() && subs.isEmpty()) return;
        String key = cl.parentCat + "/" + cl.name;
        boolean shut = this.closedCustom.contains(key) && this.query.isEmpty();
        this.displayRows.add(new ListRow(true, parentCat, indent, (shut ? "▸ " : "▾ ") + cl.name + " (" + hits.size() + ")", "", key, cl));
        if (shut) return;
        for (LiteTextureListStore.CustomList ch : subs) appendCustomList(ch, indent + 1, parentCat);
        for (String k : hits) this.displayRows.add(new ListRow(false, parentCat, indent + 1, k, k, "", cl));
    }

    private static int categorize(String k) {
        if (k.contains("music_disc") || k.contains("banner") || k.contains("painting") || k.contains("item_frame") || k.contains("armor_stand") || k.contains("candle") || k.contains("lantern") || k.contains("campfire") || k.contains("flower_pot") || k.endsWith("_sign") || k.endsWith("_door") || k.endsWith("_bed") || k.equals("firework_star") || k.endsWith("_head") || k.endsWith("_skull")) return 6;
        if (k.contains("sword") || k.equals("bow") || k.equals("crossbow") || k.equals("trident") || k.equals("mace") || k.contains("arrow") || k.equals("shield") || k.contains("helmet") || k.contains("chestplate") || k.contains("leggings") || k.contains("boots") || k.contains("horse_armor") || k.contains("wolf_armor") || k.contains("totem") || k.equals("wind_charge") || k.equals("end_crystal") || k.equals("firework_rocket") || k.equals("fire_charge")) return 0;
        if (k.equals("milk_bucket") || k.equals("honey_bottle") || k.contains("apple") || k.equals("bread") || k.contains("beef") || k.contains("porkchop") || k.contains("chicken") || k.contains("mutton") || k.equals("cooked_rabbit") || k.equals("rabbit") || k.contains("cod") || k.contains("salmon") || k.equals("tropical_fish") || k.equals("pufferfish") || k.contains("potato") || k.equals("carrot") || k.equals("golden_carrot") || k.equals("beetroot") || k.equals("melon_slice") || k.contains("berries") || k.equals("cookie") || k.equals("cake") || k.contains("pie") || k.contains("stew") || k.contains("soup") || k.equals("chorus_fruit") || k.equals("dried_kelp") || k.equals("sugar") || k.equals("egg")) return 2;
        if (k.contains("potion") || k.equals("glass_bottle") || k.equals("dragon_breath") || k.equals("experience_bottle") || k.equals("blaze_powder") || k.equals("ghast_tear") || k.equals("fermented_spider_eye") || k.equals("nether_wart") || k.equals("magma_cream") || k.equals("brewing_stand") || k.equals("cauldron") || k.equals("glistering_melon_slice")) return 3;
        if (k.contains("redstone") || k.equals("repeater") || k.equals("comparator") || k.equals("hopper") || k.equals("observer") || k.contains("piston") || k.equals("lever") || k.contains("rail") || k.equals("tnt")) return 5;
        if (k.contains("pickaxe") || k.endsWith("_axe") || k.contains("shovel") || k.endsWith("_hoe") || k.equals("shears") || k.equals("flint_and_steel") || k.equals("fishing_rod") || k.equals("spyglass") || k.equals("brush") || k.contains("compass") || k.equals("clock") || k.equals("lead") || k.contains("bucket") || k.equals("saddle") || k.contains("boat") || k.contains("raft") || k.contains("minecart") || k.contains("bundle") || k.equals("elytra") || k.equals("name_tag") || k.contains("on_a_stick") || k.equals("bone_meal") || k.equals("flint")) return 1;
        if (k.contains("ingot") || k.contains("nugget") || k.startsWith("raw_") || k.contains("diamond") || k.contains("emerald") || k.contains("coal") || k.contains("quartz") || k.contains("amethyst") || k.contains("lapis") || k.contains("prismarine") || k.contains("netherite") || k.contains("copper") || k.contains("gold") || k.contains("iron") || k.equals("stick") || k.equals("string") || k.equals("feather") || k.equals("leather") || k.equals("bone") || k.equals("slime_ball") || k.contains("ender_") || k.endsWith("_rod") || k.equals("paper") || k.contains("book") || k.contains("clay") || k.contains("brick") || k.endsWith("_dye") || k.contains("shell") || k.equals("echo_shard") || k.contains("disc_fragment") || k.contains("smithing_template") || k.contains("pattern") || k.contains("sherd") || k.contains("seeds") || k.equals("wheat") || k.equals("gunpowder") || k.equals("glowstone_dust") || k.equals("phantom_membrane") || k.equals("spider_eye") || k.equals("honeycomb") || k.contains("ink_sac") || k.contains("scute") || k.contains("resin")) return 4;
        return 7;
    }

    private void applyLoaded(LiteTexturePackStore.LoadedTex dec, String msg, int col) {
        this.frames.clear();
        this.canvasSize = LiteTexturePackStore.snapAllowedSize(dec.size);
        this.frames.addAll(dec.frames);
        if (this.frames.isEmpty()) this.frames.add(new int[this.canvasSize * this.canvasSize]);
        this.frameIdx = 0; this.undoBuf = null; this.frameTime = Math.max(1, Math.min(200, dec.frameTime));
        this.interpolate = dec.interpolate; this.zoom = 1.0f; this.panX = 0.0f; this.panY = 0.0f;
        if (this.delayBox != null) this.delayBox.setValue(String.valueOf(this.frameTime));
        captureClean();
        this.status = msg; this.statusCol = col; this.canvasDirty = true;
    }

    private void loadItem(String key) {
        this.activeItem = key; LiteTexturePackStore.preloadVariantsAsync(key);
        LiteTexturePackStore.LoadedTex ov = LiteTexturePackStore.loadOverride(this.minecraft, key);
        if (ov != null && !ov.frames.isEmpty()) { applyLoaded(ov, "Custom (" + ov.frames.size() + "f x" + ov.size + ")", PolyUI.GREEN); return; }
        try {
            Optional<Resource> res = this.minecraft.getResourceManager().getResource(Identifier.withDefaultNamespace("textures/item/" + key + ".png"));
            if (res.isPresent()) try (InputStream in = res.get().open(); NativeImage img = NativeImage.read(in)) {
                applyLoaded(LiteTexturePackStore.decodeStrip(img), "Vanilla x" + LiteTexturePackStore.snapAllowedSize(img.getWidth()), PolyUI.TEXT_MUTED); return;
            }
        } catch (Throwable ignored) {}
        this.frames.clear(); this.canvasSize = 16; this.frames.add(new int[256]); this.frameIdx = 0; this.undoBuf = null;
        this.zoom = 1.0f; this.panX = 0.0f; this.panY = 0.0f; captureClean(); this.status = "Blank x16"; this.statusCol = PolyUI.AMBER; this.canvasDirty = true;
    }

    private void captureClean() {
        this.cleanSize = this.canvasSize;
        this.cleanFrames.clear();
        for (int[] f : this.frames) this.cleanFrames.add(f.clone());
    }

    private void cycleCanvasSize() {
        if (this.cleanFrames.size() != this.frames.size()) captureClean();
        int[] sz = LiteTexturePackStore.ALLOWED_SIZES; int idx = 1;
        for (int i = 0; i < sz.length; i++) if (sz[i] == this.canvasSize) { idx = i; break; }
        int next = sz[(idx + 1) % sz.length];
        for (int i = 0; i < this.frames.size(); i++) {
            this.frames.set(i, LiteTexturePackStore.resample(this.cleanFrames.get(i), this.cleanSize, next));
        }
        this.canvasSize = next; this.undoBuf = null; this.zoom = 1.0f; this.panX = 0.0f; this.panY = 0.0f;
        this.canvasDirty = true;
        this.status = "Canvas: x" + next + (next >= 64 ? " (scroll to zoom!)" : ""); this.statusCol = PolyUI.SKY;
    }

    private void syncTextures(int fa, int fb, float blend) {
        if (this.minecraft == null) return;
        int S = this.canvasSize;
        if (this.canvasTex == null || this.canvasTexSize != S) {
            releaseTex(); this.canvasTexSize = S;
            this.canvasId = Identifier.fromNamespaceAndPath("liteclient", "texed_c_" + TEX_SEQ.incrementAndGet());
            this.previewId = Identifier.fromNamespaceAndPath("liteclient", "texed_p_" + TEX_SEQ.incrementAndGet());
            this.canvasTex = new DynamicTexture(() -> this.canvasId.toString(), new NativeImage(S, S, false));
            this.previewTex = new DynamicTexture(() -> this.previewId.toString(), new NativeImage(S, S, false));
            this.minecraft.getTextureManager().register(this.canvasId, this.canvasTex);
            this.minecraft.getTextureManager().register(this.previewId, this.previewTex);
            this.canvasDirty = true; this.prevLastFrame = -1;
        }
        if (this.canvasDirty) {
            NativeImage img = this.canvasTex.getPixels(); int[] px = this.frames.get(this.frameIdx);
            for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) img.setPixel(x, y, px[y * S + x]);
            this.canvasTex.upload(); this.canvasDirty = false;
        }
        if (this.interpolate || this.prevLastFrame != fa) {
            this.prevLastFrame = fa; NativeImage pImg = this.previewTex.getPixels();
            int[] pA = this.frames.get(fa), pB = this.frames.get(fb); boolean doLerp = this.interpolate && this.frames.size() > 1;
            for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) pImg.setPixel(x, y, doLerp ? PolyUI.lerpColor(pA[y * S + x], pB[y * S + x], blend) : pA[y * S + x]);
            this.previewTex.upload();
        }
    }

    private void releaseTex() {
        if (this.minecraft != null) {
            if (this.canvasId != null) this.minecraft.getTextureManager().release(this.canvasId);
            if (this.previewId != null) this.minecraft.getTextureManager().release(this.previewId);
        }
        this.canvasTex = null; this.previewTex = null; this.canvasId = null; this.previewId = null; this.canvasTexSize = 0;
    }

    private void saveUndo() { this.undoBuf = this.frames.get(this.frameIdx).clone(); }
    private void pushRecent(int c) {
        if ((c >>> 24) == 0) return;
        for (int i = 0; i < this.recentColors.length; i++) if (this.recentColors[i] == c) return;
        System.arraycopy(this.recentColors, 0, this.recentColors, 1, this.recentColors.length - 1);
        this.recentColors[0] = c;
    }
    private void drawLine(int x0, int y0, int x1, int y1, boolean erase) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) applyToolAt(x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps, erase);
    }
    private void applyToolAt(int gx, int gy, boolean forceErase) {
        int S = this.canvasSize; if (gx < 0 || gx >= S || gy < 0 || gy >= S) return;
        int[] px = this.frames.get(this.frameIdx);
        if (!forceErase && this.tool == 3) { int c = px[gy * S + gx]; if ((c >>> 24) > 0) { this.activeColor = c; syncHsvFromColor(); pushRecent(c); } this.tool = 0; return; }
        if (!forceErase && this.tool == 2) { floodFill(px, S, gx, gy, px[gy * S + gx], this.activeColor); this.canvasDirty = true; pushRecent(this.activeColor); return; }
        int col = (forceErase || this.tool == 1) ? 0x00000000 : this.activeColor;
        int br = BRUSH_SIZES[this.brushIdx], half = br / 2;
        for (int dy = 0; dy < br; dy++) for (int dx = 0; dx < br; dx++) {
            int tx = gx - half + dx, ty = gy - half + dy;
            if (tx < 0 || tx >= S || ty < 0 || ty >= S) continue;
            if (px[ty * S + tx] != col) { px[ty * S + tx] = col; this.canvasDirty = true; }
            if (this.mirrorX && px[ty * S + (S - 1 - tx)] != col) { px[ty * S + (S - 1 - tx)] = col; this.canvasDirty = true; }
        }
        if (col != 0) pushRecent(col);
    }
    private void floodFill(int[] px, int S, int x, int y, int target, int rep) {
        if (target == rep) return; int[] st = new int[S * S + 4]; int top = 0; st[top++] = y * S + x;
        while (top > 0) {
            int idx = st[--top]; if (px[idx] != target) continue;
            px[idx] = rep; int ix = idx % S, iy = idx / S;
            if (ix > 0 && top < st.length - 4) st[top++] = idx - 1; if (ix < S - 1 && top < st.length - 4) st[top++] = idx + 1;
            if (iy > 0 && top < st.length - 4) st[top++] = idx - S; if (iy < S - 1 && top < st.length - 4) st[top++] = idx + S;
        }
    }
    private void syncHsvFromColor() {
        float r = ((this.activeColor >>> 16) & 255) / 255f, g = ((this.activeColor >>> 8) & 255) / 255f, b = (this.activeColor & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        this.val = max; this.sat = max == 0 ? 0 : d / max;
        if (d == 0) this.hue = 0;
        else if (max == r) this.hue = ((g - b) / d + (g < b ? 6 : 0)) / 6f;
        else if (max == g) this.hue = ((b - r) / d + 2) / 6f;
        else this.hue = ((r - g) / d + 4) / 6f;
    }
    private static int hsvArgb(float h, float s, float v, int a) {
        float hh = (h - (float) Math.floor(h)) * 6f; int f = (int) hh; float rem = hh - f;
        float p = v * (1 - s), q = v * (1 - rem * s), t = v * (1 - (1 - rem) * s);
        float r, g, b;
        switch (f) { case 0 -> { r = v; g = t; b = p; } case 1 -> { r = q; g = v; b = p; } case 2 -> { r = p; g = v; b = t; } case 3 -> { r = p; g = q; b = v; } case 4 -> { r = t; g = p; b = v; } default -> { r = v; g = p; b = q; } }
        return ((a & 255) << 24) | (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
    }
    private static String fmtHex(int argb) { return String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF); }

    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private void clampPan() { float lim = Math.max(0.0f, this.canvasSize * (1.0f - 1.0f / this.zoom)); this.panX = Math.max(0.0f, Math.min(lim, this.panX)); this.panY = Math.max(0.0f, Math.min(lim, this.panY)); }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float d) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1e9f);
        this.lastFrameNs = now; this.animClock += dt * 20.0f;
        int nF = this.frames.size(), ft = Math.max(1, this.frameTime);
        float fPos = (this.animClock / ft) % Math.max(1, nF);
        int fa = ((int) fPos) % nF, fb = (fa + 1) % nF; float blend = fPos - (int) fPos;
        if (this.canvasSize >= 64) syncTextures(fa, fb, blend);

        LiteConfig cfg = LiteConfig.get();
        if (cfg.lowSpecMode) g.fill(0, 0, this.width, this.height, PolyUI.BG_BASE);
        else PolyUI.drawBackdrop(g, this.width, this.height);

        PolyUI.drawCard(g, this.panelX, this.headerY, this.panelW, 34, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 14, PolyUI.ACCENT);
        g.text(this.font, "Textures", this.panelX + 22, this.headerY + 13, PolyUI.TEXT_PRIMARY, true);
        int stX = this.panelX + 22 + this.font.width("Textures") + 8;
        g.text(this.font, this.font.plainSubstrByWidth(this.activeItem + " • " + this.status, Math.max(30, this.btnFromPack.x - stX - 8)), stX, this.headerY + 13, this.statusCol, false);
        this.btnFromPack.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnVariants.draw(g, this.font, mx, my, this.modal == 0, dt);
        g.centeredText(this.font, "Variants (" + LiteTexturePackStore.listVariants(this.activeItem).size() + ")", this.btnVariants.x + this.btnVariants.w / 2, this.btnVariants.y + 7, PolyUI.SKY);
        this.btnBack.draw(g, this.font, mx, my, this.modal == 0, dt);

        PolyUI.drawCard(g, this.panelX, this.bodyY, this.leftW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        PolyUI.drawCard(g, this.panelX + 6, this.bodyY + 6, this.leftW - 12, 20, 5, PolyUI.INPUT_BG, this.searchBox != null && this.searchBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.panelX + 11, this.bodyY + 12, PolyUI.TEXT_DIM);
        this.btnCat.draw(g, this.font, mx, my, this.modal == 0, dt);
        List<LiteTextureListStore.CustomList> _tc = LiteTextureListStore.topLevel();
        String catLbl = this.catFilter < 0 ? "All" : (this.catFilter < 8 ? CAT_NAMES[this.catFilter] : (this.catFilter - 8 < _tc.size() ? _tc.get(this.catFilter - 8).name : "All"));
        int catCol = this.catFilter < 0 ? PolyUI.ACCENT_HOVER : (this.catFilter < 8 ? CAT_COLS[this.catFilter] : PolyUI.SKY);
        g.centeredText(this.font, this.font.plainSubstrByWidth(catLbl, this.btnCat.w - 8), this.btnCat.x + this.btnCat.w / 2, this.btnCat.y + 4, catCol);
        this.btnLists.draw(g, this.font, mx, my, this.modal == 0, dt);
        int lTop = this.bodyY + 48, lBot = this.bodyY + this.bodyH - 6;
        g.enableScissor(this.panelX + 4, lTop, this.panelX + this.leftW - 4, lBot);
        for (int i = Math.max(0, this.listScroll / 18); i < this.displayRows.size(); i++) {
            int ry = lTop + i * 18 - this.listScroll; if (ry > lBot) break;
            ListRow row = this.displayRows.get(i);
            boolean hov = this.modal == 0 && hit(mx, my, this.panelX + 6, ry, this.leftW - 12, 16);
            int ind = row.indent() * 7;
            if (row.header()) {
                int hc = row.custom() != null ? PolyUI.SKY : CAT_COLS[Math.max(0, row.cat())];
                PolyUI.roundedFill(g, this.panelX + 6 + ind, ry, Math.max(20, this.leftW - 12 - ind), 16, 4, PolyUI.withAlpha(hc, hov ? 0x36 : 0x20));
                g.text(this.font, this.font.plainSubstrByWidth(row.label(), Math.max(16, this.leftW - 18 - ind)), this.panelX + 10 + ind, ry + 4, hc, true);
            } else {
                String k = row.key(); boolean sel = k.equals(this.activeItem);
                if (sel || hov) PolyUI.roundedFill(g, this.panelX + 6 + ind, ry, Math.max(20, this.leftW - 12 - ind), 16, 4, sel ? PolyUI.CARD_SELECTED : PolyUI.CARD_HOVER);
                g.text(this.font, this.font.plainSubstrByWidth(k, Math.max(16, this.leftW - 22 - ind)), this.panelX + 12 + ind, ry + 4, sel ? PolyUI.ACCENT_HOVER : (LiteTexturePackStore.hasOverride(this.minecraft, k) ? PolyUI.GREEN : PolyUI.TEXT_MUTED), sel);
            }
        }
        g.disableScissor();

        // Center: tools + sharp zoomable canvas
        int midX = this.panelX + this.leftW + 6, midW = this.panelW - this.leftW - this.rightW - 12, tw = (midW - 20) / 4;
        PolyUI.drawCard(g, midX, this.bodyY, midW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        for (int i = 0; i < 4; i++) {
            int tx = midX + 6 + i * (tw + 3); boolean act = this.tool == i;
            PolyUI.drawCard(g, tx, this.bodyY + 6, tw, 16, 4, act ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, act ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
            g.centeredText(this.font, TOOLS[i], tx + tw / 2, this.bodyY + 10, act ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
        }
        renderCanvas(g);
        this.btnSize.draw(g, this.font, mx, my, this.modal == 0, dt); g.centeredText(this.font, "x" + this.canvasSize, this.btnSize.x + this.btnSize.w / 2, this.btnSize.y + 5, PolyUI.AMBER);
        this.btnBrush.draw(g, this.font, mx, my, this.modal == 0, dt); g.centeredText(this.font, BRUSH_SIZES[this.brushIdx] + "px", this.btnBrush.x + this.btnBrush.w / 2, this.btnBrush.y + 5, PolyUI.SKY);
        this.btnMirror.draw(g, this.font, mx, my, this.modal == 0, dt); g.centeredText(this.font, this.mirrorX ? "Mir ON" : "Mir OFF", this.btnMirror.x + this.btnMirror.w / 2, this.btnMirror.y + 5, this.mirrorX ? PolyUI.GREEN : PolyUI.TEXT_MUTED);
        this.btnUndo.enabled = this.undoBuf != null; this.btnUndo.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnClear.draw(g, this.font, mx, my, this.modal == 0, dt);

        // Right: Live preview + frame buttons + delay + color picker trigger + quick swatches
        PolyUI.drawCard(g, this.rx, this.bodyY, this.rightW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        g.centeredText(this.font, "Live • x" + this.canvasSize, this.rx + this.rightW / 2, this.bodyY + 6, PolyUI.TEXT_MUTED);
        PolyUI.drawCard(g, this.prevX - 2, this.prevY - 2, this.prevS + 4, this.prevS + 4, 6, PolyUI.INPUT_BG, PolyUI.ACCENT, 0, false);
        int S = this.canvasSize;
        if (S >= 64 && this.previewId != null) g.blit(RenderPipelines.GUI_TEXTURED, this.previewId, this.prevX, this.prevY, 0f, 0f, this.prevS, this.prevS, this.prevS, this.prevS);
        else {
            int[] pA = this.frames.get(fa), pB = this.frames.get(fb);
            for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
                int col = (this.interpolate && nF > 1) ? PolyUI.lerpColor(pA[y * S + x], pB[y * S + x], blend) : pA[y * S + x];
                if ((col >>> 24) > 0) g.fill(this.prevX + (x * this.prevS) / S, this.prevY + (y * this.prevS) / S, this.prevX + ((x + 1) * this.prevS) / S, this.prevY + ((y + 1) * this.prevS) / S, col);
            }
        }
        this.btnFPrev.enabled = this.frameIdx > 0; this.btnFNext.enabled = this.frameIdx < nF - 1;
        this.btnFPrev.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnFNext.draw(g, this.font, mx, my, this.modal == 0, dt);
        g.centeredText(this.font, (this.frameIdx + 1) + "/" + nF, this.rx + this.rightW / 2, this.frY + 5, PolyUI.TEXT_PRIMARY);
        this.btnAddFrame.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnDelFrame.enabled = nF > 1; this.btnDelFrame.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnDelayMinus.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnDelayPlus.draw(g, this.font, mx, my, this.modal == 0, dt);
        PolyUI.drawCard(g, this.rx + 26, this.frY + 43, 29, 17, 4, PolyUI.INPUT_BG, this.delayBox != null && this.delayBox.isFocused() ? PolyUI.AMBER : PolyUI.BORDER, 0, false);
        this.btnInterp.draw(g, this.font, mx, my, this.modal == 0, dt); g.centeredText(this.font, this.interpolate ? "Fade ON" : "Fade OFF", this.btnInterp.x + this.btnInterp.w / 2, this.btnInterp.y + 5, this.interpolate ? PolyUI.GREEN : PolyUI.TEXT_MUTED);

        // Big active Color button -> opens Pro Color Picker Modal
        boolean ch = this.modal == 0 && hit(mx, my, this.rx + 8, this.colBtnY, this.rightW - 16, 22);
        PolyUI.drawCard(g, this.rx + 8, this.colBtnY, this.rightW - 16, 22, 6, ch ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, ch ? PolyUI.ACCENT : PolyUI.BORDER, PolyUI.SHEEN, false);
        PolyUI.roundedFill(g, this.rx + 12, this.colBtnY + 4, 14, 14, 3, this.activeColor);
        PolyUI.roundedOutline(g, this.rx + 12, this.colBtnY + 4, 14, 14, 3, PolyUI.BORDER_HOVER);
        g.text(this.font, fmtHex(this.activeColor) + " • Color", this.rx + 31, this.colBtnY + 7, PolyUI.TEXT_PRIMARY, false);

        int sw = (this.rightW - 16) / 6;
        for (int i = 0; i < 24; i++) {
            int sx = this.rx + 8 + (i % 6) * sw, sy = this.palY + (i / 6) * 12;
            if (sy + 10 > this.bodyY + this.bodyH - 4) break;
            g.fill(sx, sy, sx + sw - 2, sy + 10, PALETTE[i]);
            if (PALETTE[i] == this.activeColor) g.outline(sx - 1, sy - 1, sw, 12, 0xFFFFFFFF);
        }

        PolyUI.drawCard(g, this.panelX, this.dockY, this.panelW, 32, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, false);
        g.text(this.font, String.format(Locale.ROOT, "Zoom %.1fx • Delay %dt (%.2fs) • Scroll to zoom", this.zoom, ft, ft * 0.05f), this.panelX + 10, this.dockY + 12, PolyUI.TEXT_DIM, false);
        this.btnRevert.enabled = LiteTexturePackStore.hasOverride(this.minecraft, this.activeItem);
        this.btnRevert.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnSave.draw(g, this.font, mx, my, this.modal == 0, dt);
        super.extractRenderState(g, mx, my, d);

        if (this.modal == 1) renderPackModal(g, mx, my);
        else if (this.modal == 2) renderVariantsModal(g, mx, my, dt);
        else if (this.modal == 3) renderColorModal(g, mx, my, dt);
        else if (this.modal == 4) renderListsModal(g, mx, my, dt);
    }

    private void renderCanvas(GuiGraphicsExtractor g) {
        int S = this.canvasSize; float vis = S / this.zoom;
        clampPan();
        g.enableScissor(this.gridX, this.gridY, this.gridX + this.gridSize, this.gridY + this.gridSize);
        g.fill(this.gridX, this.gridY, this.gridX + this.gridSize, this.gridY + this.gridSize, 0xFF151A26);
        int xStart = Math.max(0, (int) Math.floor(this.panX)), xEnd = Math.min(S, (int) Math.ceil(this.panX + vis));
        int yStart = Math.max(0, (int) Math.floor(this.panY)), yEnd = Math.min(S, (int) Math.ceil(this.panY + vis));
        float pxSc = this.gridSize / vis;

        if (vis <= 64.0f) {
            for (int y = yStart; y < yEnd; y++) {
                int y0 = this.gridY + (int) Math.floor((y - this.panY) * pxSc), y1 = this.gridY + (int) Math.ceil((y + 1 - this.panY) * pxSc);
                for (int x = xStart; x < xEnd; x++) if (((x + y) & 1) == 0) {
                    int x0 = this.gridX + (int) Math.floor((x - this.panX) * pxSc), x1 = this.gridX + (int) Math.ceil((x + 1 - this.panX) * pxSc);
                    g.fill(x0, y0, x1, y1, 0xFF1F2636);
                }
            }
        } else {
            int chk = Math.max(4, this.gridSize / 16);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) if (((x + y) & 1) == 0)
                g.fill(this.gridX + x * chk, this.gridY + y * chk, this.gridX + (x + 1) * chk, this.gridY + (y + 1) * chk, 0xFF1F2636);
        }

        if (S >= 64 && vis > 64.0f && this.canvasId != null) {
            int rw = Math.max(1, Math.round(vis));
            g.blit(RenderPipelines.GUI_TEXTURED, this.canvasId, this.gridX, this.gridY, this.panX, this.panY, this.gridSize, this.gridSize, rw, rw, S, S);
        } else {
            int[] curPx = this.frames.get(this.frameIdx);
            for (int y = yStart; y < yEnd; y++) {
                int y0 = this.gridY + (int) Math.floor((y - this.panY) * pxSc), y1 = this.gridY + (int) Math.ceil((y + 1 - this.panY) * pxSc);
                for (int x = xStart; x < xEnd; x++) {
                    int p = curPx[y * S + x]; if ((p >>> 24) == 0) continue;
                    int x0 = this.gridX + (int) Math.floor((x - this.panX) * pxSc), x1 = this.gridX + (int) Math.ceil((x + 1 - this.panX) * pxSc);
                    g.fill(x0, y0, x1, y1, p);
                }
            }
            if (pxSc >= 3.0f) {
                for (int x = xStart; x <= xEnd; x++) { int sx = this.gridX + Math.round((x - this.panX) * pxSc); g.fill(sx, this.gridY, sx + 1, this.gridY + this.gridSize, 0x24FFFFFF); }
                for (int y = yStart; y <= yEnd; y++) { int sy = this.gridY + Math.round((y - this.panY) * pxSc); g.fill(this.gridX, sy, this.gridX + this.gridSize, sy + 1, 0x24FFFFFF); }
            }
        }
        if (this.mirrorX) { int mx = this.gridX + Math.round(((S * 0.5f) - this.panX) * (this.gridSize / vis)); g.fill(mx, this.gridY, mx + 1, this.gridY + this.gridSize, 0xAA38BDF8); }
        g.disableScissor();
        g.outline(this.gridX - 1, this.gridY - 1, this.gridSize + 2, this.gridSize + 2, PolyUI.BORDER_HOVER);
    }

    private void renderColorModal(GuiGraphicsExtractor g, int mx, int my, float dt) {
        int mw = Math.min(320, this.panelW - 24), mh = 216, x = (this.width - mw) / 2, y = Math.max(18, (this.height - mh) / 2);
        g.fill(0, 0, this.width, this.height, 0xB805070C);
        PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.ACCENT, PolyUI.SHEEN, true);
        g.text(this.font, "Color Picker", x + 12, y + 10, PolyUI.TEXT_PRIMARY, true);
        g.text(this.font, "Click outside / ESC to done", x + mw - 126, y + 10, PolyUI.TEXT_DIM, false);

        // 2D Saturation/Value gradient square
        int svX = x + 12, svY = y + 26, svS = 104, cellS = 4;
        for (int gy = 0; gy < svS; gy += cellS) for (int gx = 0; gx < svS; gx += cellS) {
            g.fill(svX + gx, svY + gy, svX + gx + cellS, svY + gy + cellS, hsvArgb(this.hue, (float) gx / svS, 1.0f - (float) gy / svS, 255));
        }
        g.outline(svX - 1, svY - 1, svS + 2, svS + 2, PolyUI.BORDER_HOVER);
        int cx = svX + Math.round(this.sat * svS), cy = svY + Math.round((1.0f - this.val) * svS);
        g.outline(cx - 3, cy - 3, 6, 6, 0xFFFFFFFF);

        // Hue rainbow bar
        int hbX = svX + svS + 8, hbW = 14;
        for (int gy = 0; gy < svS; gy += 2) g.fill(hbX, svY + gy, hbX + hbW, svY + gy + 2, hsvArgb((float) gy / svS, 1.0f, 1.0f, 255));
        g.outline(hbX - 1, svY - 1, hbW + 2, svS + 2, PolyUI.BORDER_HOVER);
        int hy = svY + Math.round(this.hue * svS);
        g.fill(hbX - 2, hy - 1, hbX + hbW + 2, hy + 2, 0xFFFFFFFF);

        // RGBA sliders
        int sx = hbX + hbW + 10, sw = x + mw - 12 - sx;
        String[] lb = {"R", "G", "B", "A"}; int[] cc = {0xFFEF4444, 0xFF22C55E, 0xFF3B82F6, 0xFFCBD5E1};
        int[] cv = {(this.activeColor >>> 16) & 255, (this.activeColor >>> 8) & 255, this.activeColor & 255, (this.activeColor >>> 24) & 255};
        for (int i = 0; i < 4; i++) {
            int ry = svY + i * 26;
            g.text(this.font, lb[i] + " " + cv[i], sx, ry, cc[i], false);
            PolyUI.roundedFill(g, sx, ry + 11, sw, 6, 3, PolyUI.INPUT_BG);
            int fw = cv[i] == 0 ? 0 : Math.max(4, (sw * cv[i]) / 255);
            if (fw > 0) PolyUI.roundedFill(g, sx, ry + 11, fw, 6, 3, cc[i]);
            PolyUI.roundedFill(g, Math.max(sx, Math.min(sx + sw - 6, sx + fw - 3)), ry + 9, 6, 10, 3, 0xFFFFFFFF);
        }

        // Old vs New swatch + Hex box
        int rowY = y + 140;
        g.text(this.font, "Old / New", x + 12, rowY + 6, PolyUI.TEXT_MUTED, false);
        g.fill(x + 68, rowY, x + 102, rowY + 20, this.oldColor); g.outline(x + 68, rowY, 34, 20, PolyUI.BORDER_HOVER);
        g.fill(x + 104, rowY, x + 138, rowY + 20, this.activeColor); g.outline(x + 104, rowY, 34, 20, 0xFFFFFFFF);
        PolyUI.drawCard(g, x + 144, rowY + 1, 82, 18, 5, PolyUI.INPUT_BG, this.hexBox != null && this.hexBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        if (this.hexBox != null) this.hexBox.extractRenderState(g, mx, my, dt);

        // Recent colors
        g.text(this.font, "Recent", x + 12, y + 174, PolyUI.TEXT_DIM, false);
        for (int i = 0; i < this.recentColors.length; i++) {
            int rcx = x + 52 + i * 24; g.fill(rcx, y + 170, rcx + 20, y + 186, this.recentColors[i]);
            if (this.recentColors[i] == this.activeColor) g.outline(rcx - 1, y + 169, 22, 18, 0xFFFFFFFF);
        }
        g.text(this.font, "MC Palette: close to paint with " + fmtHex(this.activeColor), x + 12, y + 196, PolyUI.TEXT_DIM, false);
    }

    private void renderListsModal(GuiGraphicsExtractor g, int mx, int my, float dt) {
        int mw = Math.min(316, this.panelW - 24), mh = 208, x = (this.width - mw) / 2, y = Math.max(20, (this.height - mh) / 2);
        g.fill(0, 0, this.width, this.height, 0xB805070C);
        PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.SKY, PolyUI.SHEEN, true);
        g.text(this.font, "Custom Lists & Sublists", x + 12, y + 10, PolyUI.SKY, true);
        String ai = "Item: " + this.activeItem;
        g.text(this.font, this.font.plainSubstrByWidth(ai, mw - 140), x + mw - Math.min(this.font.width(ai), mw - 140) - 10, y + 10, PolyUI.TEXT_DIM, false);
        PolyUI.drawCard(g, x + 10, y + 32, mw - 148, 20, 5, PolyUI.INPUT_BG, this.listNameBox != null && this.listNameBox.isFocused() ? PolyUI.SKY : PolyUI.BORDER, 0, false);
        if (this.listNameBox != null) this.listNameBox.extractRenderState(g, mx, my, dt);
        this.btnListParent.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, this.font.plainSubstrByWidth(this.listParentPick.isEmpty() ? "Top-Level" : this.listParentPick, this.btnListParent.w - 6), this.btnListParent.x + this.btnListParent.w / 2, this.btnListParent.y + 6, PolyUI.AMBER);
        this.btnListCreate.draw(g, this.font, mx, my, true, dt);
        List<LiteTextureListStore.CustomList> lists = LiteTextureListStore.all();
        if (lists.isEmpty()) g.centeredText(this.font, "No custom lists yet — create one above!", x + mw / 2, y + 118, PolyUI.TEXT_DIM);
        for (int i = 0; i < lists.size() && i < 6; i++) {
            LiteTextureListStore.CustomList cl = lists.get(i); int ry = y + 59 + i * 22;
            boolean has = cl.items.contains(this.activeItem);
            PolyUI.drawCard(g, x + 10, ry, mw - 20, 19, 5, PolyUI.CARD_BG, has ? PolyUI.GREEN : PolyUI.BORDER, 0, false);
            String lbl = (cl.parentCat.isEmpty() ? "" : cl.parentCat + " ▸ ") + cl.name + " (" + cl.items.size() + ")";
            g.text(this.font, this.font.plainSubstrByWidth(lbl, mw - 88), x + 16, ry + 6, has ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
            PolyUI.drawCard(g, x + mw - 64, ry + 2, 26, 15, 3, has ? PolyUI.withAlpha(PolyUI.GREEN, 0x35) : PolyUI.ACCENT_SOFT, has ? PolyUI.GREEN : PolyUI.ACCENT, 0, false);
            g.centeredText(this.font, has ? "✓" : "+", x + mw - 51, ry + 6, has ? PolyUI.GREEN : PolyUI.TEXT_PRIMARY);
            PolyUI.drawCard(g, x + mw - 34, ry + 2, 22, 15, 3, PolyUI.DANGER_BG, PolyUI.DANGER_BORDER, 0, false);
            g.centeredText(this.font, "×", x + mw - 23, ry + 6, PolyUI.DANGER);
        }
        g.centeredText(this.font, "Click outside or ESC to close", x + mw / 2, y + mh - 14, PolyUI.TEXT_DIM);
    }

    private void renderPackModal(GuiGraphicsExtractor g, int mx, int my) {
        int mw = Math.min(300, this.panelW - 30), mh = 200, x = (this.width - mw) / 2, y = Math.max(24, (this.height - mh) / 2);
        g.fill(0, 0, this.width, this.height, 0xB805070C);
        PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.ACCENT, PolyUI.SHEEN, true);
        g.centeredText(this.font, "Import '" + this.activeItem + "' from Pack", x + mw / 2, y + 10, PolyUI.TEXT_PRIMARY);
        if (this.packHits.isEmpty()) g.centeredText(this.font, "No installed pack overrides this item", x + mw / 2, y + mh / 2 - 4, PolyUI.TEXT_DIM);
        for (int i = 0; i < this.packHits.size() && i < 7; i++) {
            LiteTexturePackStore.PackHit h = this.packHits.get(i); int ry = y + 28 + i * 22;
            boolean hov = hit(mx, my, x + 10, ry, mw - 20, 19);
            PolyUI.drawCard(g, x + 10, ry, mw - 20, 19, 5, hov ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, hov ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
            g.text(this.font, this.font.plainSubstrByWidth((h.pinned() ? "★ " : "") + h.label(), mw - 36), x + 16, ry + 6, h.pinned() ? PolyUI.AMBER : PolyUI.TEXT_PRIMARY, false);
        }
        g.centeredText(this.font, "Click outside or ESC to close", x + mw / 2, y + mh - 14, PolyUI.TEXT_DIM);
    }

    private void renderVariantsModal(GuiGraphicsExtractor g, int mx, int my, float dt) {
        int mw = Math.min(300, this.panelW - 30), mh = 200, x = (this.width - mw) / 2, y = Math.max(24, (this.height - mh) / 2);
        g.fill(0, 0, this.width, this.height, 0xB805070C);
        PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.SKY, PolyUI.SHEEN, true);
        g.centeredText(this.font, "Preloaded Variants • " + this.activeItem, x + mw / 2, y + 10, PolyUI.SKY);
        PolyUI.drawCard(g, x + 10, y + 29, mw - 78, 20, 5, PolyUI.INPUT_BG, this.varBox != null && this.varBox.isFocused() ? PolyUI.SKY : PolyUI.BORDER, 0, false);
        if (this.varBox != null) this.varBox.extractRenderState(g, mx, my, dt);
        this.btnSaveVar.draw(g, this.font, mx, my, true, dt);
        if (this.variants.isEmpty()) g.centeredText(this.font, "No saved variants yet — save one above!", x + mw / 2, y + 115, PolyUI.TEXT_DIM);
        for (int i = 0; i < this.variants.size() && i < 6; i++) {
            String vn = this.variants.get(i); int ry = y + 56 + i * 21;
            PolyUI.drawCard(g, x + 10, ry, mw - 20, 19, 5, PolyUI.CARD_BG, PolyUI.BORDER, 0, false);
            g.text(this.font, this.font.plainSubstrByWidth(vn, mw - 134), x + 16, ry + 6, PolyUI.TEXT_PRIMARY, false);
            PolyUI.drawCard(g, x + mw - 110, ry + 2, 34, 15, 3, PolyUI.ACCENT_SOFT, PolyUI.ACCENT, 0, false); g.centeredText(this.font, "Use", x + mw - 93, ry + 6, PolyUI.ACCENT_HOVER);
            PolyUI.drawCard(g, x + mw - 72, ry + 2, 34, 15, 3, PolyUI.INPUT_BG, PolyUI.BORDER_HOVER, 0, false); g.centeredText(this.font, "Edit", x + mw - 55, ry + 6, PolyUI.TEXT_MUTED);
            PolyUI.drawCard(g, x + mw - 34, ry + 2, 22, 15, 3, PolyUI.DANGER_BG, PolyUI.DANGER_BORDER, 0, false); g.centeredText(this.font, "×", x + mw - 23, ry + 6, PolyUI.DANGER);
        }
        g.centeredText(this.font, "Click outside or ESC to close", x + mw / 2, y + mh - 14, PolyUI.TEXT_DIM);
    }

    private void setModal(int m) {
        this.modal = m;
        if (this.varBox != null) { this.varBox.setVisible(m == 2); this.varBox.setFocused(m == 2); }
        if (this.listNameBox != null) { this.listNameBox.setVisible(m == 4); this.listNameBox.setFocused(m == 4); }
        if (this.hexBox != null) { this.hexBox.setVisible(m == 3); this.hexBox.setFocused(false); if (m == 3) { this.oldColor = this.activeColor; syncHsvFromColor(); this.hexBox.setValue(fmtHex(this.activeColor)); } }
        if (m == 1) { this.packHits.clear(); this.packHits.addAll(LiteTexturePackStore.findItemInPacks(this.minecraft, this.activeItem)); }
        if (m == 2) { this.variants.clear(); this.variants.addAll(LiteTexturePackStore.listVariants(this.activeItem)); LiteTexturePackStore.preloadVariantsAsync(this.activeItem); }
    }

    private void applyColorDrag(double mx, double my) {
        int mw = Math.min(320, this.panelW - 24), mh = 216, x = (this.width - mw) / 2, y = Math.max(18, (this.height - mh) / 2);
        int svX = x + 12, svY = y + 26, svS = 104, hbX = svX + svS + 8, hbW = 14, sx = hbX + hbW + 10, sw = x + mw - 12 - sx;
        int alpha = (this.activeColor >>> 24) & 255;
        if (this.cDrag == 0) { this.sat = (float) Math.max(0, Math.min(1, (mx - svX) / svS)); this.val = 1.0f - (float) Math.max(0, Math.min(1, (my - svY) / svS)); this.activeColor = hsvArgb(this.hue, this.sat, this.val, alpha); }
        else if (this.cDrag == 1) { this.hue = (float) Math.max(0, Math.min(0.999, (my - svY) / svS)); this.activeColor = hsvArgb(this.hue, this.sat, this.val, alpha); }
        else if (this.cDrag >= 2 && this.cDrag <= 5) {
            int v = (int) Math.round(Math.max(0, Math.min(1, (mx - sx) / Math.max(1, sw))) * 255.0);
            int r = (this.activeColor >>> 16) & 255, g = (this.activeColor >>> 8) & 255, b = this.activeColor & 255, a = alpha;
            if (this.cDrag == 2) r = v; else if (this.cDrag == 3) g = v; else if (this.cDrag == 4) b = v; else a = v;
            this.activeColor = (a << 24) | (r << 16) | (g << 8) | b; syncHsvFromColor();
        }
        if (this.hexBox != null && !this.hexBox.isFocused()) this.hexBox.setValue(fmtHex(this.activeColor));
    }

    private int gxOf(double mx) { float vis = this.canvasSize / this.zoom; return (int) Math.floor(this.panX + ((mx - this.gridX) / this.gridSize) * vis); }
    private int gyOf(double my) { float vis = this.canvasSize / this.zoom; return (int) Math.floor(this.panY + ((my - this.gridY) / this.gridSize) * vis); }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (this.modal == 4) {
            int mw = Math.min(316, this.panelW - 24), mh = 208, x = (this.width - mw) / 2, y = Math.max(20, (this.height - mh) / 2);
            if (this.listNameBox != null && hit(mx, my, x + 10, y + 32, mw - 148, 20)) { this.listNameBox.mouseClicked(e, dbl); this.setFocused(this.listNameBox); return true; }
            if (this.btnListParent.hit(mx, my)) {
                List<String> opts = new ArrayList<>(); opts.add("");
                for (String cn : CAT_NAMES) opts.add(cn);
                for (LiteTextureListStore.CustomList tl : LiteTextureListStore.topLevel()) opts.add(tl.name);
                int cur = opts.indexOf(this.listParentPick);
                this.listParentPick = opts.get((cur + 1) % opts.size());
                return true;
            }
            if (this.btnListCreate.hit(mx, my)) {
                String n = this.listNameBox != null ? this.listNameBox.getValue() : this.listDraft;
                if (LiteTextureListStore.create(n, this.listParentPick)) {
                    this.listDraft = ""; if (this.listNameBox != null) this.listNameBox.setValue("");
                    this.status = "Created list!"; this.statusCol = PolyUI.GREEN; filterItems();
                } else { this.status = "Enter unique list name"; this.statusCol = PolyUI.AMBER; }
                return true;
            }
            List<LiteTextureListStore.CustomList> lists = LiteTextureListStore.all();
            for (int i = 0; i < lists.size() && i < 6; i++) {
                LiteTextureListStore.CustomList cl = lists.get(i); int ry = y + 59 + i * 22;
                if (hit(mx, my, x + mw - 64, ry + 2, 26, 15)) {
                    boolean added = LiteTextureListStore.toggleItem(cl, this.activeItem);
                    this.status = (added ? "Added to " : "Removed from ") + cl.name; this.statusCol = PolyUI.SKY;
                    filterItems(); return true;
                }
                if (hit(mx, my, x + mw - 34, ry + 2, 22, 15)) {
                    LiteTextureListStore.delete(cl); this.catFilter = -1; filterItems(); return true;
                }
            }
            if (!hit(mx, my, x, y, mw, mh)) setModal(0);
            return true;
        }
        if (this.modal == 1) {
            int mw = Math.min(300, this.panelW - 30), mh = 200, x = (this.width - mw) / 2, y = Math.max(24, (this.height - mh) / 2);
            for (int i = 0; i < this.packHits.size() && i < 7; i++) if (hit(mx, my, x + 10, y + 28 + i * 22, mw - 20, 19)) {
                LiteTexturePackStore.LoadedTex dec = LiteTexturePackStore.readFromPackHit(this.packHits.get(i), this.activeItem);
                if (dec != null && !dec.frames.isEmpty()) applyLoaded(dec, "Imported from " + this.packHits.get(i).label(), PolyUI.GREEN);
                setModal(0); return true;
            }
            setModal(0); return true;
        }
        if (this.modal == 2) {
            int mw = Math.min(300, this.panelW - 30), mh = 200, x = (this.width - mw) / 2, y = Math.max(24, (this.height - mh) / 2);
            if (this.varBox != null && hit(mx, my, x + 10, y + 29, mw - 78, 20)) { this.varBox.mouseClicked(e, dbl); this.setFocused(this.varBox); return true; }
            if (this.btnSaveVar.hit(mx, my)) {
                String n = this.varBox != null ? this.varBox.getValue() : this.variantDraft;
                if (LiteTexturePackStore.saveVariant(this.activeItem, n, this.canvasSize, this.frames, this.frameTime, this.interpolate)) { this.variantDraft = ""; if (this.varBox != null) this.varBox.setValue(""); this.variants.clear(); this.variants.addAll(LiteTexturePackStore.listVariants(this.activeItem)); this.status = "Saved variant!"; this.statusCol = PolyUI.GREEN; }
                return true;
            }
            for (int i = 0; i < this.variants.size() && i < 6; i++) {
                String vn = this.variants.get(i); int ry = y + 56 + i * 21;
                if (hit(mx, my, x + mw - 110, ry + 2, 34, 15)) { if (LiteTexturePackStore.applyVariantInstant(this.minecraft, this.activeItem, vn)) { this.status = "Swapped -> " + vn; this.statusCol = PolyUI.GREEN; } setModal(0); return true; }
                if (hit(mx, my, x + mw - 72, ry + 2, 34, 15)) { LiteTexturePackStore.CachedVariant cv = LiteTexturePackStore.getVariant(this.activeItem, vn); if (cv != null) { LiteTexturePackStore.LoadedTex dec = LiteTexturePackStore.decodeBytes(cv.pngBytes, cv.mcmeta); if (dec != null) applyLoaded(dec, "Variant: " + vn, PolyUI.SKY); } setModal(0); return true; }
                if (hit(mx, my, x + mw - 34, ry + 2, 22, 15)) { LiteTexturePackStore.deleteVariant(this.activeItem, vn); this.variants.clear(); this.variants.addAll(LiteTexturePackStore.listVariants(this.activeItem)); return true; }
            }
            if (!hit(mx, my, x, y, mw, mh)) setModal(0); return true;
        }
        if (this.modal == 3) {
            int mw = Math.min(320, this.panelW - 24), mh = 216, x = (this.width - mw) / 2, y = Math.max(18, (this.height - mh) / 2);
            if (!hit(mx, my, x, y, mw, mh)) { pushRecent(this.activeColor); setModal(0); return true; }
            int svX = x + 12, svY = y + 26, svS = 104, hbX = svX + svS + 8, hbW = 14, sx = hbX + hbW + 10, sw = x + mw - 12 - sx;
            if (this.hexBox != null && hit(mx, my, x + 144, y + 141, 82, 18)) { this.hexBox.mouseClicked(e, dbl); this.setFocused(this.hexBox); return true; }
            if (this.hexBox != null) this.hexBox.setFocused(false);
            if (hit(mx, my, svX, svY, svS, svS)) { this.cDrag = 0; applyColorDrag(mx, my); return true; }
            if (hit(mx, my, hbX, svY, hbW, svS)) { this.cDrag = 1; applyColorDrag(mx, my); return true; }
            for (int i = 0; i < 4; i++) if (hit(mx, my, sx, svY + i * 26 + 8, sw, 14)) { this.cDrag = 2 + i; applyColorDrag(mx, my); return true; }
            if (hit(mx, my, x + 68, y + 140, 34, 20)) { this.activeColor = this.oldColor; syncHsvFromColor(); if (this.hexBox != null) this.hexBox.setValue(fmtHex(this.activeColor)); return true; }
            for (int i = 0; i < this.recentColors.length; i++) if (hit(mx, my, x + 52 + i * 24, y + 170, 20, 16)) { this.activeColor = this.recentColors[i]; syncHsvFromColor(); if (this.hexBox != null) this.hexBox.setValue(fmtHex(this.activeColor)); return true; }
            return true;
        }
        if (super.mouseClicked(e, dbl)) return true;
        if (this.searchBox != null && !hit(mx, my, this.panelX + 6, this.bodyY + 6, this.leftW - 12, 20)) this.searchBox.setFocused(false);
        if (this.delayBox != null && !hit(mx, my, this.rx + 26, this.frY + 43, 29, 17)) this.delayBox.setFocused(false);
        if (hit(mx, my, this.gridX, this.gridY, this.gridSize, this.gridSize)) {
            if (e.button() == 2) { this.panning = true; this.panLastX = mx; this.panLastY = my; return true; }
            saveUndo(); this.painting = e.button() == 0; this.erasing = e.button() == 1;
            int gx = gxOf(mx), gy = gyOf(my); this.lastGx = gx; this.lastGy = gy; applyToolAt(gx, gy, this.erasing); return true;
        }
        if (e.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnFromPack.hit(mx, my)) { setModal(1); return true; }
        if (this.btnVariants.hit(mx, my)) { setModal(2); return true; }
        if (hit(mx, my, this.rx + 8, this.colBtnY, this.rightW - 16, 22)) { setModal(3); return true; }
        if (this.btnSave.hit(mx, my)) { boolean ok = LiteTexturePackStore.saveAndApply(this.minecraft, this.activeItem, this.canvasSize, this.frames, this.frameTime, this.interpolate); this.status = ok ? "Saved & applied!" : "Save failed"; this.statusCol = ok ? PolyUI.GREEN : PolyUI.DANGER; return true; }
        if (this.btnRevert.enabled && this.btnRevert.hit(mx, my)) { LiteTexturePackStore.revertItem(this.minecraft, this.activeItem); loadItem(this.activeItem); this.status = "Reverted to vanilla"; return true; }
        if (this.btnSize.hit(mx, my)) { cycleCanvasSize(); return true; }
        if (this.btnBrush.hit(mx, my)) { this.brushIdx = (this.brushIdx + 1) % BRUSH_SIZES.length; return true; }
        if (this.btnMirror.hit(mx, my)) { this.mirrorX = !this.mirrorX; return true; }
        if (this.btnUndo.enabled && this.btnUndo.hit(mx, my)) { this.frames.set(this.frameIdx, this.undoBuf); this.undoBuf = null; this.canvasDirty = true; captureClean(); return true; }
        if (this.btnClear.hit(mx, my)) { saveUndo(); this.frames.set(this.frameIdx, new int[this.canvasSize * this.canvasSize]); this.canvasDirty = true; captureClean(); return true; }
        if (this.btnFPrev.enabled && this.btnFPrev.hit(mx, my)) { this.frameIdx--; this.canvasDirty = true; this.status = "Frame " + (this.frameIdx + 1) + "/" + this.frames.size(); return true; }
        if (this.btnFNext.enabled && this.btnFNext.hit(mx, my)) { this.frameIdx++; this.canvasDirty = true; this.status = "Frame " + (this.frameIdx + 1) + "/" + this.frames.size(); return true; }
        if (this.btnAddFrame.hit(mx, my)) { this.frames.add(this.frameIdx + 1, this.frames.get(this.frameIdx).clone()); this.frameIdx++; this.canvasDirty = true; captureClean(); this.status = "Added frame " + (this.frameIdx + 1) + "/" + this.frames.size(); return true; }
        if (this.btnDelFrame.enabled && this.btnDelFrame.hit(mx, my)) { this.frames.remove(this.frameIdx); this.frameIdx = Math.max(0, this.frameIdx - 1); this.canvasDirty = true; captureClean(); this.status = "Deleted frame"; return true; }
        if (this.btnDelayMinus.hit(mx, my)) { this.frameTime = Math.max(1, this.frameTime - 1); if (this.delayBox != null) this.delayBox.setValue(String.valueOf(this.frameTime)); return true; }
        if (this.btnDelayPlus.hit(mx, my)) { this.frameTime = Math.min(200, this.frameTime + 1); if (this.delayBox != null) this.delayBox.setValue(String.valueOf(this.frameTime)); return true; }
        if (this.btnInterp.hit(mx, my)) { this.interpolate = !this.interpolate; return true; }

        int midX = this.panelX + this.leftW + 6, midW = this.panelW - this.leftW - this.rightW - 12, tw = (midW - 20) / 4;
        for (int i = 0; i < 4; i++) if (hit(mx, my, midX + 6 + i * (tw + 3), this.bodyY + 6, tw, 16)) { this.tool = i; return true; }
        int sw = (this.rightW - 16) / 6;
        for (int i = 0; i < 24; i++) if (hit(mx, my, this.rx + 8 + (i % 6) * sw, this.palY + (i / 6) * 12, sw - 2, 10)) { this.activeColor = PALETTE[i]; syncHsvFromColor(); return true; }
        if (this.btnLists.hit(mx, my)) { setModal(4); return true; }
        if (this.btnCat.hit(mx, my)) {
            int maxCat = 7 + LiteTextureListStore.topLevel().size();
            this.catFilter = this.catFilter >= maxCat ? -1 : this.catFilter + 1;
            this.listScroll = 0; filterItems(); return true;
        }
        int lTop = this.bodyY + 48, lBot = this.bodyY + this.bodyH - 6;
        if (mx >= this.panelX + 6 && mx < this.panelX + this.leftW - 6 && my >= lTop && my < lBot) {
            int idx = (int) ((my - lTop + this.listScroll) / 18);
            if (idx >= 0 && idx < this.displayRows.size()) {
                ListRow row = this.displayRows.get(idx);
                if (row.header()) {
                    if (row.custom() != null) { if (!this.closedCustom.remove(row.colKey())) this.closedCustom.add(row.colKey()); }
                    else this.collapsed[row.cat()] = !this.collapsed[row.cat()];
                    filterItems();
                } else loadItem(row.key());
                return true;
            }
        }
        return false;
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (this.modal == 3 && this.cDrag >= 0) { applyColorDrag(e.x(), e.y()); return true; }
        if (this.modal != 0) return true;
        if (this.panning) { float vis = this.canvasSize / this.zoom; this.panX -= (float) ((e.x() - this.panLastX) * vis / this.gridSize); this.panY -= (float) ((e.y() - this.panLastY) * vis / this.gridSize); this.panLastX = e.x(); this.panLastY = e.y(); clampPan(); return true; }
        if ((this.painting || this.erasing) && (this.erasing || this.tool <= 1) && hit(e.x(), e.y(), this.gridX, this.gridY, this.gridSize, this.gridSize)) {
            int gx = gxOf(e.x()), gy = gyOf(e.y()); if (this.lastGx >= 0) drawLine(this.lastGx, this.lastGy, gx, gy, this.erasing); else applyToolAt(gx, gy, this.erasing);
            this.lastGx = gx; this.lastGy = gy; return true;
        }
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (this.painting || this.erasing) captureClean(); this.painting = false; this.erasing = false; this.panning = false; this.cDrag = -1; this.lastGx = -1; this.lastGy = -1; return super.mouseReleased(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.modal == 0 && hit(mx, my, this.gridX, this.gridY, this.gridSize, this.gridSize)) {
            float oldZ = this.zoom; this.zoom = Math.max(1.0f, Math.min(16.0f, this.zoom * (sy > 0 ? 1.25f : 0.8f)));
            float fx = (float) ((mx - this.gridX) / this.gridSize), fy = (float) ((my - this.gridY) / this.gridSize);
            this.panX += fx * (this.canvasSize / oldZ - this.canvasSize / this.zoom);
            this.panY += fy * (this.canvasSize / oldZ - this.canvasSize / this.zoom);
            clampPan(); return true;
        }
        if (this.modal == 0 && mx >= this.panelX && mx < this.panelX + this.leftW) {
            int max = Math.max(0, this.displayRows.size() * 18 - (this.bodyH - 54));
            this.listScroll = Math.max(0, Math.min(max, this.listScroll + (sy > 0 ? -24 : 24))); return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }
    @Override public boolean charTyped(CharacterEvent e) { return this.modal == 2 ? (this.varBox != null && this.varBox.charTyped(e)) : (this.modal == 3 ? (this.hexBox != null && this.hexBox.charTyped(e)) : (this.modal == 4 ? (this.listNameBox != null && this.listNameBox.charTyped(e)) : super.charTyped(e))); }
    @Override public boolean keyPressed(KeyEvent e) {
        if (this.modal != 0) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { setModal(0); return true; } return (this.modal == 2 && this.varBox != null && this.varBox.keyPressed(e)) || (this.modal == 3 && this.hexBox != null && this.hexBox.keyPressed(e)) || (this.modal == 4 && this.listNameBox != null && this.listNameBox.keyPressed(e)); }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        return super.keyPressed(e);
    }
    @Override public void removed() { releaseTex(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { releaseTex(); this.minecraft.gui.setScreen(this.parent); }
}
