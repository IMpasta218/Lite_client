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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

public class LiteTextureEditorScreen extends Screen {
    private static final int[] PALETTE = {
            0xFF7F1D1D, 0xFFDC2626, 0xFFEF4444, 0xFFFB7185, 0xFFF97316, 0xFFFB923C,
            0xFFB45309, 0xFFF59E0B, 0xFFFACC15, 0xFFFEF08A, 0xFF84CC16, 0xFF22C55E,
            0xFF14532D, 0xFF16A34A, 0xFF2DD47E, 0xFF14B8A6, 0xFF06B6D4, 0xFF38BDF8,
            0xFF1E3A8A, 0xFF2563EB, 0xFF3B82F6, 0xFF6366F1, 0xFF7C3AED, 0xFFA855F7,
            0xFFD946EF, 0xFFF472B6, 0xFFFBCFE8, 0xFFFDE68A, 0xFFD4A373, 0xFF9A6A3A,
            0xFF5C3A21, 0xFFFFFFFF, 0xFFCBD5E1, 0xFF94A3B8, 0xFF475569, 0xFF0A0D14
    };
    private static final int[] DEFAULT_CUSTOM = {
            0xFF38BDF8, 0xFF2DD47E, 0xFFFACC15, 0xFFEF4444, 0xFFA855F7, 0xFFF472B6,
            0xFFF97316, 0xFF14B8A6, 0xFF818CF8, 0xFFD4A373, 0xFFFFFFFF, 0xFF0A0D14
    };
    private static final Path CUSTOM_PALETTE_PATH = Path.of("config", "liteclient_tex_palette.txt");
    private static final String[] TOOLS = {"Brush", "Erase", "Fill", "Pick", "Line", "Rect"};
    private static final String[] MIRROR_LABELS = {"Mir OFF", "Mir X", "Mir Y", "Mir XY"};
    private static final int[] BRUSH_SIZES = {1, 2, 4, 8, 16};
    private static final String[] CAT_NAMES = {"Combat", "Tools", "Food", "Potions", "Ingred.", "Redstone", "Decor", "Other"};
    private static final int[] CAT_COLS = {0xFFEF4444, 0xFF38BDF8, 0xFF2DD47E, 0xFFA855F7, 0xFFFACC15, 0xFFF97316, 0xFFF472B6, 0xFF94A3B8};
    private static final AtomicInteger TEX_SEQ = new AtomicInteger(0);

    private record ListRow(boolean header, int cat, int indent, String label, String key, String colKey, LiteTextureListStore.CustomList custom) {}

    private final Screen parent;
    private final List<String> allItems = new ArrayList<>();
    private final List<ListRow> displayRows = new ArrayList<>();
    private final List<List<String>> byCat = new ArrayList<>();
    private final boolean[] collapsed = new boolean[8];
    private final Set<String> closedCustom = new HashSet<>();
    private final List<int[]> frames = new ArrayList<>();
    private final List<int[]> cleanFrames = new ArrayList<>();
    private final Deque<int[]> undoStack = new ArrayDeque<>();
    private final Deque<int[]> redoStack = new ArrayDeque<>();
    private final List<LiteTexturePackStore.PackHit> packHits = new ArrayList<>();
    private final List<String> variants = new ArrayList<>();
    private final int[] recentColors = {0xFF38BDF8, 0xFF2DD47E, 0xFFFACC15, 0xFFEF4444, 0xFFA855F7, 0xFFFFFFFF, 0xFF475569, 0xFF0A0D14};
    private final int[] customColors = DEFAULT_CUSTOM.clone();

    private int catFilter = -1, cleanSize = 16, customSlot = 0;
    private boolean showCustomPalette = false;
    private String listDraft = "", listParentPick = "";
    private String query = "", activeItem = "diamond_sword", status = "Pick an item & paint!", variantDraft = "";
    private int statusCol = PolyUI.TEXT_MUTED, canvasSize = 16, frameIdx = 0, tool = 0, brushIdx = 0, mirrorMode = 0, frameTime = 4;
    private int activeColor = 0xFF38BDF8, oldColor = 0xFF38BDF8, listScroll = 0, modal = 0;
    private int lastGx = -1, lastGy = -1, prevLastFrame = -1, cDrag = -1;
    private int shapeStartX = -1, shapeStartY = -1, shapeEndX = -1, shapeEndY = -1;
    private boolean shaping = false, shapeErase = false, shapeFilled = false;
    private float hue = 0.55f, sat = 0.77f, val = 0.97f, zoom = 1.0f, panX = 0.0f, panY = 0.0f, animClock = 0.0f;
    private boolean interpolate = false, painting = false, erasing = false, panning = false;
    private boolean canvasDirty = true, dirtyFull = true, suppressHexSync = false, gpuTexReady = false;
    private int dirtyMinX = 0, dirtyMinY = 0, dirtyMaxX = -1, dirtyMaxY = -1;
    private double panLastX = 0, panLastY = 0;
    private long lastFrameNs = 0L;

    private DynamicTexture canvasTex = null, previewTex = null;
    private Identifier canvasId = null, previewId = null;
    private int canvasTexSize = 0;

    private EditBox searchBox, delayBox, varBox, hexBox, listNameBox;
    private int panelX, panelW, headerY, bodyY, bodyH, dockY, leftW, rightW, gridX, gridY, gridSize;
    private int rx, palTabY, palY, recY, prevX, prevY, prevS, frY, tbY, xfY, colBtnY;

