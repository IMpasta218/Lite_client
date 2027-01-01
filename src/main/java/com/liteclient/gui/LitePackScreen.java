package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.config.LitePackPinManager;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.IoSupplier;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public class LitePackScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38, ROW_H = 24, GAP = 3, STEP = ROW_H + GAP;
    private static final AtomicInteger ICON_SEQ = new AtomicInteger(0);

    private final Screen parent;
    private final Options options;
    private final PackRepository repo;
    private final Path rootDir;

    private final Map<String, PackMeta> packIndex = new HashMap<>();
    private final Map<String, Identifier> packIcons = new HashMap<>();
    private final Map<String, String> fileToFolder = new HashMap<>();
    private final Set<String> allFolders = new HashSet<>();
    private final List<String> selectedIds = new ArrayList<>();
    private final List<String> initialSelectedIds = new ArrayList<>();
    private final List<AvailItem> availItems = new ArrayList<>();
    private final List<Integer> visibleSelectedIdx = new ArrayList<>();

    private String currentFolder = "", query = "", statusMsg = "";
    private double leftScroll = 0.0, leftMax = 0.0, rightScroll = 0.0, rightMax = 0.0;
    private long lastFrameNs = 0L;
    private boolean creatingFolder = false, needsReload = false, showModPacks = false;
    public void markNeedsReload() { this.needsReload = true; }

    private EditBox searchBox, folderBox;
    private int panelX, panelW, headerY, searchY, crumbY, bodyY, bodyH, dockY, dockW, dockX;
    private int leftX, leftW, rightX, rightW, modalX, modalY, modalW, modalH;

    private final PolyUI.Btn btnModPacks = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnGetPacks = new PolyUI.Btn("+ Download", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnNewFolder = new PolyUI.Btn("+ Folder", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnCancel = new PolyUI.Btn("Cancel", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnApply = new PolyUI.Btn("Apply", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnModalCancel = new PolyUI.Btn("Cancel", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnModalCreate = new PolyUI.Btn("Create", PolyUI.Btn.PRIMARY);

    public LitePackScreen(Screen parent, Options options) {
        super(Component.literal("Resource Packs"));
        this.parent = parent; this.options = options;
        this.repo = Minecraft.getInstance().getResourcePackRepository();
        this.rootDir = Minecraft.getInstance().getResourcePackDirectory();
    }

    @Override
    protected void init() {
        int padX = Math.max(10, Math.min(24, this.width / 28));
        this.panelW = Math.min(600, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.searchY = this.headerY + HEADER_H + 6;
        this.crumbY = this.searchY + 26; this.bodyY = this.crumbY + 18;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(90, this.dockY - 8 - this.bodyY);
        this.leftW = (this.panelW - 10) / 2; this.rightW = this.panelW - 10 - this.leftW;
        this.leftX = this.panelX; this.rightX = this.panelX + this.leftW + 10;

        setRect(this.btnVanilla, this.panelX + this.panelW - 60, this.headerY + 8, 50, 22);
        setRect(this.btnNewFolder, this.btnVanilla.x - 62, this.headerY + 8, 58, 22);
        setRect(this.btnGetPacks, this.btnNewFolder.x - 76, this.headerY + 8, 72, 22);
        setRect(this.btnModPacks, this.btnGetPacks.x - 66, this.headerY + 8, 62, 22);

        this.dockW = Math.min(this.panelW, 240); this.dockX = (this.width - this.dockW) / 2;
        int bw = (this.dockW - 26) / 2;
        setRect(this.btnCancel, this.dockX + 10, this.dockY + 7, bw, 24);
        setRect(this.btnApply, this.btnCancel.x + bw + 6, this.dockY + 7, bw, 24);

        this.modalW = Math.min(280, this.panelW - 20); this.modalH = 98;
        this.modalX = (this.width - this.modalW) / 2; this.modalY = (this.height - this.modalH) / 2;
        int mbw = (this.modalW - 34) / 2;
        setRect(this.btnModalCancel, this.modalX + 14, this.modalY + 66, mbw, 22);
        setRect(this.btnModalCreate, this.btnModalCancel.x + mbw + 6, this.modalY + 66, mbw, 22);

        String prev = this.searchBox != null ? this.searchBox.getValue() : this.query;
        this.searchBox = makeInput(this.panelX + 20, this.searchY + 7, this.panelW - 28, 48, "Search packs & subfolders...", prev);
        this.searchBox.setResponder(v -> { this.query = v == null ? "" : v.trim().toLowerCase(Locale.ROOT); this.leftScroll = 0; rebuildAvailable(); });
        this.addRenderableWidget(this.searchBox);

        this.folderBox = makeInput(this.modalX + 20, this.modalY + 38, this.modalW - 40, 32, "Folder name (e.g. PvP)", "");
        this.folderBox.setVisible(this.creatingFolder);
        this.addWidget(this.folderBox);

        if (this.packIndex.isEmpty() || this.needsReload) { this.needsReload = false; reloadPacks(); }
        else rebuildAvailable();
    }

    private EditBox makeInput(int x, int y, int w, int max, String hint, String val) {
        EditBox b = new EditBox(this.font, x, y, Math.max(24, w), 12, Component.literal(hint));
        b.setBordered(false); b.setMaxLength(max); b.setTextColor(PolyUI.TEXT_PRIMARY);
        b.setHint(Component.literal(hint)); b.setValue(val == null ? "" : val);
        return b;
    }

    private void releaseIcons() {
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (mc != null) {
            for (Identifier id : this.packIcons.values()) {
                try { mc.getTextureManager().release(id); } catch (Throwable ignored) {}
            }
        }
        this.packIcons.clear();
    }

    private void cachePackIcon(Pack p, String id) {
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        if (mc == null) return;
        try (PackResources res = p.open()) {
            IoSupplier<InputStream> sup = res.getRootResource("pack.png");
            if (sup == null) return;
            try (InputStream in = sup.get(); NativeImage raw = NativeImage.read(in)) {
                int rw = raw.getWidth(), rh = raw.getHeight();
                if (rw <= 0 || rh <= 0) return;
                NativeImage icon = new NativeImage(20, 20, false);
                for (int y = 0; y < 20; y++) {
                    int sy = Math.min(rh - 1, (y * rh) / 20);
                    for (int x = 0; x < 20; x++) icon.setPixel(x, y, raw.getPixel(Math.min(rw - 1, (x * rw) / 20), sy));
                }
                Identifier texId = Identifier.fromNamespaceAndPath("liteclient", "pack_ico_" + ICON_SEQ.incrementAndGet());
                DynamicTexture dyn = new DynamicTexture(() -> texId.toString(), icon);
                mc.getTextureManager().register(texId, dyn);
                this.packIcons.put(id, texId);
            }
        } catch (Throwable ignored) {}
    }

    private void reloadPacks() {
        this.repo.reload();
        releaseIcons();
        this.packIndex.clear(); this.fileToFolder.clear(); this.allFolders.clear(); this.selectedIds.clear();
        scanDir(this.rootDir, "", 0);
        for (Pack p : this.repo.getAvailablePacks()) {
            String id = p.getId(), key = id.startsWith("file/") ? id.substring(5) : id;
            String folder = this.fileToFolder.getOrDefault(key, "");
            String title = p.getTitle().getString(), desc = p.getDescription().getString().replace('\n', ' ');
            boolean compat = p.getCompatibility().isCompatible();
            boolean locked = p.isRequired() || p.isFixedPosition();
            boolean isVanilla = id.equals("vanilla") || id.equals("programmer_art") || id.equals("high_contrast");
            boolean isLite = id.contains("liteclient");
            boolean modPack = (!id.startsWith("file/") && !isVanilla && !isLite) || title.startsWith("Fabric Mod ");
            this.packIndex.put(id, new PackMeta(id, title, desc, folder, (title + " " + desc + " " + folder).toLowerCase(Locale.ROOT), compat, locked, modPack));
            if (!modPack || this.showModPacks || this.repo.getSelectedIds().contains(id)) cachePackIcon(p, id);
        }
        for (String id : this.repo.getSelectedIds()) if (this.packIndex.containsKey(id)) this.selectedIds.add(id);
        this.initialSelectedIds.clear(); this.initialSelectedIds.addAll(this.selectedIds);
        LitePackPinManager.pruneUnpinned();
        for (PackMeta m : this.packIndex.values()) {
            if (LitePackPinManager.isPinned(m.id)) LitePackPinManager.preloadOneAsync(m.id, resolvePackPath(m));
        }
        rebuildAvailable();
    }

    private void scanDir(Path dir, String rel, int depth) {
        if (depth > 3 || !Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                String name = p.getFileName() == null ? "" : p.getFileName().toString();
                if (name.isEmpty() || name.startsWith(".")) continue;
                if (Files.isDirectory(p) && !Files.isSymbolicLink(p)) {
                    if (Files.exists(p.resolve("pack.mcmeta"))) this.fileToFolder.put(name, rel);
                    else {
                        String sub = rel.isEmpty() ? name : rel + "/" + name;
                        this.allFolders.add(sub);
                        scanDir(p, sub, depth + 1);
                    }
                } else if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    this.fileToFolder.put(name, rel);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void rebuildAvailable() {
        this.availItems.clear();
        Set<String> selSet = new HashSet<>(this.selectedIds);
        if (!this.query.isEmpty()) {
            List<PackMeta> hits = new ArrayList<>();
            for (PackMeta m : this.packIndex.values()) {
                if (selSet.contains(m.id)) continue;
                if (!this.showModPacks && m.modPack) continue;
                if (m.hay.contains(this.query)) hits.add(m);
            }
            hits.sort(Comparator.comparing((PackMeta m) -> !LitePackPinManager.isPinned(m.id)).thenComparing(m -> m.title, String.CASE_INSENSITIVE_ORDER));
            for (PackMeta m : hits) this.availItems.add(new AvailItem(false, "", m, 0));
        } else {
            if (!this.currentFolder.isEmpty()) this.availItems.add(new AvailItem(true, "..", null, -1));
            List<String> childDirs = new ArrayList<>();
            String prefix = this.currentFolder.isEmpty() ? "" : this.currentFolder + "/";
            for (String f : this.allFolders) {
                if (!prefix.isEmpty() && !f.startsWith(prefix)) continue;
                String rest = f.substring(prefix.length());
                if (!rest.isEmpty() && !rest.contains("/")) childDirs.add(f);
            }
            childDirs.sort(String.CASE_INSENSITIVE_ORDER);
            for (String dir : childDirs) {
                int cnt = 0; String dp = dir + "/";
                for (PackMeta m : this.packIndex.values()) if (m.folder.equals(dir) || m.folder.startsWith(dp)) cnt++;
                this.availItems.add(new AvailItem(true, dir.substring(prefix.length()), null, cnt));
            }
            List<PackMeta> packs = new ArrayList<>();
            for (PackMeta m : this.packIndex.values()) {
                if (selSet.contains(m.id) || !m.folder.equals(this.currentFolder)) continue;
                if (!this.showModPacks && m.modPack) continue;
                packs.add(m);
            }
            packs.sort(Comparator.comparing((PackMeta m) -> !LitePackPinManager.isPinned(m.id)).thenComparing(m -> m.title, String.CASE_INSENSITIVE_ORDER));
            for (PackMeta m : packs) this.availItems.add(new AvailItem(false, "", m, 0));
        }
        this.visibleSelectedIdx.clear();
        for (int i = 0; i < this.selectedIds.size(); i++) {
            PackMeta m = this.packIndex.get(this.selectedIds.get(i));
            if (m == null) continue;
            if (!this.showModPacks && m.modPack) continue;
            this.visibleSelectedIdx.add(i);
        }
        int viewH = this.bodyH - 22;
        this.leftMax = Math.max(0.0, this.availItems.size() * STEP - viewH);
        this.rightMax = Math.max(0.0, this.visibleSelectedIdx.size() * STEP - viewH);
        this.leftScroll = Math.max(0.0, Math.min(this.leftMax, this.leftScroll));
        this.rightScroll = Math.max(0.0, Math.min(this.rightMax, this.rightScroll));
    }

    private void createFolder() {
        String raw = this.folderBox != null ? this.folderBox.getValue().trim() : "";
        String clean = raw.replaceAll("[\\\\/:*?\"<>|]", "").replace("..", "").trim();
        if (clean.isEmpty()) { this.statusMsg = "Enter a valid folder name"; return; }
        Path target = this.currentFolder.isEmpty() ? this.rootDir.resolve(clean) : this.rootDir.resolve(this.currentFolder).resolve(clean);
        try {
            Files.createDirectories(target);
            this.allFolders.add(this.currentFolder.isEmpty() ? clean : this.currentFolder + "/" + clean);
            this.statusMsg = "Created folder: " + clean;
        } catch (Exception e) { this.statusMsg = "Could not create folder"; }
        setModal(false); rebuildAvailable();
    }

    private void setModal(boolean open) {
        this.creatingFolder = open;
        if (this.folderBox != null) { this.folderBox.setVisible(open); this.folderBox.setFocused(open); if (open) this.folderBox.setValue(""); }
        this.setFocused(open ? this.folderBox : null);
        if (open && this.searchBox != null) this.searchBox.setFocused(false);
    }

    private Path resolvePackPath(PackMeta m) {
        if (m == null || !m.id.startsWith("file/")) return null;
        return (m.folder.isEmpty() ? this.rootDir : this.rootDir.resolve(m.folder)).resolve(m.id.substring(5));
    }

    private void applyAndClose() {
        if (this.selectedIds.equals(this.initialSelectedIds)) {
            onClose();
            return;
        }
        this.repo.setSelected(this.selectedIds);
        this.options.updateResourcePacks(this.repo);
        this.options.save();
        this.minecraft.reloadResourcePacks();
        onClose();
    }

    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private static void drawFolderIcon(GuiGraphicsExtractor g, int x, int y, int col) {
        g.fill(x, y, x + 5, y + 2, col); PolyUI.roundedFill(g, x, y + 1, 14, 10, 2, col);
        g.fill(x + 1, y + 2, x + 13, y + 3, PolyUI.withAlpha(0xFFFFFF, 0x35));
    }

    private void drawPackThumb(GuiGraphicsExtractor g, PackMeta m, int ix, int iy) {
        Identifier ico = this.packIcons.get(m.id);
        if (ico != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, ico, ix, iy, 0f, 0f, 20, 20, 20, 20, 20, 20);
            g.outline(ix, iy, 20, 20, PolyUI.withAlpha(m.compat ? PolyUI.BORDER_HOVER : PolyUI.AMBER, 0xAA));
        } else {
            PolyUI.drawCard(g, ix, iy, 20, 20, 4, PolyUI.INPUT_BG, m.compat ? PolyUI.BORDER_HOVER : PolyUI.AMBER, 0, false);
            String glyph = m.title.isEmpty() ? "P" : m.title.substring(0, 1).toUpperCase(Locale.ROOT);
            g.centeredText(this.font, glyph, ix + 10, iy + 6, m.compat ? PolyUI.GREEN : PolyUI.AMBER);
        }
    }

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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, PolyUI.AMBER);
        g.text(this.font, "Resource Packs", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        int pc = LitePackPinManager.getPinnedCount();
        if (pc > 0) {
            String pt = "★ " + pc + " (" + LitePackPinManager.getUsageLabel() + ")";
            int px = this.panelX + 22 + this.font.width("Resource Packs") + 8;
            if (px + this.font.width(pt) + 14 < this.btnModPacks.x - 4) {
                PolyUI.drawPill(g, this.font, px, this.headerY + 11, 16, pt, PolyUI.AMBER, PolyUI.withAlpha(PolyUI.AMBER, 0x22), PolyUI.withAlpha(PolyUI.AMBER, 0x6A));
            }
        }
        this.btnModPacks.draw(g, this.font, mx, my, !this.creatingFolder, dt);
        g.centeredText(this.font, this.showModPacks ? "Mods: ON" : "Mods: OFF", this.btnModPacks.x + this.btnModPacks.w / 2, this.btnModPacks.y + 7, this.showModPacks ? PolyUI.SKY : PolyUI.TEXT_MUTED);
        this.btnGetPacks.draw(g, this.font, mx, my, !this.creatingFolder, dt);
        this.btnNewFolder.draw(g, this.font, mx, my, !this.creatingFolder, dt);
        this.btnVanilla.draw(g, this.font, mx, my, !this.creatingFolder, dt);

        boolean sf = this.searchBox != null && this.searchBox.isFocused();
        PolyUI.drawCard(g, this.panelX, this.searchY, this.panelW, 22, 6, PolyUI.INPUT_BG, sf ? PolyUI.AMBER : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.panelX + 7, this.searchY + 7, sf ? PolyUI.AMBER : PolyUI.TEXT_DIM);

        String crumb = this.currentFolder.isEmpty() ? "Root" : "Root / " + this.currentFolder.replace("/", " / ");
        g.text(this.font, this.font.plainSubstrByWidth(crumb, this.panelW / 2), this.panelX + 4, this.crumbY + 4, PolyUI.AMBER, false);
        if (!this.statusMsg.isEmpty()) g.text(this.font, this.font.plainSubstrByWidth(this.statusMsg, this.panelW / 2 - 8), this.panelX + this.panelW - this.font.width(this.statusMsg) - 4, this.crumbY + 4, PolyUI.TEXT_DIM, false);

        renderPane(g, this.leftX, this.leftW, "Available (" + this.availItems.size() + ")", this.leftScroll, this.leftMax, this.availItems.size(), mx, my, true);
        renderPane(g, this.rightX, this.rightW, "Selected (" + this.visibleSelectedIdx.size() + ")", this.rightScroll, this.rightMax, this.visibleSelectedIdx.size(), mx, my, false);

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        this.btnCancel.draw(g, this.font, mx, my, !this.creatingFolder, dt);
        this.btnApply.draw(g, this.font, mx, my, !this.creatingFolder, dt);
        super.extractRenderState(g, mx, my, d);

        if (this.creatingFolder) {
            g.fill(0, 0, this.width, this.height, 0xA805070C);
            PolyUI.drawCard(g, this.modalX, this.modalY, this.modalW, this.modalH, 8, PolyUI.SURFACE, PolyUI.AMBER, PolyUI.SHEEN, true);
            g.centeredText(this.font, "New Subfolder", this.modalX + this.modalW / 2, this.modalY + 14, PolyUI.TEXT_PRIMARY);
            PolyUI.drawCard(g, this.modalX + 14, this.modalY + 32, this.modalW - 28, 22, 6, PolyUI.INPUT_BG, PolyUI.AMBER, 0, false);
            if (this.folderBox != null) this.folderBox.extractRenderState(g, mx, my, d);
            this.btnModalCancel.draw(g, this.font, mx, my, true, dt);
            this.btnModalCreate.draw(g, this.font, mx, my, true, dt);
        }
    }

    private void renderPane(GuiGraphicsExtractor g, int x, int w, String title, double scroll, double maxS, int total, int mx, int my, boolean isLeft) {
        PolyUI.drawCard(g, x, this.bodyY, w, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        g.text(this.font, title, x + 9, this.bodyY + 6, PolyUI.TEXT_MUTED, true);
        int top = this.bodyY + 19, bot = this.bodyY + this.bodyH - 4, cw = w - (maxS > 0 ? 16 : 12);
        g.enableScissor(x + 2, top, x + w - 2, bot);
        int first = Math.max(0, (int) (scroll / STEP));
        for (int i = first; i < total; i++) {
            int ry = top + i * STEP - (int) scroll;
            if (ry > bot) break;
            if (ry + ROW_H < top) continue;
            boolean hov = !this.creatingFolder && my >= top && my < bot && hit(mx, my, x + 6, ry, cw, ROW_H);
            if (isLeft) {
                AvailItem it = this.availItems.get(i);
                int bd = it.isFolder ? PolyUI.withAlpha(PolyUI.AMBER, hov ? 0xC0 : 0x60) : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER);
                PolyUI.drawCard(g, x + 6, ry, cw, ROW_H, 5, hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, bd, PolyUI.SHEEN, false);
                if (it.isFolder) {
                    drawFolderIcon(g, x + 12, ry + 7, PolyUI.AMBER);
                    g.text(this.font, this.font.plainSubstrByWidth(it.folderLabel, cw - 56), x + 31, ry + 8, PolyUI.TEXT_PRIMARY, true);
                    if (it.count >= 0) {
                        String ct = it.count + "";
                        PolyUI.drawPill(g, this.font, x + 6 + cw - this.font.width(ct) - 18, ry + 5, 14, ct, PolyUI.AMBER, PolyUI.withAlpha(PolyUI.AMBER, 0x20), PolyUI.withAlpha(PolyUI.AMBER, 0x60));
                    }
                } else {
                    PackMeta m = it.meta;
                    drawPackThumb(g, m, x + 9, ry + 2);
                    g.text(this.font, this.font.plainSubstrByWidth(m.title, cw - 58), x + 33, ry + 3, PolyUI.TEXT_PRIMARY, true);
                    String sub = (!this.query.isEmpty() && !m.folder.isEmpty() ? "[" + m.folder + "] " : "") + m.desc;
                    g.text(this.font, this.font.plainSubstrByWidth(sub, cw - 58), x + 33, ry + 13, m.compat ? PolyUI.TEXT_DIM : PolyUI.AMBER, false);
                    boolean pinned = LitePackPinManager.isPinned(m.id);
                    g.centeredText(this.font, pinned ? "★" : "☆", x + cw - 17, ry + 8, pinned ? PolyUI.AMBER : PolyUI.TEXT_DIM);
                    g.centeredText(this.font, "+", x + cw - 4, ry + 8, hov ? PolyUI.GREEN : PolyUI.TEXT_MUTED);
                }
            } else {
                PackMeta m = this.packIndex.get(this.selectedIds.get(this.visibleSelectedIdx.get(i)));
                if (m == null) continue;
                PolyUI.drawCard(g, x + 6, ry, cw, ROW_H, 5, hov ? PolyUI.CARD_HOVER : PolyUI.CARD_SELECTED, hov ? PolyUI.ACCENT : PolyUI.withAlpha(PolyUI.ACCENT, 0x70), PolyUI.SHEEN, false);
                drawPackThumb(g, m, x + 9, ry + 2);
                int maxTw = cw - (m.locked ? 34 : 68);
                g.text(this.font, this.font.plainSubstrByWidth(m.title, maxTw), x + 33, ry + 3, PolyUI.TEXT_PRIMARY, true);
                g.text(this.font, this.font.plainSubstrByWidth(m.folder.isEmpty() ? m.desc : "[" + m.folder + "] " + m.desc, maxTw), x + 33, ry + 13, PolyUI.TEXT_MUTED, false);
                if (!m.locked) {
                    int ax = x + 6 + cw - 36;
                    PolyUI.drawChevronUp(g, ax + 6, ry + 6, i > 0 ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_DIM);
                    PolyUI.drawChevronDown(g, ax + 6, ry + 15, i < total - 1 ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_DIM);
                    g.centeredText(this.font, "×", ax + 24, ry + 8, PolyUI.DANGER);
                }
            }
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, x + w - 6, top, bot, scroll, maxS, total * STEP);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (this.creatingFolder) {
            if (this.folderBox != null && this.folderBox.mouseClicked(e, dbl)) return true;
            if (e.button() == 0 && this.btnModalCancel.hit(mx, my)) { setModal(false); return true; }
            if (e.button() == 0 && this.btnModalCreate.hit(mx, my)) { createFolder(); return true; }
            return true;
        }
        if (super.mouseClicked(e, dbl)) return true;
        if (this.searchBox != null && !hit(mx, my, this.panelX, this.searchY, this.panelW, 22)) this.searchBox.setFocused(false);
        if (e.button() != 0) return false;
        if (this.btnCancel.hit(mx, my)) { onClose(); return true; }
        if (this.btnApply.hit(mx, my)) { applyAndClose(); return true; }
        if (this.btnModPacks.hit(mx, my)) { this.showModPacks = !this.showModPacks; this.leftScroll = 0; if (this.showModPacks) reloadPacks(); else rebuildAvailable(); return true; }
        if (this.btnGetPacks.hit(mx, my)) { Path dest = this.currentFolder.isEmpty() ? this.rootDir : this.rootDir.resolve(this.currentFolder); this.minecraft.gui.setScreen(new LitePackBrowserScreen(this, dest, this.currentFolder)); return true; }
        if (this.btnNewFolder.hit(mx, my)) { setModal(true); return true; }
        if (this.btnVanilla.hit(mx, my)) { this.minecraft.gui.setScreen(new PackSelectionScreen(this.repo, r -> { this.options.updateResourcePacks(r); this.minecraft.gui.setScreen(this); }, this.rootDir, Component.translatable("resourcePack.title"))); return true; }
        if (hit(mx, my, this.panelX, this.crumbY, this.panelW / 2, 18) && !this.currentFolder.isEmpty()) {
            int slash = this.currentFolder.lastIndexOf('/');
            this.currentFolder = slash < 0 ? "" : this.currentFolder.substring(0, slash);
            this.leftScroll = 0; rebuildAvailable(); return true;
        }
        int top = this.bodyY + 19, bot = this.bodyY + this.bodyH - 4;
        if (my >= top && my < bot && mx >= this.leftX + 6 && mx < this.leftX + this.leftW - 6) {
            int idx = (int) ((my - top + this.leftScroll) / STEP);
            if (idx >= 0 && idx < this.availItems.size()) {
                AvailItem it = this.availItems.get(idx);
                if (it.isFolder) {
                    if (it.folderLabel.equals("..")) { int s = this.currentFolder.lastIndexOf('/'); this.currentFolder = s < 0 ? "" : this.currentFolder.substring(0, s); }
                    else this.currentFolder = this.currentFolder.isEmpty() ? it.folderLabel : this.currentFolder + "/" + it.folderLabel;
                    this.leftScroll = 0; rebuildAvailable();
                } else {
                    int lcW = this.leftW - (this.leftMax > 0 ? 16 : 12);
                    if (mx >= this.leftX + lcW - 24 && mx < this.leftX + lcW - 10) {
                        boolean now = LitePackPinManager.togglePin(it.meta.id, resolvePackPath(it.meta));
                        this.statusMsg = (now ? "Pinned & preloaded: " : "Unpinned: ") + it.meta.title;
                        rebuildAvailable();
                        return true;
                    }
                    this.selectedIds.add(0, it.meta.id); rebuildAvailable();
                }
                return true;
            }
        }
        if (my >= top && my < bot && mx >= this.rightX + 6 && mx < this.rightX + this.rightW - 6) {
            int visIdx = (int) ((my - top + this.rightScroll) / STEP);
            if (visIdx >= 0 && visIdx < this.visibleSelectedIdx.size()) {
                int realIdx = this.visibleSelectedIdx.get(visIdx);
                PackMeta m = this.packIndex.get(this.selectedIds.get(realIdx));
                if (m != null && !m.locked) {
                    int cw = this.rightW - (this.rightMax > 0 ? 16 : 12);
                    int ax = this.rightX + 6 + cw - 36;
                    if (mx >= ax + 16) { this.selectedIds.remove(realIdx); rebuildAvailable(); return true; }
                    int ly = (int) ((my - top + this.rightScroll) % STEP);
                    if (mx >= ax && ly < 12 && visIdx > 0) {
                        int prevReal = this.visibleSelectedIdx.get(visIdx - 1);
                        String tmp = this.selectedIds.get(realIdx); this.selectedIds.set(realIdx, this.selectedIds.get(prevReal)); this.selectedIds.set(prevReal, tmp);
                        return true;
                    }
                    if (mx >= ax && ly >= 12 && visIdx < this.visibleSelectedIdx.size() - 1) {
                        int nextReal = this.visibleSelectedIdx.get(visIdx + 1);
                        String tmp = this.selectedIds.get(realIdx); this.selectedIds.set(realIdx, this.selectedIds.get(nextReal)); this.selectedIds.set(nextReal, tmp);
                        return true;
                    }
                }
                return true;
            }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.creatingFolder) return true;
        if (my >= this.bodyY && my < this.bodyY + this.bodyH) {
            if (mx < this.rightX) { this.leftScroll = Math.max(0.0, Math.min(this.leftMax, this.leftScroll - sy * 24.0)); return true; }
            this.rightScroll = Math.max(0.0, Math.min(this.rightMax, this.rightScroll - sy * 24.0)); return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (this.creatingFolder) {
            if (e.key() == GLFW.GLFW_KEY_ESCAPE) { setModal(false); return true; }
            if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) { createFolder(); return true; }
            return super.keyPressed(e);
        }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override public void removed() { releaseIcons(); }
    @Override public void onClose() { releaseIcons(); this.minecraft.gui.setScreen(this.parent); }
    private record PackMeta(String id, String title, String desc, String folder, String hay, boolean compat, boolean locked, boolean modPack) {}
    private record AvailItem(boolean isFolder, String folderLabel, PackMeta meta, int count) {}
}
