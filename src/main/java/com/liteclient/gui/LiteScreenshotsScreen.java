package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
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
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

public class LiteScreenshotsScreen extends Screen {
    private static final int HEADER_H = 36, FOLDER_BAR_H = 22, GAP = 8;
    private static final AtomicInteger TEX_SEQ = new AtomicInteger(0);

    private final Screen parent;
    private final Path rootDir;
    private final List<String> folders = new ArrayList<>();
    private final List<ShotEntry> shots = new ArrayList<>();
    private String currentFolder = "", status = "";
    private double scroll = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;

    private int cols = 2, cardW = 180, thumbH = 101, cardH = 132;
    private int panelX, panelW, headerY, folderY, gridTop, gridBot;
    private int modalMode = 0; // 0=none, 1=newFolder, 2=deleteShot, 3=moveShot, 4=lightbox
    private int activeIdx = -1;
    private Identifier fullTex = null;
    private int fullTexW = 1, fullTexH = 1, fullLoadToken = 0;
    private EditBox folderBox;

    private final PolyUI.Btn btnNewFolder = new PolyUI.Btn("+ Folder", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnOpenDir = new PolyUI.Btn("Open", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnMOk = new PolyUI.Btn("OK", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnMCancel = new PolyUI.Btn("Cancel", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLPrev = new PolyUI.Btn("<", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLNext = new PolyUI.Btn(">", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLCopy = new PolyUI.Btn("Copy", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLMove = new PolyUI.Btn("Move", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLDel = new PolyUI.Btn("Delete", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnLClose = new PolyUI.Btn("Close", PolyUI.Btn.PRIMARY);

    public LiteScreenshotsScreen(Screen parent) {
        super(Component.literal("Screenshot Gallery"));
        this.parent = parent;
        this.rootDir = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
    }

    @Override
    protected void init() {
        int padX = Math.max(10, Math.min(22, this.width / 30));
        this.panelW = Math.min(620, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 8; this.folderY = this.headerY + HEADER_H + 5;
        this.gridTop = this.folderY + FOLDER_BAR_H + 6; this.gridBot = this.height - 8;

        setRect(this.btnBack, this.panelX + this.panelW - 56, this.headerY + 7, 48, 22);
        setRect(this.btnOpenDir, this.btnBack.x - 50, this.headerY + 7, 44, 22);
        setRect(this.btnNewFolder, this.btnOpenDir.x - 66, this.headerY + 7, 60, 22);

        this.cols = this.panelW >= 460 ? 3 : 2;
        int usableW = this.panelW - 10 - (this.cols - 1) * GAP;
        this.cardW = Math.max(120, usableW / this.cols);
        this.thumbH = Math.max(68, (this.cardW * 9) / 16);
        this.cardH = this.thumbH + 34;

        int mw = Math.min(280, this.panelW - 20), mx = (this.width - mw) / 2, my = (this.height - 96) / 2;
        this.folderBox = new EditBox(this.font, mx + 18, my + 38, mw - 36, 12, Component.literal("Folder name"));
        this.folderBox.setBordered(false); this.folderBox.setMaxLength(28);
        this.folderBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.folderBox.setHint(Component.literal("Folder name (e.g. Builds)"));
        this.folderBox.setVisible(this.modalMode == 1);
        this.addRenderableWidget(this.folderBox);

        if (this.shots.isEmpty() && this.folders.isEmpty()) reloadAll();
        else recalcScroll();
    }

    private Path activeDir() { return this.currentFolder.isEmpty() ? this.rootDir : this.rootDir.resolve(this.currentFolder); }

    private void reloadAll() {
        releaseThumbs();
        this.folders.clear(); this.shots.clear();
        try {
            Files.createDirectories(this.rootDir);
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(this.rootDir)) {
                for (Path p : ds) {
                    String fn = p.getFileName() == null ? "" : p.getFileName().toString();
                    if (fn.isEmpty() || fn.startsWith(".")) continue;
                    if (Files.isDirectory(p) && !Files.isSymbolicLink(p)) this.folders.add(fn);
                }
            }
            this.folders.sort(String.CASE_INSENSITIVE_ORDER);
            Path dir = activeDir();
            if (Files.isDirectory(dir)) {
                List<Path> pngs = new ArrayList<>();
                try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
                    for (Path p : ds) {
                        if (Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")) pngs.add(p);
                    }
                }
                pngs.sort(Comparator.comparingLong((Path p) -> {
                    try { return Files.getLastModifiedTime(p).toMillis(); } catch (Exception e) { return 0L; }
                }).reversed());
                for (Path p : pngs) {
                    long sz = 0L; try { sz = Files.size(p); } catch (Exception ignored) {}
                    String szTxt = sz >= 1024 * 1024 ? String.format(Locale.ROOT, "%.1f MB", sz / 1048576.0) : (sz / 1024) + " KB";
                    ShotEntry se = new ShotEntry(p, p.getFileName().toString(), szTxt);
                    this.shots.add(se);
                }
            }
        } catch (Throwable t) { this.status = "Error reading screenshots"; }
        this.scroll = 0.0; recalcScroll();
    }

    private void recalcScroll() {
        int rows = (this.shots.size() + this.cols - 1) / this.cols;
        int ch = rows == 0 ? 0 : rows * (this.cardH + GAP) - GAP;
        this.maxScroll = Math.max(0.0, ch - Math.max(0, this.gridBot - this.gridTop));
        this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll));
    }

    private void ensureThumb(ShotEntry se) {
        if (se.loading || se.failed || se.tex != null) return;
        se.loading = true;
        CompletableFuture.runAsync(() -> {
            NativeImage small = null;
            try (InputStream in = Files.newInputStream(se.path); NativeImage raw = NativeImage.read(in)) {
                int sw = raw.getWidth(), sh = raw.getHeight();
                se.dims = sw + "x" + sh;
                small = downsample(raw, 320);
                final NativeImage fin = small; final int fw = fin.getWidth(), fh = fin.getHeight();
                small = null;
                if (this.minecraft != null) this.minecraft.execute(() -> {
                    if (this.minecraft == null || !this.shots.contains(se)) { fin.close(); return; }
                    Identifier id = Identifier.fromNamespaceAndPath("liteclient", "shot_t_" + TEX_SEQ.incrementAndGet());
                    this.minecraft.getTextureManager().register(id, new DynamicTexture(() -> id.toString(), fin));
                    se.tex = id; se.tw = fw; se.th = fh; se.loading = false;
                });
            } catch (Throwable t) { se.failed = true; se.loading = false; }
            finally { if (small != null) small.close(); }
        });
    }

    private void openLightbox(int idx) {
        if (idx < 0 || idx >= this.shots.size()) return;
        this.activeIdx = idx; this.modalMode = 4; releaseFull();
        final int token = ++this.fullLoadToken;
        ShotEntry se = this.shots.get(idx);
        CompletableFuture.runAsync(() -> {
            NativeImage big = null;
            try (InputStream in = Files.newInputStream(se.path); NativeImage raw = NativeImage.read(in)) {
                se.dims = raw.getWidth() + "x" + raw.getHeight();
                big = downsample(raw, 1280);
                final NativeImage fin = big; final int fw = fin.getWidth(), fh = fin.getHeight();
                big = null;
                if (this.minecraft != null) this.minecraft.execute(() -> {
                    if (this.fullLoadToken != token || this.modalMode != 4) { fin.close(); return; }
                    releaseFull();
                    Identifier id = Identifier.fromNamespaceAndPath("liteclient", "shot_f_" + TEX_SEQ.incrementAndGet());
                    this.minecraft.getTextureManager().register(id, new DynamicTexture(() -> id.toString(), fin));
                    this.fullTex = id; this.fullTexW = fw; this.fullTexH = fh;
                });
            } catch (Throwable ignored) {}
            finally { if (big != null) big.close(); }
        });
    }

    private static NativeImage downsample(NativeImage src, int maxW) {
        int sw = src.getWidth(), sh = src.getHeight();
        int dw = sw > maxW ? maxW : sw, dh = Math.max(1, (int) Math.round((double) sh * dw / Math.max(1, sw)));
        NativeImage dst = new NativeImage(dw, dh, false);
        for (int y = 0; y < dh; y++) {
            int sy = Math.min(sh - 1, (int) (((long) y * sh) / dh));
            for (int x = 0; x < dw; x++) dst.setPixel(x, y, src.getPixel(Math.min(sw - 1, (int) (((long) x * sw) / dw)), sy));
        }
        return dst;
    }

    private void releaseThumbs() {
        if (this.minecraft == null) return;
        for (ShotEntry s : this.shots) if (s.tex != null) { this.minecraft.getTextureManager().release(s.tex); s.tex = null; }
    }
    private void releaseFull() {
        if (this.fullTex != null && this.minecraft != null) this.minecraft.getTextureManager().release(this.fullTex);
        this.fullTex = null;
    }
    private void createFolder() {
        String clean = (this.folderBox != null ? this.folderBox.getValue() : "").replaceAll("[\\\\/:*?\"<>|]", "").replace("..", "").trim();
        if (!clean.isEmpty()) { try { Files.createDirectories(this.rootDir.resolve(clean)); this.currentFolder = clean; this.status = "Created " + clean; } catch (Throwable t) { this.status = "Failed"; } }
        setModal(0); reloadAll();
    }
    private void deleteShot(int idx) {
        if (idx >= 0 && idx < this.shots.size()) {
            try { Files.deleteIfExists(this.shots.get(idx).path); this.status = "Deleted " + this.shots.get(idx).name; } catch (Throwable t) { this.status = "Delete failed"; }
        }
        releaseFull(); setModal(0); reloadAll();
    }
    private void moveShot(int idx, String destFolder) {
        if (idx >= 0 && idx < this.shots.size()) {
            ShotEntry se = this.shots.get(idx);
            Path dir = destFolder.isEmpty() ? this.rootDir : this.rootDir.resolve(destFolder);
            try { Files.createDirectories(dir); Files.move(se.path, dir.resolve(se.name), StandardCopyOption.REPLACE_EXISTING); this.status = "Moved to " + (destFolder.isEmpty() ? "Root" : destFolder); }
            catch (Throwable t) { this.status = "Move failed"; }
        }
        releaseFull(); setModal(0); reloadAll();
    }
    private void copyShotToClipboard(int idx) {
        if (idx < 0 || idx >= this.shots.size()) return;
        Path file = this.shots.get(idx).path.toAbsolutePath();
        this.status = "Copying...";
        CompletableFuture.runAsync(() -> {
            boolean ok = false;
            String pStr = file.toString();
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            try {
                if (os.contains("win")) {
                    String ps = "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; [System.Windows.Forms.Clipboard]::SetImage([System.Drawing.Image]::FromFile('" + pStr.replace("'", "''") + "'))";
                    ok = new ProcessBuilder("powershell.exe", "-NoProfile", "-STA", "-Command", ps).start().waitFor() == 0;
                } else if (os.contains("mac")) {
                    ok = new ProcessBuilder("osascript", "-e", "set the clipboard to (read (POSIX file \"" + pStr.replace("\"", "\\\"") + "\") as «class PNGf»)").start().waitFor() == 0;
                } else {
                    if (new ProcessBuilder("which", "wl-copy").start().waitFor() == 0) {
                        Process p = new ProcessBuilder("wl-copy", "--type", "image/png").redirectInput(file.toFile()).start();
                        ok = p.waitFor() == 0;
                    } else if (new ProcessBuilder("which", "xclip").start().waitFor() == 0) {
                        ok = new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-i", pStr).start().waitFor() == 0;
                    }
                }
            } catch (Throwable ignored) {}
            final boolean imgOk = ok;
            if (this.minecraft != null) this.minecraft.execute(() -> {
                if (imgOk) { this.status = "Copied image!"; }
                else { this.minecraft.keyboardHandler.setClipboard(pStr); this.status = "Copied path (need xclip/wl-copy)"; }
            });
        });
    }

    private void openFolderOS() {
        try {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT), p = activeDir().toAbsolutePath().toString();
            if (os.contains("win")) new ProcessBuilder("explorer", p).start();
            else if (os.contains("mac")) new ProcessBuilder("open", p).start();
            else new ProcessBuilder("xdg-open", p).start();
        } catch (Throwable ignored) {}
    }
    private void setModal(int mode) {
        this.modalMode = mode;
        if (this.folderBox != null) { this.folderBox.setVisible(mode == 1); this.folderBox.setFocused(mode == 1); if (mode == 1) this.folderBox.setValue(""); }
        if (mode != 4) releaseFull();
    }
    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 15, PolyUI.ACCENT);
        g.text(this.font, "Screenshots", this.panelX + 22, this.headerY + 14, PolyUI.TEXT_PRIMARY, true);
        int px = this.panelX + 22 + this.font.width("Screenshots") + 6;
        if (px + 28 < this.btnNewFolder.x - 4) PolyUI.drawPill(g, this.font, px, this.headerY + 10, 16, String.valueOf(this.shots.size()), PolyUI.ACCENT_HOVER, PolyUI.ACCENT_SOFT, PolyUI.withAlpha(PolyUI.ACCENT, 0x60));
        this.btnNewFolder.draw(g, this.font, mx, my, this.modalMode == 0, dt);
        this.btnOpenDir.draw(g, this.font, mx, my, this.modalMode == 0, dt);
        this.btnBack.draw(g, this.font, mx, my, this.modalMode == 0, dt);

        // Folder bar (Root + subfolders)
        int fx = this.panelX;
        drawFolderChip(g, fx, this.folderY, "Root", this.currentFolder.isEmpty(), mx, my);
        fx += this.font.width("Root") + 18;
        for (String fn : this.folders) {
            int fw = this.font.width(fn) + 14;
            if (fx + fw > this.panelX + this.panelW - 4) break;
            drawFolderChip(g, fx, this.folderY, fn, fn.equals(this.currentFolder), mx, my);
            fx += fw + 4;
        }
        if (!this.status.isEmpty() && fx + this.font.width(this.status) < this.panelX + this.panelW) {
            g.text(this.font, this.status, this.panelX + this.panelW - this.font.width(this.status) - 4, this.folderY + 6, PolyUI.TEXT_DIM, false);
        }

        // Thumbnail grid
        int so = (int) this.scroll;
        g.enableScissor(this.panelX - 2, this.gridTop - 2, this.panelX + this.panelW + 2, this.gridBot + 2);
        if (this.shots.isEmpty()) {
            g.centeredText(this.font, "No screenshots in this folder — press F2 or F9 in-game!", this.width / 2, this.gridTop + Math.max(16, (this.gridBot - this.gridTop) / 2 - 4), PolyUI.TEXT_MUTED);
        } else {
            for (int i = 0; i < this.shots.size(); i++) {
                int r = i / this.cols, c = i % this.cols;
                int cx = this.panelX + c * (this.cardW + GAP), cy = this.gridTop + r * (this.cardH + GAP) - so;
                if (cy > this.gridBot) break;
                if (cy + this.cardH < this.gridTop) continue;
                ShotEntry se = this.shots.get(i);
                ensureThumb(se);
                boolean hov = this.modalMode == 0 && my >= this.gridTop && my < this.gridBot && hit(mx, my, cx, cy, this.cardW, this.cardH);
                PolyUI.drawCard(g, cx, cy, this.cardW, this.cardH, 6, hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, hov ? PolyUI.ACCENT : PolyUI.BORDER, PolyUI.SHEEN, false);

                int ix = cx + 4, iy = cy + 4, iw = this.cardW - 8, ih = this.thumbH - 2;
                PolyUI.roundedFill(g, ix, iy, iw, ih, 4, PolyUI.INPUT_BG);
                if (se.tex != null) drawFit(g, se.tex, se.tw, se.th, ix, iy, iw, ih);
                else g.centeredText(this.font, se.failed ? "Error" : "Loading...", ix + iw / 2, iy + ih / 2 - 4, PolyUI.TEXT_DIM);

                int by = cy + this.thumbH + 6;
                int delX = cx + this.cardW - 30, mvX = delX - 34;
                g.text(this.font, this.font.plainSubstrByWidth(se.name, Math.max(24, mvX - cx - 8)), cx + 6, by, PolyUI.TEXT_PRIMARY, false);
                g.text(this.font, se.dims.isEmpty() ? se.sizeText : se.dims + " • " + se.sizeText, cx + 6, by + 11, PolyUI.TEXT_DIM, false);

                boolean mH = hov && hit(mx, my, mvX, by + 1, 30, 18), dH = hov && hit(mx, my, delX, by + 1, 26, 18);
                PolyUI.drawCard(g, mvX, by + 1, 30, 18, 4, mH ? PolyUI.ACCENT_SOFT : PolyUI.INPUT_BG, mH ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
                g.centeredText(this.font, "Move", mvX + 15, by + 6, mH ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
                PolyUI.drawCard(g, delX, by + 1, 26, 18, 4, dH ? PolyUI.DANGER : PolyUI.DANGER_BG, dH ? PolyUI.DANGER : PolyUI.DANGER_BORDER, 0, false);
                g.centeredText(this.font, "Del", delX + 13, by + 6, dH ? PolyUI.TEXT_PRIMARY : 0xFFF3A1AA);
            }
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 4, this.gridTop, this.gridBot, this.scroll, this.maxScroll, ((this.shots.size() + this.cols - 1) / this.cols) * (this.cardH + GAP));

        super.extractRenderState(g, mx, my, d);
        if (this.modalMode == 1) renderNewFolderModal(g, mx, my, dt);
        else if (this.modalMode == 2) renderDeleteModal(g, mx, my, dt);
        else if (this.modalMode == 3) renderMoveModal(g, mx, my);
        else if (this.modalMode == 4) renderLightbox(g, mx, my, dt);
    }

    private void drawFolderChip(GuiGraphicsExtractor g, int x, int y, String lbl, boolean act, int mx, int my) {
        int fw = this.font.width(lbl) + 14;
        boolean hov = this.modalMode == 0 && hit(mx, my, x, y, fw, FOLDER_BAR_H - 2);
        PolyUI.drawCard(g, x, y, fw, FOLDER_BAR_H - 2, 5, act ? PolyUI.withAlpha(PolyUI.AMBER, 0x2A) : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), act ? PolyUI.AMBER : PolyUI.BORDER, 0, false);
        g.centeredText(this.font, lbl, x + fw / 2, y + 6, act ? PolyUI.AMBER : PolyUI.TEXT_MUTED);
    }

    private void drawFit(GuiGraphicsExtractor g, Identifier tex, int tw, int th, int x, int y, int bw, int bh) {
        double sc = Math.min((double) bw / Math.max(1, tw), (double) bh / Math.max(1, th));
        int dw = Math.max(1, (int) Math.round(tw * sc)), dh = Math.max(1, (int) Math.round(th * sc));
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x + (bw - dw) / 2, y + (bh - dh) / 2, 0f, 0f, dw, dh, dw, dh);
    }

    private void renderNewFolderModal(GuiGraphicsExtractor g, int mx, int my, float dt) {
        int mw = Math.min(280, this.panelW - 20), mh = 96, x = (this.width - mw) / 2, y = (this.height - mh) / 2, bw = (mw - 34) / 2;
        g.fill(0, 0, this.width, this.height, 0xA805070C);
        PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.AMBER, PolyUI.SHEEN, true);
        g.centeredText(this.font, "New Screenshot Folder", x + mw / 2, y + 14, PolyUI.TEXT_PRIMARY);
        PolyUI.drawCard(g, x + 14, y + 32, mw - 28, 22, 6, PolyUI.INPUT_BG, PolyUI.AMBER, 0, false);
        if (this.folderBox != null) this.folderBox.extractRenderState(g, mx, my, dt);
        setRect(this.btnMCancel, x + 14, y + 64, bw, 22); setRect(this.btnMOk, x + 20 + bw, y + 64, bw, 22);
        this.btnMCancel.draw(g, this.font, mx, my, true, dt); this.btnMOk.draw(g, this.font, mx, my, true, dt);
    }

    private void renderDeleteModal(GuiGraphicsExtractor g, int mx, int my, float dt) {
        if (this.activeIdx < 0 || this.activeIdx >= this.shots.size()) { setModal(0); return; }
        int mw = 280, mh = 104, x = (this.width - mw) / 2, y = (this.height - mh) / 2, bw = (mw - 34) / 2;
        g.fill(0, 0, this.width, this.height, 0xAA05070C);
        PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.DANGER, PolyUI.SHEEN, true);
        g.centeredText(this.font, "Delete Screenshot?", x + mw / 2, y + 14, PolyUI.TEXT_PRIMARY);
        g.centeredText(this.font, this.font.plainSubstrByWidth(this.shots.get(this.activeIdx).name, mw - 24), x + mw / 2, y + 34, PolyUI.DANGER);
        setRect(this.btnMCancel, x + 14, y + 68, bw, 22); setRect(this.btnMOk, x + 20 + bw, y + 68, bw, 22);
        this.btnMCancel.draw(g, this.font, mx, my, true, dt); this.btnMOk.draw(g, this.font, mx, my, true, dt);
    }

    private void renderMoveModal(GuiGraphicsExtractor g, int mx, int my) {
        int count = this.folders.size() + 1, mw = 240, mh = Math.min(this.height - 40, 38 + count * 22 + 28);
        int x = (this.width - mw) / 2, y = (this.height - mh) / 2;
        g.fill(0, 0, this.width, this.height, 0xAA05070C);
        PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.ACCENT, PolyUI.SHEEN, true);
        g.centeredText(this.font, "Move to Folder", x + mw / 2, y + 12, PolyUI.TEXT_PRIMARY);
        for (int i = 0; i < count; i++) {
            String lbl = i == 0 ? "Root" : this.folders.get(i - 1); int ry = y + 30 + i * 22;
            if (ry + 20 > y + mh - 28) break;
            boolean hov = hit(mx, my, x + 12, ry, mw - 24, 19);
            PolyUI.drawCard(g, x + 12, ry, mw - 24, 19, 5, hov ? PolyUI.ACCENT_SOFT : PolyUI.CARD_BG, hov ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
            g.centeredText(this.font, lbl, x + mw / 2, ry + 6, hov ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
        }
        g.centeredText(this.font, "Click outside or ESC to cancel", x + mw / 2, y + mh - 16, PolyUI.TEXT_DIM);
    }

    private void renderLightbox(GuiGraphicsExtractor g, int mx, int my, float dt) {
        if (this.activeIdx < 0 || this.activeIdx >= this.shots.size()) { setModal(0); return; }
        ShotEntry se = this.shots.get(this.activeIdx);
        g.fill(0, 0, this.width, this.height, 0xE805070C);
        int bx = 14, by = 12, bw = this.width - 28, bh = this.height - 56;
        PolyUI.drawCard(g, bx, by, bw, bh, 8, PolyUI.INPUT_BG, PolyUI.BORDER, 0, false);
        if (this.fullTex != null) drawFit(g, this.fullTex, this.fullTexW, this.fullTexH, bx + 4, by + 4, bw - 8, bh - 8);
        else g.centeredText(this.font, "Loading full preview...", this.width / 2, by + bh / 2 - 4, PolyUI.TEXT_MUTED);

        int fy = this.height - 34;
        setRect(this.btnLPrev, 14, fy, 26, 22); setRect(this.btnLNext, 44, fy, 26, 22);
        setRect(this.btnLClose, this.width - 66, fy, 52, 22);
        setRect(this.btnLDel, this.btnLClose.x - 54, fy, 50, 22);
        setRect(this.btnLMove, this.btnLDel.x - 50, fy, 46, 22);
        setRect(this.btnLCopy, this.btnLMove.x - 48, fy, 44, 22);
        this.btnLPrev.enabled = this.activeIdx > 0; this.btnLNext.enabled = this.activeIdx < this.shots.size() - 1;
        this.btnLPrev.draw(g, this.font, mx, my, true, dt); this.btnLNext.draw(g, this.font, mx, my, true, dt);
        this.btnLCopy.draw(g, this.font, mx, my, true, dt); this.btnLMove.draw(g, this.font, mx, my, true, dt); this.btnLDel.draw(g, this.font, mx, my, true, dt); this.btnLClose.draw(g, this.font, mx, my, true, dt);
        String info = (this.activeIdx + 1) + "/" + this.shots.size() + " • " + se.name + (se.dims.isEmpty() ? "" : " • " + se.dims) + " • " + se.sizeText;
        if (!this.status.isEmpty()) info += " • " + this.status;
        g.text(this.font, this.font.plainSubstrByWidth(info, Math.max(40, this.btnLCopy.x - 86)), 78, fy + 7, PolyUI.TEXT_PRIMARY, false);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (this.modalMode == 1) {
            if (this.folderBox != null && this.folderBox.mouseClicked(e, dbl)) return true;
            if (e.button() == 0 && this.btnMCancel.hit(mx, my)) { setModal(0); return true; }
            if (e.button() == 0 && this.btnMOk.hit(mx, my)) { createFolder(); return true; }
            return true;
        }
        if (this.modalMode == 2) {
            if (e.button() == 0 && this.btnMCancel.hit(mx, my)) { setModal(0); return true; }
            if (e.button() == 0 && this.btnMOk.hit(mx, my)) { deleteShot(this.activeIdx); return true; }
            return true;
        }
        if (this.modalMode == 3) {
            int count = this.folders.size() + 1, mw = 240, mh = Math.min(this.height - 40, 38 + count * 22 + 28);
            int x = (this.width - mw) / 2, y = (this.height - mh) / 2;
            for (int i = 0; i < count; i++) if (hit(mx, my, x + 12, y + 30 + i * 22, mw - 24, 19)) { moveShot(this.activeIdx, i == 0 ? "" : this.folders.get(i - 1)); return true; }
            setModal(0); return true;
        }
        if (this.modalMode == 4) {
            if (this.btnLClose.hit(mx, my)) { setModal(0); return true; }
            if (this.btnLPrev.enabled && this.btnLPrev.hit(mx, my)) { openLightbox(this.activeIdx - 1); return true; }
            if (this.btnLNext.enabled && this.btnLNext.hit(mx, my)) { openLightbox(this.activeIdx + 1); return true; }
            if (this.btnLCopy.hit(mx, my)) { copyShotToClipboard(this.activeIdx); return true; }
            if (this.btnLMove.hit(mx, my)) { setModal(3); return true; }
            if (this.btnLDel.hit(mx, my)) { setModal(2); return true; }
            return true;
        }
        if (e.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnOpenDir.hit(mx, my)) { openFolderOS(); return true; }
        if (this.btnNewFolder.hit(mx, my)) { setModal(1); return true; }

        int fx = this.panelX, rw = this.font.width("Root") + 14;
        if (hit(mx, my, fx, this.folderY, rw, FOLDER_BAR_H - 2)) { this.currentFolder = ""; reloadAll(); return true; }
        fx += rw + 4;
        for (String fn : this.folders) {
            int fw = this.font.width(fn) + 14;
            if (hit(mx, my, fx, this.folderY, fw, FOLDER_BAR_H - 2)) { this.currentFolder = fn; reloadAll(); return true; }
            fx += fw + 4;
        }
        int so = (int) this.scroll;
        if (my >= this.gridTop && my < this.gridBot) {
            for (int i = 0; i < this.shots.size(); i++) {
                int cx = this.panelX + (i % this.cols) * (this.cardW + GAP), cy = this.gridTop + (i / this.cols) * (this.cardH + GAP) - so;
                if (!hit(mx, my, cx, cy, this.cardW, this.cardH)) continue;
                int by = cy + this.thumbH + 6, delX = cx + this.cardW - 30, mvX = delX - 34;
                if (hit(mx, my, delX, by + 1, 26, 18)) { this.activeIdx = i; setModal(2); return true; }
                if (hit(mx, my, mvX, by + 1, 30, 18)) { this.activeIdx = i; setModal(3); return true; }
                openLightbox(i); return true;
            }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.modalMode == 0 && this.maxScroll > 0.0) { this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll - sy * 36.0)); return true; }
        return super.mouseScrolled(mx, my, sx, sy);
    }
    @Override public boolean charTyped(CharacterEvent e) { return this.modalMode == 1 ? (this.folderBox != null && this.folderBox.charTyped(e)) : super.charTyped(e); }
    @Override public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (this.modalMode == 1) { if (k == GLFW.GLFW_KEY_ESCAPE) { setModal(0); return true; } if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) { createFolder(); return true; } return this.folderBox != null && this.folderBox.keyPressed(e); }
        if (this.modalMode == 4) { if (k == GLFW.GLFW_KEY_ESCAPE) { setModal(0); return true; } if (k == GLFW.GLFW_KEY_LEFT && this.activeIdx > 0) { openLightbox(this.activeIdx - 1); return true; } if (k == GLFW.GLFW_KEY_RIGHT && this.activeIdx < this.shots.size() - 1) { openLightbox(this.activeIdx + 1); return true; } return true; }
        if (this.modalMode != 0) { if (k == GLFW.GLFW_KEY_ESCAPE) { setModal(0); return true; } return true; }
        if (k == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        return super.keyPressed(e);
    }
    @Override public void removed() { releaseThumbs(); releaseFull(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { releaseThumbs(); releaseFull(); this.minecraft.gui.setScreen(this.parent); }

    private static final class ShotEntry {
        final Path path; final String name, sizeText; String dims = "";
        Identifier tex = null; int tw = 1, th = 1; boolean loading = false, failed = false;
        ShotEntry(Path p, String n, String s) { this.path = p; this.name = n; this.sizeText = s; }
    }
}