    private final PolyUI.Btn btnCat = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLists = new PolyUI.Btn("+ List", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnListParent = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnListCreate = new PolyUI.Btn("Create", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnFromPack = new PolyUI.Btn("From Pack", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnVariants = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnSize = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnBrush = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnMirror = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnUndo = new PolyUI.Btn("Undo", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnRedo = new PolyUI.Btn("Redo", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnClear = new PolyUI.Btn("Clear", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnFlipH = new PolyUI.Btn("Flip H", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnFlipV = new PolyUI.Btn("Flip V", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnRot90 = new PolyUI.Btn("Rot 90°", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnInvert = new PolyUI.Btn("Invert", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnFPrev = new PolyUI.Btn("< Prev", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnFNext = new PolyUI.Btn("Next >", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnAddFrame = new PolyUI.Btn("+ Add", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnDelFrame = new PolyUI.Btn("- Del", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnDelayMinus = new PolyUI.Btn("-", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDelayPlus = new PolyUI.Btn("+", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnInterp = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDarker = new PolyUI.Btn("-", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLighter = new PolyUI.Btn("+", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnSaveVar = new PolyUI.Btn("+ Save", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnRevert = new PolyUI.Btn("Revert Item", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnSave = new PolyUI.Btn("Save & Apply", PolyUI.Btn.PRIMARY);

    public LiteTextureEditorScreen(Screen parent) {
        super(Component.literal("Texture & Sprite Editor"));
        this.parent = parent;
        this.frames.add(new int[16 * 16]);
        loadCustomPalette();
        syncHsvFromColor();
    }

    private int colorModalW() { return Math.min(334, Math.max(296, this.panelW - 16)); }
    private int colorModalH() { return 232; }
    private int colorModalX() { return (this.width - colorModalW()) / 2; }
    private int colorModalY() { return Math.max(12, (this.height - colorModalH()) / 2); }

    private int maxUndoSteps() {
        if (this.canvasSize >= 512) return 2;
        if (this.canvasSize >= 256) return 3;
        if (this.canvasSize >= 128) return 6;
        return 16;
    }

    private void loadCustomPalette() {
        try {
            if (!Files.exists(CUSTOM_PALETTE_PATH)) return;
            List<String> lines = Files.readAllLines(CUSTOM_PALETTE_PATH, StandardCharsets.UTF_8);
            int i = 0;
            for (String raw : lines) {
                if (i >= this.customColors.length) break;
                String h = raw.trim().replace("#", "");
                if (h.length() == 6 || h.length() == 8) {
                    int p = (int) Long.parseLong(h, 16);
                    this.customColors[i++] = h.length() == 6 ? (0xFF000000 | p) : p;
                }
            }
        } catch (Throwable ignored) {}
    }

    private void saveCustomPalette() {
        try {
            if (CUSTOM_PALETTE_PATH.getParent() != null) Files.createDirectories(CUSTOM_PALETTE_PATH.getParent());
            StringBuilder sb = new StringBuilder();
            for (int c : this.customColors) sb.append(String.format(Locale.ROOT, "#%08X%n", c));
            Files.writeString(CUSTOM_PALETTE_PATH, sb.toString(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {}
    }

    @Override
    protected void init() {
        int padX = Math.max(8, Math.min(20, this.width / 32));
        this.panelW = Math.min(620, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 8; this.bodyY = 48; this.dockY = this.height - 38;
        this.bodyH = Math.max(180, this.dockY - 6 - this.bodyY);
        this.leftW = Math.min(132, Math.max(82, this.panelW / 4));
        this.rightW = Math.min(174, Math.max(118, (int) (this.panelW * 0.28f)));
        if (this.panelW - this.leftW - this.rightW - 12 < 108) {
            int maxSides = Math.max(120, this.panelW - 120);
            this.leftW = Math.max(64, maxSides * 44 / 100);
            this.rightW = Math.max(64, maxSides - this.leftW);
        }

        setRect(this.btnBack, this.panelX + this.panelW - 50, this.headerY + 6, 42, 22);
        setRect(this.btnVariants, this.btnBack.x - 84, this.headerY + 6, 78, 22);
        setRect(this.btnFromPack, this.btnVariants.x - 68, this.headerY + 6, 62, 22);
        setRect(this.btnSave, this.panelX + this.panelW - 94, this.dockY + 5, 86, 22);
        setRect(this.btnRevert, this.btnSave.x - 78, this.dockY + 5, 72, 22);

        String prevQ = this.searchBox != null ? this.searchBox.getValue() : this.query;
        this.searchBox = makeBox(this.panelX + 24, this.bodyY + 12, this.leftW - 34, 36, "Search item...", prevQ);
        this.searchBox.setResponder(v -> { this.query = v == null ? "" : v.trim().toLowerCase(Locale.ROOT); this.listScroll = 0; filterItems(); });
        this.addRenderableWidget(this.searchBox);
        setRect(this.btnCat, this.panelX + 6, this.bodyY + 29, this.leftW - 50, 16);
        setRect(this.btnLists, this.btnCat.x + this.btnCat.w + 3, this.bodyY + 29, 35, 16);

        int lmw = Math.min(316, this.panelW - 24), lmx = (this.width - lmw) / 2, lmy = Math.max(20, (this.height - 208) / 2);
        this.listNameBox = makeBox(lmx + 14, lmy + 36, lmw - 156, 24, "List / sublist name...", this.listDraft);
        this.listNameBox.setResponder(v -> this.listDraft = v == null ? "" : v);
        this.listNameBox.setVisible(this.modal == 4);
        this.addWidget(this.listNameBox);
        setRect(this.btnListParent, lmx + lmw - 134, lmy + 32, 74, 20);
        setRect(this.btnListCreate, lmx + lmw - 56, lmy + 32, 46, 20);

        int midX = this.panelX + this.leftW + 6, midW = this.panelW - this.leftW - this.rightW - 12;
        this.gridSize = Math.max(96, Math.min(midW - 16, this.bodyH - 73));
        this.gridX = midX + (midW - this.gridSize) / 2;
        this.gridY = this.bodyY + 26;
        this.tbY = this.gridY + this.gridSize + 6;
        int bw = (midW - 27) / 6;
        setRect(this.btnSize, midX + 6, this.tbY, bw, 17);
        setRect(this.btnBrush, this.btnSize.x + bw + 3, this.tbY, bw, 17);
        setRect(this.btnMirror, this.btnBrush.x + bw + 3, this.tbY, bw, 17);
        setRect(this.btnUndo, this.btnMirror.x + bw + 3, this.tbY, bw, 17);
        setRect(this.btnRedo, this.btnUndo.x + bw + 3, this.tbY, bw, 17);
        setRect(this.btnClear, this.btnRedo.x + bw + 3, this.tbY, midW - 12 - (bw + 3) * 5, 17);

        this.xfY = this.tbY + 20;
        int xw = (midW - 21) / 4;
        setRect(this.btnFlipH, midX + 6, this.xfY, xw, 15);
        setRect(this.btnFlipV, this.btnFlipH.x + xw + 3, this.xfY, xw, 15);
        setRect(this.btnRot90, this.btnFlipV.x + xw + 3, this.xfY, xw, 15);
        setRect(this.btnInvert, this.btnRot90.x + xw + 3, this.xfY, midW - 12 - (xw + 3) * 3, 15);

        this.rx = this.panelX + this.panelW - this.rightW;
        this.prevS = 40; this.prevX = this.rx + (this.rightW - this.prevS) / 2; this.prevY = this.bodyY + 17;
        this.frY = this.prevY + this.prevS + 6;
        int rw = this.rightW - 16;
        setRect(this.btnFPrev, this.rx + 8, this.frY, 44, 17);
        setRect(this.btnFNext, this.rx + this.rightW - 52, this.frY, 44, 17);
        setRect(this.btnAddFrame, this.rx + 8, this.frY + 20, (rw - 4) / 2, 16);
        setRect(this.btnDelFrame, this.btnAddFrame.x + this.btnAddFrame.w + 4, this.frY + 20, (rw - 4) / 2, 16);

        int dy = this.frY + 39;
        setRect(this.btnDelayMinus, this.rx + 8, dy, 18, 16);
        setRect(this.btnDelayPlus, this.rx + 56, dy, 18, 16);
        this.delayBox = makeBox(this.rx + 29, dy + 3, 24, 3, "4", String.valueOf(this.frameTime));
        this.delayBox.setResponder(v -> { try { this.frameTime = Math.max(1, Math.min(200, Integer.parseInt(v.trim()))); } catch (Exception ignored) {} });
        this.addRenderableWidget(this.delayBox);
        setRect(this.btnInterp, this.btnDelayPlus.x + 22, dy, this.rx + this.rightW - 8 - (this.btnDelayPlus.x + 22), 16);

        this.colBtnY = dy + 20;
        setRect(this.btnDarker, this.rx + this.rightW - 43, this.colBtnY, 16, 20);
        setRect(this.btnLighter, this.rx + this.rightW - 24, this.colBtnY, 16, 20);
        this.palTabY = this.colBtnY + 24;
        this.palY = this.palTabY + 17;
        this.recY = this.palY + 80;

        int mw = Math.min(300, this.panelW - 30), mx = (this.width - mw) / 2, my = Math.max(24, (this.height - 200) / 2);
        this.varBox = makeBox(mx + 14, my + 34, mw - 86, 28, "Variant name...", this.variantDraft);
        this.varBox.setResponder(v -> this.variantDraft = v == null ? "" : v);
        this.varBox.setVisible(this.modal == 2);
        this.addWidget(this.varBox);
        setRect(this.btnSaveVar, mx + mw - 64, my + 29, 54, 20);

        int cmx = colorModalX(), cmy = colorModalY();
        this.hexBox = makeBox(cmx + 120, cmy + 142, 72, 9, "#38BDF8", fmtHexA(this.activeColor));
        this.hexBox.setResponder(v -> {
            if (this.suppressHexSync) return;
            String h = v == null ? "" : v.replace("#", "").trim();
            if (h.length() == 6 || h.length() == 8) {
                try { int p = (int) Long.parseLong(h, 16); this.activeColor = h.length() == 6 ? (0xFF000000 | p) : p; syncHsvFromColor(); } catch (Exception ignored) {}
            }
        });
        this.hexBox.setVisible(this.modal == 3);
        this.addWidget(this.hexBox);

        if (this.allItems.isEmpty()) { discoverItems(); filterItems(); loadItem(this.activeItem); }
        markFullDirty();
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
            for (LiteTextureListStore.CustomList sub : subs) appendCustomList(sub, 1, c, false);
            for (String k : hits) this.displayRows.add(new ListRow(false, c, 0, k, k, "", null));
        }
        for (int i = 0; i < topCustom.size(); i++) {
            int fIdx = 8 + i;
            if (this.catFilter >= 0 && this.catFilter != fIdx) continue;
            appendCustomList(topCustom.get(i), 0, -1, this.catFilter == fIdx);
        }
        clampListScroll();
    }

    private void clampListScroll() {
        int max = Math.max(0, this.displayRows.size() * 18 - Math.max(0, this.bodyH - 54));
        this.listScroll = Math.max(0, Math.min(max, this.listScroll));
    }

    private void appendCustomList(LiteTextureListStore.CustomList cl, int indent, int parentCat, boolean forceOpen) {
        if (indent > 8) return;
        List<String> hits = new ArrayList<>();
        for (String k : cl.items) if (this.query.isEmpty() || k.contains(this.query)) hits.add(k);
        List<LiteTextureListStore.CustomList> subs = LiteTextureListStore.childrenOf(cl.name);
        if (!this.query.isEmpty() && hits.isEmpty() && subs.isEmpty()) return;
        String key = cl.parentCat + "/" + cl.name;
        boolean shut = !forceOpen && this.closedCustom.contains(key) && this.query.isEmpty();
        this.displayRows.add(new ListRow(true, parentCat, indent, (shut ? "▸ " : "▾ ") + cl.name + " (" + hits.size() + ")", "", key, cl));
        if (shut) return;
        for (LiteTextureListStore.CustomList ch : subs) appendCustomList(ch, indent + 1, parentCat, false);
        for (String k : hits) this.displayRows.add(new ListRow(false, parentCat, indent + 1, k, k, "", cl));
    }

    private static int categorize(String k) {
        if (k.contains("music_disc") || k.contains("banner") || k.contains("painting") || k.contains("item_frame") || k.contains("armor_stand") || k.contains("candle") || k.contains("lantern") || k.contains("campfire") || k.contains("flower_pot") || k.endsWith("_sign") || k.endsWith("_door") || k.endsWith("_bed") || k.equals("firework_star") || k.endsWith("_head") || k.endsWith("_skull")) return 6;
        if (k.contains("sword") || k.equals("bow") || k.startsWith("bow_") || k.startsWith("crossbow") || k.equals("trident") || k.equals("mace") || k.contains("arrow") || k.equals("shield") || k.contains("helmet") || k.contains("chestplate") || k.contains("leggings") || k.contains("boots") || k.contains("horse_armor") || k.contains("wolf_armor") || k.contains("totem") || k.equals("wind_charge") || k.equals("end_crystal") || k.equals("firework_rocket") || k.equals("fire_charge")) return 0;
        if (k.equals("glistering_melon_slice") || k.contains("potion") || k.equals("glass_bottle") || k.equals("dragon_breath") || k.equals("experience_bottle") || k.equals("blaze_powder") || k.equals("ghast_tear") || k.equals("fermented_spider_eye") || k.equals("nether_wart") || k.equals("magma_cream") || k.equals("brewing_stand") || k.equals("cauldron")) return 3;
        if (k.equals("milk_bucket") || k.equals("honey_bottle") || (!k.contains("bucket") && (k.contains("apple") || k.equals("bread") || k.contains("beef") || k.contains("porkchop") || k.contains("chicken") || k.contains("mutton") || k.equals("cooked_rabbit") || k.equals("rabbit") || k.contains("cod") || k.contains("salmon") || k.contains("tropical_fish") || k.contains("pufferfish") || k.contains("potato") || k.equals("carrot") || k.equals("golden_carrot") || k.equals("beetroot") || k.equals("melon_slice") || k.contains("berries") || k.equals("cookie") || k.equals("cake") || k.contains("pie") || k.contains("stew") || k.contains("soup") || k.equals("chorus_fruit") || k.equals("dried_kelp") || k.equals("sugar") || k.equals("egg")))) return 2;
        if (k.contains("redstone") || k.equals("repeater") || k.equals("comparator") || k.equals("hopper") || k.equals("observer") || k.contains("piston") || k.equals("lever") || k.contains("rail") || k.equals("tnt")) return 5;
        if (k.contains("pickaxe") || k.endsWith("_axe") || k.contains("shovel") || k.endsWith("_hoe") || k.equals("shears") || k.equals("flint_and_steel") || k.startsWith("fishing_rod") || k.equals("spyglass") || k.equals("brush") || k.contains("compass") || k.equals("clock") || k.equals("lead") || k.contains("bucket") || k.equals("saddle") || k.contains("boat") || k.contains("raft") || k.contains("minecart") || k.contains("bundle") || k.startsWith("elytra") || k.equals("name_tag") || k.contains("on_a_stick") || k.equals("bone_meal") || k.equals("flint")) return 1;
        if (k.contains("ingot") || k.contains("nugget") || k.startsWith("raw_") || k.contains("diamond") || k.contains("emerald") || k.contains("coal") || k.contains("quartz") || k.contains("amethyst") || k.contains("lapis") || k.contains("prismarine") || k.contains("netherite") || k.contains("copper") || k.contains("gold") || k.contains("iron") || k.equals("stick") || k.equals("string") || k.equals("feather") || k.equals("leather") || k.equals("bone") || k.equals("slime_ball") || k.contains("ender_") || k.endsWith("_rod") || k.equals("paper") || k.contains("book") || k.contains("clay") || k.contains("brick") || k.endsWith("_dye") || k.contains("shell") || k.equals("echo_shard") || k.contains("disc_fragment") || k.contains("smithing_template") || k.contains("pattern") || k.contains("sherd") || k.contains("seeds") || k.equals("wheat") || k.equals("gunpowder") || k.equals("glowstone_dust") || k.equals("phantom_membrane") || k.equals("spider_eye") || k.equals("honeycomb") || k.contains("ink_sac") || k.contains("scute") || k.contains("resin")) return 4;
        return 7;
    }

    private void applyLoaded(LiteTexturePackStore.LoadedTex dec, String msg, int col) {
        this.frames.clear();
        this.canvasSize = LiteTexturePackStore.snapAllowedSize(dec.size);
        this.frames.addAll(dec.frames);
        if (this.frames.isEmpty()) this.frames.add(new int[this.canvasSize * this.canvasSize]);
        this.frameIdx = 0; clearHistory(); this.frameTime = Math.max(1, Math.min(200, dec.frameTime));
        this.interpolate = dec.interpolate; this.zoom = 1.0f; this.panX = 0.0f; this.panY = 0.0f;
        this.prevLastFrame = -1;
        if (this.delayBox != null) this.delayBox.setValue(String.valueOf(this.frameTime));
        if (this.canvasSize < 64 && this.canvasTex != null) releaseTex();
        captureClean();
        this.status = msg; this.statusCol = col; markFullDirty();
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
        this.frames.clear(); this.canvasSize = 16; this.frames.add(new int[256]); this.frameIdx = 0; clearHistory();
        this.zoom = 1.0f; this.panX = 0.0f; this.panY = 0.0f; this.prevLastFrame = -1;
        if (this.canvasTex != null) releaseTex();
        captureClean(); this.status = "Blank x16"; this.statusCol = PolyUI.AMBER; markFullDirty();
    }

    private void captureClean() {
        this.cleanSize = this.canvasSize;
        this.cleanFrames.clear();
        for (int[] f : this.frames) this.cleanFrames.add(f.clone());
    }

    private void captureCleanFrame(int idx) {
        if (this.cleanSize != this.canvasSize || this.cleanFrames.size() != this.frames.size() || idx < 0 || idx >= this.frames.size()) {
            captureClean();
            return;
        }
        this.cleanFrames.set(idx, this.frames.get(idx).clone());
    }

    private static int[] nearestResample(int[] src, int oldS, int newS) {
        int[] dst = new int[newS * newS];
        if (src == null || oldS <= 0 || src.length < oldS * oldS) return dst;
        for (int y = 0; y < newS; y++) {
            int sy = Math.min(oldS - 1, (y * oldS) / newS);
            for (int x = 0; x < newS; x++) {
                int sx = Math.min(oldS - 1, (x * oldS) / newS);
                dst[y * newS + x] = src[sy * oldS + sx];
            }
        }
        return dst;
    }

    private static int normPx(int argb) { return (argb >>> 24) == 0 ? 0 : argb; }

    private static int[] scale2x(int[] src, int S) {
        int N = S * 2;
        int[] dst = new int[N * N];
        for (int y = 0; y < S; y++) {
            int yU = y > 0 ? y - 1 : y, yD = y < S - 1 ? y + 1 : y;
            for (int x = 0; x < S; x++) {
                int xL = x > 0 ? x - 1 : x, xR = x < S - 1 ? x + 1 : x;
                int p = normPx(src[y * S + x]);
                int u = normPx(src[yU * S + x]), d = normPx(src[yD * S + x]);
                int l = normPx(src[y * S + xL]), r = normPx(src[y * S + xR]);
                int p0 = p, p1 = p, p2 = p, p3 = p;
                if (u != d && l != r) {
                    if (l == u) p0 = u;
                    if (u == r) p1 = r;
                    if (l == d) p2 = l;
                    if (d == r) p3 = r;
                }
                int dx = x * 2, dy = y * 2;
                dst[dy * N + dx] = p0; dst[dy * N + dx + 1] = p1;
                dst[(dy + 1) * N + dx] = p2; dst[(dy + 1) * N + dx + 1] = p3;
            }
        }
        return dst;
    }

    private static int[] smartUpscale(int[] src, int oldS, int newS) {
        if (src == null || oldS <= 0 || src.length < oldS * oldS) return new int[newS * newS];
        if (newS <= oldS) return nearestResample(src, oldS, newS);
        int[] cur = src.clone();
        int s = oldS;
        while (s * 2 <= newS) { cur = scale2x(cur, s); s *= 2; }
        return s == newS ? cur : nearestResample(cur, s, newS);
    }

    private void cycleCanvasSize() {
        if (this.cleanFrames.size() != this.frames.size()) captureClean();
        int[] sz = LiteTexturePackStore.ALLOWED_SIZES; int idx = 1;
        for (int i = 0; i < sz.length; i++) if (sz[i] == this.canvasSize) { idx = i; break; }
        int next = sz[(idx + 1) % sz.length];
        for (int i = 0; i < this.frames.size(); i++) {
            this.frames.set(i, smartUpscale(this.cleanFrames.get(i), this.cleanSize, next));
        }
        this.canvasSize = next; clearHistory(); this.zoom = 1.0f; this.panX = 0.0f; this.panY = 0.0f; this.prevLastFrame = -1;
        if (next < 64 && this.canvasTex != null) releaseTex();
        markFullDirty();
        this.status = "Canvas: x" + next + (next > this.cleanSize ? " (Scale2x)" : (next >= 64 ? " (scroll to zoom!)" : "")); this.statusCol = PolyUI.SKY;
    }

    private void markFullDirty() {
        this.canvasDirty = true; this.dirtyFull = true;
        this.dirtyMinX = 0; this.dirtyMinY = 0; this.dirtyMaxX = -1; this.dirtyMaxY = -1;
    }

    private void markDirtyPixel(int x, int y) {
        this.canvasDirty = true;
        if (this.dirtyFull) return;
        if (this.dirtyMaxX < 0) { this.dirtyMinX = this.dirtyMaxX = x; this.dirtyMinY = this.dirtyMaxY = y; }
        else { if (x < this.dirtyMinX) this.dirtyMinX = x; if (x > this.dirtyMaxX) this.dirtyMaxX = x; if (y < this.dirtyMinY) this.dirtyMinY = y; if (y > this.dirtyMaxY) this.dirtyMaxY = y; }
    }

    private void clearHistory() { this.undoStack.clear(); this.redoStack.clear(); }

    private void pushUndo() {
        int cap = maxUndoSteps();
        while (this.undoStack.size() >= cap) this.undoStack.pollFirst();
        this.undoStack.addLast(this.frames.get(this.frameIdx).clone());
        this.redoStack.clear();
    }

    private void doUndo() {
        if (this.undoStack.isEmpty()) return;
        this.redoStack.addLast(this.frames.get(this.frameIdx).clone());
        this.frames.set(this.frameIdx, this.undoStack.removeLast());
        this.prevLastFrame = -1; markFullDirty(); captureCleanFrame(this.frameIdx);
        this.status = "Undo (" + this.undoStack.size() + " left)"; this.statusCol = PolyUI.TEXT_MUTED;
    }

    private void doRedo() {
        if (this.redoStack.isEmpty()) return;
        this.undoStack.addLast(this.frames.get(this.frameIdx).clone());
        this.frames.set(this.frameIdx, this.redoStack.removeLast());
        this.prevLastFrame = -1; markFullDirty(); captureCleanFrame(this.frameIdx);
        this.status = "Redo (" + this.redoStack.size() + " left)"; this.statusCol = PolyUI.SKY;
    }

    private void syncTextures(int fa, int fb, float blend) {
        if (this.minecraft == null) return;
        int S = this.canvasSize;
        if (this.canvasTex == null || this.canvasTexSize != S) {
            releaseTex(); this.canvasTexSize = S;
            try {
                this.canvasId = Identifier.fromNamespaceAndPath("liteclient", "texed_c_" + TEX_SEQ.incrementAndGet());
                this.previewId = Identifier.fromNamespaceAndPath("liteclient", "texed_p_" + TEX_SEQ.incrementAndGet());
                this.canvasTex = new DynamicTexture(() -> this.canvasId.toString(), new NativeImage(S, S, false));
                this.previewTex = new DynamicTexture(() -> this.previewId.toString(), new NativeImage(S, S, false));
                this.minecraft.getTextureManager().register(this.canvasId, this.canvasTex);
                this.minecraft.getTextureManager().register(this.previewId, this.previewTex);
                this.gpuTexReady = true;
            } catch (Throwable t) { this.gpuTexReady = false; releaseTex(); return; }
            markFullDirty(); this.prevLastFrame = -1;
        }
        if (!this.gpuTexReady || this.canvasTex == null || this.previewTex == null) return;
        boolean doLerp = this.interpolate && this.frames.size() > 1;
        boolean prevNeed = doLerp || this.prevLastFrame != fa || (this.canvasDirty && (fa == this.frameIdx || (doLerp && fb == this.frameIdx)));
        try {
            if (this.canvasDirty) {
                NativeImage img = this.canvasTex.getPixels(); int[] px = this.frames.get(this.frameIdx);
                if (this.dirtyFull || this.dirtyMaxX < 0) {
                    for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) img.setPixel(x, y, px[y * S + x]);
                } else {
                    int x0 = Math.max(0, this.dirtyMinX), x1 = Math.min(S - 1, this.dirtyMaxX);
                    int y0 = Math.max(0, this.dirtyMinY), y1 = Math.min(S - 1, this.dirtyMaxY);
                    for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) img.setPixel(x, y, px[y * S + x]);
                }
                this.canvasTex.upload(); this.canvasDirty = false; this.dirtyFull = false; this.dirtyMaxX = -1;
            }
            if (prevNeed) {
                this.prevLastFrame = fa; NativeImage pImg = this.previewTex.getPixels();
                int[] pA = this.frames.get(fa), pB = this.frames.get(fb);
                for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) pImg.setPixel(x, y, doLerp ? PolyUI.lerpColor(pA[y * S + x], pB[y * S + x], blend) : pA[y * S + x]);
                this.previewTex.upload();
            }
        } catch (Throwable t) { this.gpuTexReady = false; }
    }

    private void releaseTex() {
        if (this.minecraft != null) {
            try { if (this.canvasId != null) this.minecraft.getTextureManager().release(this.canvasId); } catch (Throwable ignored) {}
            try { if (this.previewId != null) this.minecraft.getTextureManager().release(this.previewId); } catch (Throwable ignored) {}
        }
        this.canvasTex = null; this.previewTex = null; this.canvasId = null; this.previewId = null;
        this.canvasTexSize = 0; this.gpuTexReady = false;
    }

    private void pushRecent(int c) {
        if ((c >>> 24) == 0) return;
        for (int i = 0; i < this.recentColors.length; i++) {
            if (this.recentColors[i] == c) {
                if (i > 0) { System.arraycopy(this.recentColors, 0, this.recentColors, 1, i); this.recentColors[0] = c; }
                return;
            }
        }
        System.arraycopy(this.recentColors, 0, this.recentColors, 1, this.recentColors.length - 1);
        this.recentColors[0] = c;
    }

    private void plotSym(int[] px, int S, int tx, int ty, int col) {
        if (tx < 0 || tx >= S || ty < 0 || ty >= S) return;
        if (px[ty * S + tx] != col) { px[ty * S + tx] = col; markDirtyPixel(tx, ty); }
        boolean mx = (this.mirrorMode & 1) != 0, my = (this.mirrorMode & 2) != 0;
        if (mx) { int fx = S - 1 - tx; if (px[ty * S + fx] != col) { px[ty * S + fx] = col; markDirtyPixel(fx, ty); } }
        if (my) {
            int fy = S - 1 - ty; if (px[fy * S + tx] != col) { px[fy * S + tx] = col; markDirtyPixel(tx, fy); }
            if (mx) { int fx = S - 1 - tx; if (px[fy * S + fx] != col) { px[fy * S + fx] = col; markDirtyPixel(fx, fy); } }
        }
    }

    private void stampAt(int[] px, int S, int gx, int gy, int col) {
        int br = BRUSH_SIZES[this.brushIdx], half = br / 2;
        for (int dy = 0; dy < br; dy++) for (int dx = 0; dx < br; dx++) plotSym(px, S, gx - half + dx, gy - half + dy, col);
    }

    private void drawLine(int x0, int y0, int x1, int y1, boolean erase) {
        int S = this.canvasSize; int[] px = this.frames.get(this.frameIdx);
        int col = (erase || this.tool == 1) ? 0x00000000 : this.activeColor;
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) stampAt(px, S, x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps, col);
    }

    private void drawRectShape(int x0, int y0, int x1, int y1, boolean erase, boolean filled) {
        int S = this.canvasSize; int[] px = this.frames.get(this.frameIdx);
        int col = erase ? 0x00000000 : this.activeColor;
        int minX = Math.max(0, Math.min(x0, x1)), maxX = Math.min(S - 1, Math.max(x0, x1));
        int minY = Math.max(0, Math.min(y0, y1)), maxY = Math.min(S - 1, Math.max(y0, y1));
        if (filled) { for (int y = minY; y <= maxY; y++) for (int x = minX; x <= maxX; x++) plotSym(px, S, x, y, col); }
        else {
            for (int x = minX; x <= maxX; x++) { stampAt(px, S, x, minY, col); stampAt(px, S, x, maxY, col); }
            for (int y = minY; y <= maxY; y++) { stampAt(px, S, minX, y, col); stampAt(px, S, maxX, y, col); }
        }
    }

    private void applyToolAt(int gx, int gy, boolean forceErase) {
        int S = this.canvasSize; if (gx < 0 || gx >= S || gy < 0 || gy >= S) return;
        int[] px = this.frames.get(this.frameIdx);
        if (!forceErase && this.tool == 3) {
            int c = px[gy * S + gx];
            if ((c >>> 24) > 0) { this.activeColor = c; syncHsvFromColor(); pushRecent(c); this.status = "Picked " + fmtHexA(c); this.statusCol = PolyUI.SKY; }
            else { this.status = "Empty pixel (transparent)"; this.statusCol = PolyUI.TEXT_MUTED; }
            this.tool = 0; return;
        }
        if (!forceErase && this.tool == 2) { floodFill(px, S, gx, gy, px[gy * S + gx], this.activeColor); markFullDirty(); pushRecent(this.activeColor); return; }
        stampAt(px, S, gx, gy, (forceErase || this.tool == 1) ? 0x00000000 : this.activeColor);
    }

    private void floodFill(int[] px, int S, int x, int y, int target, int rep) {
        if (target == rep) return;
        int[] st = new int[S * S]; int top = 0; int start = y * S + x; px[start] = rep; st[top++] = start;
        while (top > 0) {
            int idx = st[--top]; int ix = idx % S, iy = idx / S;
            if (ix > 0 && px[idx - 1] == target) { px[idx - 1] = rep; st[top++] = idx - 1; }
            if (ix < S - 1 && px[idx + 1] == target) { px[idx + 1] = rep; st[top++] = idx + 1; }
            if (iy > 0 && px[idx - S] == target) { px[idx - S] = rep; st[top++] = idx - S; }
            if (iy < S - 1 && px[idx + S] == target) { px[idx + S] = rep; st[top++] = idx + S; }
        }
    }

    private void transformFlipH() {
        pushUndo(); int S = this.canvasSize; int[] px = this.frames.get(this.frameIdx);
        for (int y = 0; y < S; y++) for (int x = 0; x < S / 2; x++) { int a = y * S + x, b = y * S + (S - 1 - x), t = px[a]; px[a] = px[b]; px[b] = t; }
        this.prevLastFrame = -1; markFullDirty(); captureCleanFrame(this.frameIdx); this.status = "Flipped H"; this.statusCol = PolyUI.SKY;
    }

    private void transformFlipV() {
        pushUndo(); int S = this.canvasSize; int[] px = this.frames.get(this.frameIdx);
        for (int y = 0; y < S / 2; y++) for (int x = 0; x < S; x++) { int a = y * S + x, b = (S - 1 - y) * S + x, t = px[a]; px[a] = px[b]; px[b] = t; }
        this.prevLastFrame = -1; markFullDirty(); captureCleanFrame(this.frameIdx); this.status = "Flipped V"; this.statusCol = PolyUI.SKY;
    }

    private void transformRot90() {
        pushUndo(); int S = this.canvasSize; int[] src = this.frames.get(this.frameIdx), dst = new int[S * S];
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) dst[x * S + (S - 1 - y)] = src[y * S + x];
        this.frames.set(this.frameIdx, dst);
        this.prevLastFrame = -1; markFullDirty(); captureCleanFrame(this.frameIdx); this.status = "Rotated 90°"; this.statusCol = PolyUI.SKY;
    }

    private void transformInvert() {
        pushUndo(); int[] px = this.frames.get(this.frameIdx);
        for (int i = 0; i < px.length; i++) { int a = px[i] & 0xFF000000; if (a != 0) px[i] = a | (~px[i] & 0x00FFFFFF); }
        this.prevLastFrame = -1; markFullDirty(); captureCleanFrame(this.frameIdx); this.status = "Inverted colors"; this.statusCol = PolyUI.SKY;
    }

    private void nudgeShade(float dv) {
        int a = (this.activeColor >>> 24) & 255;
        this.val = Math.max(0.0f, Math.min(1.0f, this.val + dv));
        this.activeColor = hsvArgb(this.hue, this.sat, this.val, a);
        setHexBoxSilent(fmtHexA(this.activeColor));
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
    private static String fmtHexA(int argb) { return ((argb >>> 24) == 0xFF) ? fmtHex(argb) : String.format(Locale.ROOT, "#%08X", argb); }
    private void setHexBoxSilent(String s) {
        if (this.hexBox == null) return;
        this.suppressHexSync = true;
        try { this.hexBox.setValue(s); } finally { this.suppressHexSync = false; }
    }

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
        if (this.animClock > 100_000.0f) this.animClock %= Math.max(1, nF * ft);
        float fPos = (this.animClock / ft) % Math.max(1, nF);
        int fa = ((int) fPos) % nF, fb = (fa + 1) % nF; float blend = fPos - (int) fPos;
        // Direct RLE g.fill rendering handles x8..x512 instantaneously with zero GPU texture staleness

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

        int midX = this.panelX + this.leftW + 6, midW = this.panelW - this.leftW - this.rightW - 12, tw = (midW - 27) / 6;
        PolyUI.drawCard(g, midX, this.bodyY, midW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        for (int i = 0; i < TOOLS.length; i++) {
            int tx = midX + 6 + i * (tw + 3);
            int w = (i == TOOLS.length - 1) ? (midW - 12 - (tw + 3) * (TOOLS.length - 1)) : tw;
            boolean act = this.tool == i;
            PolyUI.drawCard(g, tx, this.bodyY + 6, w, 16, 4, act ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, act ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
            g.centeredText(this.font, this.font.plainSubstrByWidth(TOOLS[i], w - 2), tx + w / 2, this.bodyY + 10, act ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
        }
        renderCanvas(g, mx, my);
        this.btnSize.draw(g, this.font, mx, my, this.modal == 0, dt); g.centeredText(this.font, "x" + this.canvasSize, this.btnSize.x + this.btnSize.w / 2, this.btnSize.y + 5, PolyUI.AMBER);
        this.btnBrush.draw(g, this.font, mx, my, this.modal == 0, dt); g.centeredText(this.font, BRUSH_SIZES[this.brushIdx] + "px", this.btnBrush.x + this.btnBrush.w / 2, this.btnBrush.y + 5, PolyUI.SKY);
        this.btnMirror.draw(g, this.font, mx, my, this.modal == 0, dt); g.centeredText(this.font, MIRROR_LABELS[this.mirrorMode], this.btnMirror.x + this.btnMirror.w / 2, this.btnMirror.y + 5, this.mirrorMode > 0 ? PolyUI.GREEN : PolyUI.TEXT_MUTED);
        this.btnUndo.enabled = !this.undoStack.isEmpty(); this.btnUndo.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnRedo.enabled = !this.redoStack.isEmpty(); this.btnRedo.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnClear.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnFlipH.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnFlipV.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnRot90.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnInvert.draw(g, this.font, mx, my, this.modal == 0, dt);

        PolyUI.drawCard(g, this.rx, this.bodyY, this.rightW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        g.centeredText(this.font, "Live • x" + this.canvasSize, this.rx + this.rightW / 2, this.bodyY + 6, PolyUI.TEXT_MUTED);
        PolyUI.drawCard(g, this.prevX - 2, this.prevY - 2, this.prevS + 4, this.prevS + 4, 6, PolyUI.INPUT_BG, PolyUI.ACCENT, 0, false);
        int S = this.canvasSize;
        {
            int[] pA = this.frames.get(fa), pB = this.frames.get(fb);
            boolean doLerp = this.interpolate && nF > 1;
            int step = Math.max(1, S / this.prevS);
            for (int y = 0; y < S; y += step) {
                int py0 = this.prevY + (y * this.prevS) / S;
                int py1 = this.prevY + Math.min(S, y + step) * this.prevS / S;
                if (py1 <= py0) continue;
                int runX = -1, runCol = 0;
                for (int x = 0; x < S; x += step) {
                    int col = doLerp ? PolyUI.lerpColor(pA[y * S + x], pB[y * S + x], blend) : pA[y * S + x];
                    if ((col >>> 24) == 0) col = 0;
                    if (col != runCol) {
                        if (runCol != 0) g.fill(this.prevX + (runX * this.prevS) / S, py0, this.prevX + (x * this.prevS) / S, py1, runCol);
                        runCol = col; runX = x;
                    }
                }
                if (runCol != 0) g.fill(this.prevX + (runX * this.prevS) / S, py0, this.prevX + this.prevS, py1, runCol);
            }
        }
        this.btnFPrev.enabled = this.frameIdx > 0; this.btnFNext.enabled = this.frameIdx < nF - 1;
        this.btnFPrev.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnFNext.draw(g, this.font, mx, my, this.modal == 0, dt);
        g.centeredText(this.font, (this.frameIdx + 1) + "/" + nF, this.rx + this.rightW / 2, this.frY + 5, PolyUI.TEXT_PRIMARY);
        this.btnAddFrame.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnDelFrame.enabled = nF > 1; this.btnDelFrame.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnDelayMinus.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnDelayPlus.draw(g, this.font, mx, my, this.modal == 0, dt);
        PolyUI.drawCard(g, this.rx + 26, this.frY + 39, 29, 16, 4, PolyUI.INPUT_BG, this.delayBox != null && this.delayBox.isFocused() ? PolyUI.AMBER : PolyUI.BORDER, 0, false);
        this.btnInterp.draw(g, this.font, mx, my, this.modal == 0, dt); g.centeredText(this.font, this.interpolate ? "Fade ON" : "Fade OFF", this.btnInterp.x + this.btnInterp.w / 2, this.btnInterp.y + 4, this.interpolate ? PolyUI.GREEN : PolyUI.TEXT_MUTED);

        int colW = this.rightW - 54;
        boolean ch = this.modal == 0 && hit(mx, my, this.rx + 8, this.colBtnY, colW, 20);
        PolyUI.drawCard(g, this.rx + 8, this.colBtnY, colW, 20, 5, ch ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, ch ? PolyUI.ACCENT : PolyUI.BORDER, PolyUI.SHEEN, false);
        PolyUI.roundedFill(g, this.rx + 12, this.colBtnY + 4, 12, 12, 3, this.activeColor);
        PolyUI.roundedOutline(g, this.rx + 12, this.colBtnY + 4, 12, 12, 3, PolyUI.BORDER_HOVER);
        g.text(this.font, this.font.plainSubstrByWidth(fmtHexA(this.activeColor) + " • Pick", colW - 22), this.rx + 28, this.colBtnY + 6, PolyUI.TEXT_PRIMARY, false);
        this.btnDarker.draw(g, this.font, mx, my, this.modal == 0, dt);
        this.btnLighter.draw(g, this.font, mx, my, this.modal == 0, dt);

        int halfTab = (this.rightW - 19) / 2;
        PolyUI.drawCard(g, this.rx + 8, this.palTabY, halfTab, 14, 3, !this.showCustomPalette ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, !this.showCustomPalette ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        g.centeredText(this.font, "Presets (36)", this.rx + 8 + halfTab / 2, this.palTabY + 3, !this.showCustomPalette ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_DIM);
        int cxTab = this.rx + 11 + halfTab;
        PolyUI.drawCard(g, cxTab, this.palTabY, this.rightW - 19 - halfTab, 14, 3, this.showCustomPalette ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, this.showCustomPalette ? PolyUI.SKY : PolyUI.BORDER, 0, false);
        g.centeredText(this.font, "Custom (12)", cxTab + (this.rightW - 19 - halfTab) / 2, this.palTabY + 3, this.showCustomPalette ? PolyUI.SKY : PolyUI.TEXT_DIM);

        int sw = (this.rightW - 16) / 6;
        if (!this.showCustomPalette) {
            for (int i = 0; i < PALETTE.length; i++) {
                int sx = this.rx + 8 + (i % 6) * sw, sy = this.palY + (i / 6) * 13;
                if (sy + 11 > this.bodyY + this.bodyH - 4) break;
                g.fill(sx, sy, sx + sw - 2, sy + 11, PALETTE[i]);
                if (PALETTE[i] == this.activeColor) g.outline(sx - 1, sy - 1, sw, 13, 0xFFFFFFFF);
            }
        } else {
            for (int i = 0; i < this.customColors.length; i++) {
                int sx = this.rx + 8 + (i % 6) * sw, sy = this.palY + (i / 6) * 21;
                g.fill(sx, sy, sx + sw - 2, sy + 17, this.customColors[i]);
                g.outline(sx - 1, sy - 1, sw, 19, i == this.customSlot ? 0xFFFFFFFF : PolyUI.BORDER);
            }
            if (this.palY + 56 < this.bodyY + this.bodyH - 18) g.centeredText(this.font, "Click color • edit in Picker", this.rx + this.rightW / 2, this.palY + 50, PolyUI.TEXT_DIM);
        }
        if (this.recY + 12 <= this.bodyY + this.bodyH - 3) {
            int rwRec = (this.rightW - 16) / this.recentColors.length;
            for (int i = 0; i < this.recentColors.length; i++) {
                int sx = this.rx + 8 + i * rwRec;
                g.fill(sx, this.recY, sx + rwRec - 2, this.recY + 11, this.recentColors[i]);
                if (this.recentColors[i] == this.activeColor) g.outline(sx - 1, this.recY - 1, rwRec, 13, 0xFFFFFFFF);
            }
        }

        PolyUI.drawCard(g, this.panelX, this.dockY, this.panelW, 32, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, false);
        g.text(this.font, this.font.plainSubstrByWidth(String.format(Locale.ROOT, "Zoom %.1fx • %dt (%.2fs) • Ctrl+Z/Y • Scroll zoom", this.zoom, ft, ft * 0.05f), Math.max(40, this.btnRevert.x - this.panelX - 16)), this.panelX + 10, this.dockY + 12, PolyUI.TEXT_DIM, false);
        this.btnRevert.enabled = LiteTexturePackStore.hasOverride(this.minecraft, this.activeItem);
        this.btnRevert.draw(g, this.font, mx, my, this.modal == 0, dt); this.btnSave.draw(g, this.font, mx, my, this.modal == 0, dt);
        super.extractRenderState(g, mx, my, d);

        if (this.modal == 1) renderPackModal(g, mx, my);
        else if (this.modal == 2) renderVariantsModal(g, mx, my, dt);
        else if (this.modal == 3) renderColorModal(g, mx, my, dt);
        else if (this.modal == 4) renderListsModal(g, mx, my, dt);
    }

    private int cellCoord(int origin, double texPos, float pan, float effSc) {
        return origin + Math.round((float) ((texPos - pan) * effSc));
    }

    private void renderCanvas(GuiGraphicsExtractor g, int mx, int my) {
        int S = this.canvasSize;
        float vis = S / this.zoom;
        clampPan();
        g.enableScissor(this.gridX, this.gridY, this.gridX + this.gridSize, this.gridY + this.gridSize);
        g.fill(this.gridX, this.gridY, this.gridX + this.gridSize, this.gridY + this.gridSize, 0xFF151A26);

        int xStart = Math.max(0, (int) Math.floor(this.panX));
        int xEnd = Math.min(S, (int) Math.ceil(this.panX + vis));
        int yStart = Math.max(0, (int) Math.floor(this.panY));
        int yEnd = Math.min(S, (int) Math.ceil(this.panY + vis));
        float effSc = this.gridSize / vis;

        // 1. Checkerboard (exact same rounded cell edges as pixels & gridlines)
        if (vis <= 32.0f) {
            for (int y = yStart; y < yEnd; y++) {
                int y0 = cellCoord(this.gridY, y, this.panY, effSc);
                int y1 = cellCoord(this.gridY, y + 1, this.panY, effSc);
                if (y1 <= y0) continue;
                for (int x = xStart; x < xEnd; x++) {
                    if (((x + y) & 1) == 0) {
                        int x0 = cellCoord(this.gridX, x, this.panX, effSc);
                        int x1 = cellCoord(this.gridX, x + 1, this.panX, effSc);
                        if (x1 > x0) g.fill(x0, y0, x1, y1, 0xFF1F2636);
                    }
                }
            }
        } else {
            int chk = Math.max(4, this.gridSize / 16);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) if (((x + y) & 1) == 0) {
                int x0 = this.gridX + Math.round((x * this.gridSize) / 16.0f);
                int x1 = this.gridX + Math.round(((x + 1) * this.gridSize) / 16.0f);
                int y0 = this.gridY + Math.round((y * this.gridSize) / 16.0f);
                int y1 = this.gridY + Math.round(((y + 1) * this.gridSize) / 16.0f);
                g.fill(x0, y0, x1, y1, 0xFF1F2636);
            }
        }

        // 2. Pixels (horizontal RLE, exact same rounded cell edges)
        int[] curPx = this.frames.get(this.frameIdx);
        int step = Math.max(1, (int) Math.ceil(vis / 128.0f));
        for (int y = yStart; y < yEnd; y += step) {
            int yNext = Math.min(yEnd, y + step);
            int y0 = cellCoord(this.gridY, y, this.panY, effSc);
            int y1 = cellCoord(this.gridY, yNext, this.panY, effSc);
            if (y1 <= y0) continue;
            int runX = xStart, runCol = 0;
            for (int x = xStart; x < xEnd; x += step) {
                int p = curPx[y * S + x];
                if ((p >>> 24) == 0) p = 0;
                if (p != runCol) {
                    if (runCol != 0) {
                        int sx0 = cellCoord(this.gridX, runX, this.panX, effSc);
                        int sx1 = cellCoord(this.gridX, x, this.panX, effSc);
                        if (sx1 > sx0) g.fill(sx0, y0, sx1, y1, runCol);
                    }
                    runCol = p;
                    runX = x;
                }
            }
            if (runCol != 0) {
                int sx0 = cellCoord(this.gridX, runX, this.panX, effSc);
                int sx1 = cellCoord(this.gridX, xEnd, this.panX, effSc);
                if (sx1 > sx0) g.fill(sx0, y0, sx1, y1, runCol);
            }
        }

        // 3. Gridlines (exact same cell edges, skip outer border)
        int gridStep = effSc >= 2.5f ? 1 : (effSc >= 1.25f ? 4 : (S >= 512 ? 32 : (S >= 256 ? 16 : 8)));
        int gCol = effSc >= 4.0f ? 0x24FFFFFF : (effSc >= 2.5f ? 0x16FFFFFF : 0x1CFFFFFF);
        int gx0 = Math.max(0, (xStart / gridStep) * gridStep);
        int gy0 = Math.max(0, (yStart / gridStep) * gridStep);
        for (int x = gx0; x <= xEnd; x += gridStep) {
            if (x <= 0 || x >= S) continue;
            int sx = cellCoord(this.gridX, x, this.panX, effSc);
            g.fill(sx, this.gridY, sx + 1, this.gridY + this.gridSize, gCol);
        }
        for (int y = gy0; y <= yEnd; y += gridStep) {
            if (y <= 0 || y >= S) continue;
            int sy = cellCoord(this.gridY, y, this.panY, effSc);
            g.fill(this.gridX, sy, this.gridX + this.gridSize, sy + 1, gCol);
        }

        // 4. Mirror lines
        if ((this.mirrorMode & 1) != 0) {
            int lineX = cellCoord(this.gridX, S * 0.5, this.panX, effSc);
            g.fill(lineX, this.gridY, lineX + 1, this.gridY + this.gridSize, 0xAA38BDF8);
        }
        if ((this.mirrorMode & 2) != 0) {
            int lineY = cellCoord(this.gridY, S * 0.5, this.panY, effSc);
            g.fill(this.gridX, lineY, this.gridX + this.gridSize, lineY + 1, 0xAAF472B6);
        }

        // 5. Line / Rect preview & cursor brush reticle
        if (this.shaping) {
            int pCol = this.shapeErase ? 0xAAEF4444 : PolyUI.withAlpha(this.activeColor, 0xCC);
            if (this.tool == 4) {
                int steps = Math.max(1, Math.max(Math.abs(this.shapeEndX - this.shapeStartX), Math.abs(this.shapeEndY - this.shapeStartY)));
                int br = BRUSH_SIZES[this.brushIdx], half = br / 2;
                for (int k = 0; k <= steps; k++) {
                    int px = this.shapeStartX + (this.shapeEndX - this.shapeStartX) * k / steps;
                    int py = this.shapeStartY + (this.shapeEndY - this.shapeStartY) * k / steps;
                    int sx0 = cellCoord(this.gridX, px - half, this.panX, effSc);
                    int sy0 = cellCoord(this.gridY, py - half, this.panY, effSc);
                    int sx1 = Math.max(sx0 + 1, cellCoord(this.gridX, px - half + br, this.panX, effSc));
                    int sy1 = Math.max(sy0 + 1, cellCoord(this.gridY, py - half + br, this.panY, effSc));
                    g.fill(sx0, sy0, sx1, sy1, pCol);
                }
            } else if (this.tool == 5) {
                int rx0 = Math.min(this.shapeStartX, this.shapeEndX), ry0 = Math.min(this.shapeStartY, this.shapeEndY);
                int rx1 = Math.max(this.shapeStartX, this.shapeEndX) + 1, ry1 = Math.max(this.shapeStartY, this.shapeEndY) + 1;
                int sx0 = cellCoord(this.gridX, rx0, this.panX, effSc);
                int sy0 = cellCoord(this.gridY, ry0, this.panY, effSc);
                int sx1 = Math.max(sx0 + 1, cellCoord(this.gridX, rx1, this.panX, effSc));
                int sy1 = Math.max(sy0 + 1, cellCoord(this.gridY, ry1, this.panY, effSc));
                if (this.shapeFilled) g.fill(sx0, sy0, sx1, sy1, pCol);
                else g.outline(sx0, sy0, sx1 - sx0, sy1 - sy0, pCol);
            }
        } else if (this.modal == 0 && hit(mx, my, this.gridX, this.gridY, this.gridSize, this.gridSize)) {
            int gx = gxClamp(mx), gy = gyClamp(my);
            int br = (this.tool == 2 || this.tool == 3) ? 1 : BRUSH_SIZES[this.brushIdx], half = br / 2;
            int sx0 = cellCoord(this.gridX, gx - half, this.panX, effSc);
            int sy0 = cellCoord(this.gridY, gy - half, this.panY, effSc);
            int sx1 = Math.max(sx0 + 2, cellCoord(this.gridX, gx - half + br, this.panX, effSc));
            int sy1 = Math.max(sy0 + 2, cellCoord(this.gridY, gy - half + br, this.panY, effSc));
            g.outline(sx0, sy0, sx1 - sx0, sy1 - sy0, this.tool == 1 ? 0xCCEF4444 : 0xCCFFFFFF);
        }

        g.disableScissor();
        g.outline(this.gridX - 1, this.gridY - 1, this.gridSize + 2, this.gridSize + 2, PolyUI.BORDER_HOVER);
    }

    private void renderColorModal(GuiGraphicsExtractor g, int mx, int my, float dt) {
        int mw = colorModalW(), mh = colorModalH(), x = colorModalX(), y = colorModalY();
        g.fill(0, 0, this.width, this.height, 0xB805070C);
        PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.ACCENT, PolyUI.SHEEN, true);
        g.text(this.font, "Color Picker & Custom Palette", x + 12, y + 10, PolyUI.TEXT_PRIMARY, true);
        g.text(this.font, "ESC / click out", x + mw - 78, y + 10, PolyUI.TEXT_DIM, false);

        int svX = x + 12, svY = y + 26, svS = 104, cellS = 4;
        for (int gy = 0; gy < svS; gy += cellS) for (int gx = 0; gx < svS; gx += cellS)
            g.fill(svX + gx, svY + gy, svX + gx + cellS, svY + gy + cellS, hsvArgb(this.hue, (float) gx / svS, 1.0f - (float) gy / svS, 255));
        g.outline(svX - 1, svY - 1, svS + 2, svS + 2, PolyUI.BORDER_HOVER);
        int cx = svX + Math.round(this.sat * svS), cy = svY + Math.round((1.0f - this.val) * svS);
        g.outline(cx - 3, cy - 3, 6, 6, 0xFFFFFFFF);

        int hbX = svX + svS + 8, hbW = 14;
        for (int gy = 0; gy < svS; gy += 2) g.fill(hbX, svY + gy, hbX + hbW, svY + gy + 2, hsvArgb((float) gy / svS, 1.0f, 1.0f, 255));
        g.outline(hbX - 1, svY - 1, hbW + 2, svS + 2, PolyUI.BORDER_HOVER);
        int hy = svY + Math.round(this.hue * svS);
        g.fill(hbX - 2, hy - 1, hbX + hbW + 2, hy + 2, 0xFFFFFFFF);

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

        int rowY = y + 138;
        g.text(this.font, "Old/New", x + 12, rowY + 5, PolyUI.TEXT_MUTED, false);
        g.fill(x + 56, rowY, x + 82, rowY + 18, this.oldColor); g.outline(x + 56, rowY, 26, 18, PolyUI.BORDER_HOVER);
        g.fill(x + 84, rowY, x + 110, rowY + 18, this.activeColor); g.outline(x + 84, rowY, 26, 18, 0xFFFFFFFF);
        PolyUI.drawCard(g, x + 116, rowY, 80, 18, 4, PolyUI.INPUT_BG, this.hexBox != null && this.hexBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        if (this.hexBox != null) this.hexBox.extractRenderState(g, mx, my, dt);

        String[] qLbl = {"Inv", "Rnd", "Gray"};
        int qAreaW = Math.max(78, x + mw - 12 - (x + 200)), qBw = (qAreaW - 6) / 3;
        int[] qX = {x + 200, x + 200 + qBw + 3, x + 200 + (qBw + 3) * 2}, qW = {qBw, qBw, qAreaW - (qBw + 3) * 2};
        for (int i = 0; i < 3; i++) {
            boolean qh = hit(mx, my, qX[i], rowY, qW[i], 18);
            PolyUI.drawCard(g, qX[i], rowY, qW[i], 18, 4, qh ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, qh ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
            g.centeredText(this.font, qLbl[i], qX[i] + qW[i] / 2, rowY + 5, PolyUI.TEXT_PRIMARY);
        }

        g.text(this.font, "Rec", x + 12, y + 167, PolyUI.TEXT_DIM, false);
        int rwRec = Math.max(18, (mw - 50) / this.recentColors.length);
        for (int i = 0; i < this.recentColors.length; i++) {
            int rcx = x + 38 + i * rwRec;
            g.fill(rcx, y + 164, rcx + rwRec - 4, y + 178, this.recentColors[i]);
            if (this.recentColors[i] == this.activeColor) g.outline(rcx - 1, y + 163, rwRec - 2, 16, 0xFFFFFFFF);
        }

        g.text(this.font, "Cust", x + 12, y + 192, PolyUI.SKY, false);
        int csw = Math.max(14, (mw - 108) / this.customColors.length);
        for (int i = 0; i < this.customColors.length; i++) {
            int rcx = x + 38 + i * csw;
            g.fill(rcx, y + 188, rcx + csw - 2, y + 204, this.customColors[i]);
            g.outline(rcx - 1, y + 187, csw, 18, i == this.customSlot ? 0xFFFFFFFF : PolyUI.BORDER);
        }
        int svBtnX = x + mw - 64, svBtnW = 52;
        boolean sh = hit(mx, my, svBtnX, y + 188, svBtnW, 16);
        PolyUI.drawCard(g, svBtnX, y + 188, svBtnW, 16, 4, sh ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, PolyUI.SKY, 0, false);
        g.centeredText(this.font, "+ Save", svBtnX + svBtnW / 2, y + 192, PolyUI.SKY);
        g.text(this.font, "Pick a custom slot, then click + Save to store " + fmtHexA(this.activeColor), x + 12, y + 213, PolyUI.TEXT_DIM, false);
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
        this.painting = false; this.erasing = false; this.panning = false; this.shaping = false; this.cDrag = -1; this.lastGx = -1; this.lastGy = -1;
        if (m != 0) {
            if (this.searchBox != null) this.searchBox.setFocused(false);
            if (this.delayBox != null) this.delayBox.setFocused(false);
        }
        if (this.varBox != null) { this.varBox.setVisible(m == 2); this.varBox.setFocused(m == 2); }
        if (this.listNameBox != null) { this.listNameBox.setVisible(m == 4); this.listNameBox.setFocused(m == 4); }
        if (this.hexBox != null) { this.hexBox.setVisible(m == 3); this.hexBox.setFocused(false); if (m == 3) { this.oldColor = this.activeColor; syncHsvFromColor(); setHexBoxSilent(fmtHexA(this.activeColor)); } }
        this.setFocused(m == 2 ? this.varBox : (m == 4 ? this.listNameBox : null));
        if (m == 1) { this.packHits.clear(); this.packHits.addAll(LiteTexturePackStore.findItemInPacks(this.minecraft, this.activeItem)); }
        if (m == 2) { this.variants.clear(); this.variants.addAll(LiteTexturePackStore.listVariants(this.activeItem)); LiteTexturePackStore.preloadVariantsAsync(this.activeItem); }
    }

    private void applyColorDrag(double mx, double my) {
        int mw = colorModalW(), x = colorModalX(), y = colorModalY();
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
        if (this.hexBox != null && !this.hexBox.isFocused()) setHexBoxSilent(fmtHexA(this.activeColor));
    }

    private int gxOf(double mx) { float vis = this.canvasSize / this.zoom; return (int) Math.floor(this.panX + ((mx - this.gridX) / this.gridSize) * vis); }
    private int gyOf(double my) { float vis = this.canvasSize / this.zoom; return (int) Math.floor(this.panY + ((my - this.gridY) / this.gridSize) * vis); }
    private int gxClamp(double mx) { return Math.max(0, Math.min(this.canvasSize - 1, gxOf(mx))); }
    private int gyClamp(double my) { return Math.max(0, Math.min(this.canvasSize - 1, gyOf(my))); }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (this.modal == 4) {
            if (e.button() != 0) return true;
            int mw = Math.min(316, this.panelW - 24), mh = 208, x = (this.width - mw) / 2, y = Math.max(20, (this.height - mh) / 2);
            if (this.listNameBox != null && hit(mx, my, x + 10, y + 32, mw - 148, 20)) { this.listNameBox.mouseClicked(e, dbl); this.setFocused(this.listNameBox); this.listNameBox.setFocused(true); return true; }
            if (this.listNameBox != null) { this.listNameBox.setFocused(false); this.setFocused(null); }
            if (this.btnListParent.hit(mx, my)) {
                List<String> opts = new ArrayList<>(); opts.add("");
                for (String cn : CAT_NAMES) opts.add(cn);
                for (LiteTextureListStore.CustomList tl : LiteTextureListStore.topLevel()) opts.add(tl.name);
                this.listParentPick = opts.get((opts.indexOf(this.listParentPick) + 1) % opts.size());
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
                    this.status = (added ? "Added to " : "Removed from ") + cl.name; this.statusCol = PolyUI.SKY; filterItems(); return true;
                }
                if (hit(mx, my, x + mw - 34, ry + 2, 22, 15)) {
                    if (this.listParentPick.equals(cl.name)) this.listParentPick = "";
                    LiteTextureListStore.delete(cl); this.catFilter = -1; filterItems(); return true;
                }
            }
            if (!hit(mx, my, x, y, mw, mh)) setModal(0);
            return true;
        }
        if (this.modal == 1) {
            if (e.button() != 0) return true;
            int mw = Math.min(300, this.panelW - 30), mh = 200, x = (this.width - mw) / 2, y = Math.max(24, (this.height - mh) / 2);
            for (int i = 0; i < this.packHits.size() && i < 7; i++) if (hit(mx, my, x + 10, y + 28 + i * 22, mw - 20, 19)) {
                LiteTexturePackStore.LoadedTex dec = LiteTexturePackStore.readFromPackHit(this.packHits.get(i), this.activeItem);
                if (dec != null && !dec.frames.isEmpty()) applyLoaded(dec, "Imported from " + this.packHits.get(i).label(), PolyUI.GREEN);
                setModal(0); return true;
            }
            setModal(0); return true;
        }
        if (this.modal == 2) {
            if (e.button() != 0) return true;
            int mw = Math.min(300, this.panelW - 30), mh = 200, x = (this.width - mw) / 2, y = Math.max(24, (this.height - mh) / 2);
            if (this.varBox != null && hit(mx, my, x + 10, y + 29, mw - 78, 20)) { this.varBox.mouseClicked(e, dbl); this.setFocused(this.varBox); this.varBox.setFocused(true); return true; }
            if (this.varBox != null) { this.varBox.setFocused(false); this.setFocused(null); }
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
            if (e.button() != 0) return true;
            int mw = colorModalW(), mh = colorModalH(), x = colorModalX(), y = colorModalY();
            if (!hit(mx, my, x, y, mw, mh)) { pushRecent(this.activeColor); setModal(0); return true; }
            int svX = x + 12, svY = y + 26, svS = 104, hbX = svX + svS + 8, hbW = 14, sx = hbX + hbW + 10, sw = x + mw - 12 - sx, rowY = y + 138;
            if (this.hexBox != null && hit(mx, my, x + 116, rowY, 80, 18)) { this.hexBox.mouseClicked(e, dbl); this.setFocused(this.hexBox); this.hexBox.setFocused(true); return true; }
            if (this.hexBox != null) { this.hexBox.setFocused(false); this.setFocused(null); }
            if (hit(mx, my, svX, svY, svS, svS)) { this.cDrag = 0; applyColorDrag(mx, my); return true; }
            if (hit(mx, my, hbX, svY, hbW, svS)) { this.cDrag = 1; applyColorDrag(mx, my); return true; }
            for (int i = 0; i < 4; i++) if (hit(mx, my, sx, svY + i * 26 + 8, sw, 14)) { this.cDrag = 2 + i; applyColorDrag(mx, my); return true; }
            if (hit(mx, my, x + 56, rowY, 26, 18)) { this.activeColor = this.oldColor; syncHsvFromColor(); setHexBoxSilent(fmtHexA(this.activeColor)); return true; }
            int qAreaW = Math.max(78, x + mw - 12 - (x + 200)), qBw = (qAreaW - 6) / 3;
            int[] qX = {x + 200, x + 200 + qBw + 3, x + 200 + (qBw + 3) * 2}, qW = {qBw, qBw, qAreaW - (qBw + 3) * 2};
            if (hit(mx, my, qX[0], rowY, qW[0], 18)) { this.activeColor = (this.activeColor & 0xFF000000) | (~this.activeColor & 0x00FFFFFF); syncHsvFromColor(); setHexBoxSilent(fmtHexA(this.activeColor)); return true; }
            if (hit(mx, my, qX[1], rowY, qW[1], 18)) { int a = this.activeColor & 0xFF000000; this.activeColor = (a == 0 ? 0xFF000000 : a) | ThreadLocalRandom.current().nextInt(0x01000000); syncHsvFromColor(); setHexBoxSilent(fmtHexA(this.activeColor)); return true; }
            if (hit(mx, my, qX[2], rowY, qW[2], 18)) { int r = (this.activeColor >>> 16) & 255, gg = (this.activeColor >>> 8) & 255, b = this.activeColor & 255, l = Math.round(0.299f * r + 0.587f * gg + 0.114f * b); this.activeColor = (this.activeColor & 0xFF000000) | (l << 16) | (l << 8) | l; syncHsvFromColor(); setHexBoxSilent(fmtHexA(this.activeColor)); return true; }
            int rwRec = Math.max(18, (mw - 50) / this.recentColors.length);
            for (int i = 0; i < this.recentColors.length; i++) if (hit(mx, my, x + 38 + i * rwRec, y + 164, rwRec - 4, 14)) { this.activeColor = this.recentColors[i]; syncHsvFromColor(); setHexBoxSilent(fmtHexA(this.activeColor)); return true; }
            int csw = Math.max(14, (mw - 108) / this.customColors.length);
            for (int i = 0; i < this.customColors.length; i++) if (hit(mx, my, x + 38 + i * csw, y + 188, csw - 2, 16)) { this.customSlot = i; this.activeColor = this.customColors[i]; syncHsvFromColor(); setHexBoxSilent(fmtHexA(this.activeColor)); return true; }
            if (hit(mx, my, x + mw - 64, y + 188, 52, 16)) { this.customColors[this.customSlot] = this.activeColor; saveCustomPalette(); this.status = "Saved to custom #" + (this.customSlot + 1); this.statusCol = PolyUI.SKY; return true; }
            return true;
        }
        if (e.button() == 0 && this.searchBox != null && hit(mx, my, this.panelX + 6, this.bodyY + 6, this.leftW - 12, 20)) {
            if (this.delayBox != null) this.delayBox.setFocused(false);
            this.searchBox.mouseClicked(e, dbl); this.setFocused(this.searchBox); this.searchBox.setFocused(true); return true;
        }
        if (e.button() == 0 && this.delayBox != null && hit(mx, my, this.rx + 26, this.frY + 39, 29, 16)) {
            if (this.searchBox != null) this.searchBox.setFocused(false);
            this.delayBox.mouseClicked(e, dbl); this.setFocused(this.delayBox); this.delayBox.setFocused(true); return true;
        }
        if (this.searchBox != null) this.searchBox.setFocused(false);
        if (this.delayBox != null) this.delayBox.setFocused(false);
        this.setFocused(null);
        if (super.mouseClicked(e, dbl)) return true;

        if (hit(mx, my, this.gridX, this.gridY, this.gridSize, this.gridSize)) {
            if (e.button() == 2) { this.panning = true; this.panLastX = mx; this.panLastY = my; return true; }
            if (e.button() != 0 && e.button() != 1) return false;
            int gx = gxClamp(mx), gy = gyClamp(my);
            if (e.button() == 0 && this.tool == 3) { applyToolAt(gx, gy, false); return true; }
            if (this.tool == 4 || this.tool == 5) {
                this.shaping = true; this.shapeErase = (e.button() == 1); this.shapeFilled = (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
                this.shapeStartX = this.shapeEndX = gx; this.shapeStartY = this.shapeEndY = gy; return true;
            }
            pushUndo(); this.painting = e.button() == 0; this.erasing = e.button() == 1;
            if (this.tool == 0 && !this.erasing) pushRecent(this.activeColor);
            this.lastGx = gx; this.lastGy = gy; applyToolAt(gx, gy, this.erasing); return true;
        }
        if (e.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnFromPack.hit(mx, my)) { setModal(1); return true; }
        if (this.btnVariants.hit(mx, my)) { setModal(2); return true; }
        if (hit(mx, my, this.rx + 8, this.colBtnY, this.rightW - 54, 20)) { setModal(3); return true; }
        if (this.btnDarker.hit(mx, my)) { nudgeShade(-0.10f); return true; }
        if (this.btnLighter.hit(mx, my)) { nudgeShade(+0.10f); return true; }
        if (this.btnSave.hit(mx, my)) { boolean ok = LiteTexturePackStore.saveAndApply(this.minecraft, this.activeItem, this.canvasSize, this.frames, this.frameTime, this.interpolate); this.status = ok ? "Saved & applied!" : "Save failed"; this.statusCol = ok ? PolyUI.GREEN : PolyUI.DANGER; return true; }
        if (this.btnRevert.enabled && this.btnRevert.hit(mx, my)) { LiteTexturePackStore.revertItem(this.minecraft, this.activeItem); loadItem(this.activeItem); this.status = "Reverted to vanilla"; return true; }
        if (this.btnSize.hit(mx, my)) { cycleCanvasSize(); return true; }
        if (this.btnBrush.hit(mx, my)) { this.brushIdx = (this.brushIdx + 1) % BRUSH_SIZES.length; return true; }
        if (this.btnMirror.hit(mx, my)) { this.mirrorMode = (this.mirrorMode + 1) & 3; return true; }
        if (this.btnUndo.enabled && this.btnUndo.hit(mx, my)) { doUndo(); return true; }
        if (this.btnRedo.enabled && this.btnRedo.hit(mx, my)) { doRedo(); return true; }
        if (this.btnClear.hit(mx, my)) { pushUndo(); this.frames.set(this.frameIdx, new int[this.canvasSize * this.canvasSize]); this.prevLastFrame = -1; markFullDirty(); captureCleanFrame(this.frameIdx); this.status = "Cleared frame"; this.statusCol = PolyUI.AMBER; return true; }
        if (this.btnFlipH.hit(mx, my)) { transformFlipH(); return true; }
        if (this.btnFlipV.hit(mx, my)) { transformFlipV(); return true; }
        if (this.btnRot90.hit(mx, my)) { transformRot90(); return true; }
        if (this.btnInvert.hit(mx, my)) { transformInvert(); return true; }
        if (this.btnFPrev.enabled && this.btnFPrev.hit(mx, my)) { this.frameIdx--; clearHistory(); this.prevLastFrame = -1; markFullDirty(); this.status = "Frame " + (this.frameIdx + 1) + "/" + this.frames.size(); return true; }
        if (this.btnFNext.enabled && this.btnFNext.hit(mx, my)) { this.frameIdx++; clearHistory(); this.prevLastFrame = -1; markFullDirty(); this.status = "Frame " + (this.frameIdx + 1) + "/" + this.frames.size(); return true; }
        if (this.btnAddFrame.hit(mx, my)) { this.frames.add(this.frameIdx + 1, this.frames.get(this.frameIdx).clone()); this.frameIdx++; clearHistory(); this.prevLastFrame = -1; markFullDirty(); captureClean(); this.status = "Added frame " + (this.frameIdx + 1) + "/" + this.frames.size(); return true; }
        if (this.btnDelFrame.enabled && this.btnDelFrame.hit(mx, my)) { this.frames.remove(this.frameIdx); this.frameIdx = Math.max(0, this.frameIdx - 1); clearHistory(); this.prevLastFrame = -1; markFullDirty(); captureClean(); this.status = "Deleted frame"; return true; }
        if (this.btnDelayMinus.hit(mx, my)) { this.frameTime = Math.max(1, this.frameTime - 1); if (this.delayBox != null) this.delayBox.setValue(String.valueOf(this.frameTime)); return true; }
        if (this.btnDelayPlus.hit(mx, my)) { this.frameTime = Math.min(200, this.frameTime + 1); if (this.delayBox != null) this.delayBox.setValue(String.valueOf(this.frameTime)); return true; }
        if (this.btnInterp.hit(mx, my)) { this.interpolate = !this.interpolate; this.prevLastFrame = -1; return true; }

        int midX = this.panelX + this.leftW + 6, midW = this.panelW - this.leftW - this.rightW - 12, tw = (midW - 27) / 6;
        for (int i = 0; i < TOOLS.length; i++) {
            int tx = midX + 6 + i * (tw + 3), w = (i == TOOLS.length - 1) ? (midW - 12 - (tw + 3) * (TOOLS.length - 1)) : tw;
            if (hit(mx, my, tx, this.bodyY + 6, w, 16)) { this.tool = i; return true; }
        }
        int halfTab = (this.rightW - 19) / 2;
        if (hit(mx, my, this.rx + 8, this.palTabY, halfTab, 14)) { this.showCustomPalette = false; return true; }
        if (hit(mx, my, this.rx + 11 + halfTab, this.palTabY, this.rightW - 19 - halfTab, 14)) { this.showCustomPalette = true; return true; }
        int sw = (this.rightW - 16) / 6;
        if (!this.showCustomPalette) {
            for (int i = 0; i < PALETTE.length; i++) {
                int sy = this.palY + (i / 6) * 13; if (sy + 11 > this.bodyY + this.bodyH - 4) break;
                if (hit(mx, my, this.rx + 8 + (i % 6) * sw, sy, sw - 2, 11)) { this.activeColor = PALETTE[i]; syncHsvFromColor(); return true; }
            }
        } else {
            for (int i = 0; i < this.customColors.length; i++) if (hit(mx, my, this.rx + 8 + (i % 6) * sw, this.palY + (i / 6) * 21, sw - 2, 17)) { this.customSlot = i; this.activeColor = this.customColors[i]; syncHsvFromColor(); return true; }
        }
        if (this.recY + 12 <= this.bodyY + this.bodyH - 3) {
            int rwRec = (this.rightW - 16) / this.recentColors.length;
            for (int i = 0; i < this.recentColors.length; i++) if (hit(mx, my, this.rx + 8 + i * rwRec, this.recY, rwRec - 2, 11)) { this.activeColor = this.recentColors[i]; syncHsvFromColor(); return true; }
        }
        if (this.btnLists.hit(mx, my)) { setModal(4); return true; }
        if (this.btnCat.hit(mx, my)) { int maxCat = 7 + LiteTextureListStore.topLevel().size(); this.catFilter = this.catFilter >= maxCat ? -1 : this.catFilter + 1; this.listScroll = 0; filterItems(); return true; }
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

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (this.modal == 3 && this.cDrag >= 0) { applyColorDrag(e.x(), e.y()); return true; }
        if (this.modal == 2 && this.varBox != null && this.varBox.isFocused()) { this.varBox.mouseDragged(e, dx, dy); return true; }
        if (this.modal == 3 && this.hexBox != null && this.hexBox.isFocused()) { this.hexBox.mouseDragged(e, dx, dy); return true; }
        if (this.modal == 4 && this.listNameBox != null && this.listNameBox.isFocused()) { this.listNameBox.mouseDragged(e, dx, dy); return true; }
        if (this.modal != 0) return true;
        if (this.panning) { float vis = this.canvasSize / this.zoom; this.panX -= (float) ((e.x() - this.panLastX) * vis / this.gridSize); this.panY -= (float) ((e.y() - this.panLastY) * vis / this.gridSize); this.panLastX = e.x(); this.panLastY = e.y(); clampPan(); return true; }
        if (this.shaping) { this.shapeEndX = gxClamp(e.x()); this.shapeEndY = gyClamp(e.y()); this.shapeFilled = (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0; return true; }
        if ((this.painting || this.erasing) && (this.erasing || this.tool <= 1)) {
            if (hit(e.x(), e.y(), this.gridX, this.gridY, this.gridSize, this.gridSize)) {
                int gx = gxOf(e.x()), gy = gyOf(e.y());
                if (this.lastGx >= 0) drawLine(this.lastGx, this.lastGy, gx, gy, this.erasing); else applyToolAt(gx, gy, this.erasing);
                this.lastGx = gx; this.lastGy = gy;
            } else { this.lastGx = -1; this.lastGy = -1; }
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        int b = e.button();
        if (this.shaping && b == (this.shapeErase ? 1 : 0)) {
            pushUndo(); if (!this.shapeErase) pushRecent(this.activeColor);
            if (this.tool == 4) drawLine(this.shapeStartX, this.shapeStartY, this.shapeEndX, this.shapeEndY, this.shapeErase);
            else if (this.tool == 5) drawRectShape(this.shapeStartX, this.shapeStartY, this.shapeEndX, this.shapeEndY, this.shapeErase, this.shapeFilled);
            this.prevLastFrame = -1; captureCleanFrame(this.frameIdx); this.shaping = false;
        }
        if ((b == 0 && this.painting) || (b == 1 && this.erasing)) captureCleanFrame(this.frameIdx);
        if (b == 0) { this.painting = false; this.cDrag = -1; this.lastGx = -1; this.lastGy = -1; }
        if (b == 1) { this.erasing = false; this.lastGx = -1; this.lastGy = -1; }
        if (b == 2) this.panning = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.modal != 0) return true;
        if (hit(mx, my, this.gridX, this.gridY, this.gridSize, this.gridSize)) {
            float maxZoom = this.canvasSize >= 256 ? 32.0f : 16.0f, oldZ = this.zoom;
            this.zoom = Math.max(1.0f, Math.min(maxZoom, this.zoom * (sy > 0 ? 1.25f : 0.8f)));
            float fx = (float) ((mx - this.gridX) / this.gridSize), fy = (float) ((my - this.gridY) / this.gridSize);
            this.panX += fx * (this.canvasSize / oldZ - this.canvasSize / this.zoom);
            this.panY += fy * (this.canvasSize / oldZ - this.canvasSize / this.zoom);
            clampPan(); return true;
        }
        if (mx >= this.panelX && mx < this.panelX + this.leftW) {
            int max = Math.max(0, this.displayRows.size() * 18 - Math.max(0, this.bodyH - 54));
            this.listScroll = Math.max(0, Math.min(max, this.listScroll + (sy > 0 ? -24 : 24))); return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (this.modal == 2) { if (this.varBox != null && this.varBox.isFocused()) this.varBox.charTyped(e); return true; }
        if (this.modal == 3) { if (this.hexBox != null && this.hexBox.isFocused()) this.hexBox.charTyped(e); return true; }
        if (this.modal == 4) { if (this.listNameBox != null && this.listNameBox.isFocused()) this.listNameBox.charTyped(e); return true; }
        if (this.modal != 0) return true;
        return super.charTyped(e);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (this.modal != 0) {
            if (e.key() == GLFW.GLFW_KEY_ESCAPE) { setModal(0); return true; }
            if (this.modal == 2 && this.varBox != null && this.varBox.isFocused()) this.varBox.keyPressed(e);
            else if (this.modal == 3 && this.hexBox != null && this.hexBox.isFocused()) this.hexBox.keyPressed(e);
            else if (this.modal == 4 && this.listNameBox != null && this.listNameBox.isFocused()) this.listNameBox.keyPressed(e);
            return true;
        }
        boolean typing = (this.searchBox != null && this.searchBox.isFocused()) || (this.delayBox != null && this.delayBox.isFocused());
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (typing) { if (this.searchBox != null) this.searchBox.setFocused(false); if (this.delayBox != null) this.delayBox.setFocused(false); this.setFocused(null); return true; }
            onClose(); return true;
        }
        if (!typing) {
            boolean ctrl = (e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, shift = (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
            if (ctrl && e.key() == GLFW.GLFW_KEY_Z) { if (shift) doRedo(); else doUndo(); return true; }
            if (ctrl && e.key() == GLFW.GLFW_KEY_Y) { doRedo(); return true; }
            if (e.key() == GLFW.GLFW_KEY_B) { this.tool = 0; return true; }
            if (e.key() == GLFW.GLFW_KEY_E) { this.tool = 1; return true; }
            if (e.key() == GLFW.GLFW_KEY_G) { this.tool = 2; return true; }
            if (e.key() == GLFW.GLFW_KEY_I) { this.tool = 3; return true; }
            if (e.key() == GLFW.GLFW_KEY_L) { this.tool = 4; return true; }
            if (e.key() == GLFW.GLFW_KEY_R) { this.tool = 5; return true; }
            if (e.key() == GLFW.GLFW_KEY_M) { this.mirrorMode = (this.mirrorMode + 1) & 3; return true; }
            if (e.key() == GLFW.GLFW_KEY_LEFT_BRACKET) { this.brushIdx = Math.max(0, this.brushIdx - 1); return true; }
            if (e.key() == GLFW.GLFW_KEY_RIGHT_BRACKET) { this.brushIdx = Math.min(BRUSH_SIZES.length - 1, this.brushIdx + 1); return true; }
        }
        return super.keyPressed(e);
    }

    @Override public void removed() { releaseTex(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { releaseTex(); this.minecraft.gui.setScreen(this.parent); }
}
