package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.config.ModConfigFiles;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class ModFileConfigScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38, ROW_H = 26, GAP = 4, STEP = ROW_H + GAP;

    private final Screen parent;
    private final String modName;
    private final List<Path> files;
    private final List<RowSlot> visible = new ArrayList<>();
    private List<ModConfigFiles.ConfigEntry> entries = new ArrayList<>();
    private int fileIdx = 0, page = 0, totalPages = 1;
    private String status = "";
    private int statusCol = PolyUI.TEXT_MUTED;
    private long lastFrameNs = 0L;

    private int panelX, panelW, headerY, fileBarY, listTop, listBot, dockY, dockW, dockX, valW;
    private final PolyUI.Btn btnSwitch = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnPrev = new PolyUI.Btn("< Prev", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnNext = new PolyUI.Btn("Next >", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnSave = new PolyUI.Btn("Save", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);

    private record RowSlot(ModConfigFiles.ConfigEntry entry, int y, EditBox box, int valX) {}

    public ModFileConfigScreen(Screen parent, String modName, List<Path> files) {
        super(Component.literal(modName + " Config"));
        this.parent = parent; this.modName = modName; this.files = files;
        loadFile();
    }

    private void loadFile() {
        if (!this.files.isEmpty()) {
            this.entries = ModConfigFiles.readEntries(this.files.get(this.fileIdx));
            this.page = 0;
            this.status = this.files.get(this.fileIdx).getFileName().toString();
            this.statusCol = PolyUI.TEXT_MUTED;
        }
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(30, this.width / 24));
        this.panelW = Math.min(520, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.fileBarY = this.headerY + HEADER_H + 6;
        this.listTop = this.files.size() > 1 ? (this.fileBarY + 26) : (this.headerY + HEADER_H + 10);
        this.dockY = this.height - DOCK_H - 10;
        this.listBot = this.dockY - 8;
        this.dockW = Math.min(this.panelW, 220); this.dockX = (this.width - this.dockW) / 2;
        this.valW = Math.min(156, this.panelW / 3);

        setRect(this.btnSwitch, this.panelX, this.fileBarY, this.panelW, 20);
        int bw = (this.dockW - 26) / 2;
        setRect(this.btnSave, this.dockX + 10, this.dockY + 7, bw, 24);
        setRect(this.btnBack, this.btnSave.x + bw + 6, this.dockY + 7, bw, 24);

        this.visible.clear();
        int perPage = Math.max(3, (this.listBot - 24 - this.listTop) / STEP);
        this.totalPages = Math.max(1, (int) Math.ceil(this.entries.size() / (double) perPage));
        this.page = Math.max(0, Math.min(this.page, this.totalPages - 1));
        int s = this.page * perPage, e = Math.min(this.entries.size(), s + perPage);
        int vx = this.panelX + this.panelW - this.valW - 6;

        for (int i = s; i < e; i++) {
            ModConfigFiles.ConfigEntry entry = this.entries.get(i);
            int y = this.listTop + (i - s) * STEP;
            EditBox box = null;
            if (entry.kind != ModConfigFiles.ValueKind.BOOLEAN) {
                box = new EditBox(this.font, vx + 6, y + 7, Math.max(24, this.valW - 12), 12, Component.literal(entry.key));
                box.setBordered(false); box.setMaxLength(256); box.setTextColor(PolyUI.TEXT_PRIMARY);
                box.setValue(entry.value == null ? "" : entry.value);
                box.setResponder(v -> entry.value = v == null ? "" : v);
                this.addRenderableWidget(box);
            }
            this.visible.add(new RowSlot(entry, y, box, vx));
        }

        int fy = this.listBot - 20;
        setRect(this.btnPrev, this.panelX, fy, 62, 20);
        setRect(this.btnNext, this.panelX + this.panelW - 62, fy, 62, 20);
        this.btnPrev.enabled = this.totalPages > 1 && this.page > 0;
        this.btnNext.enabled = this.totalPages > 1 && this.page < this.totalPages - 1;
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, PolyUI.SKY);
        String title = this.modName + " Config";
        g.text(this.font, title, this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        int stMax = Math.max(40, this.panelW - 36 - this.font.width(title));
        String st = this.font.plainSubstrByWidth(this.status, stMax);
        g.text(this.font, st, this.panelX + this.panelW - this.font.width(st) - 10, this.headerY + 15, this.statusCol, false);

        if (this.files.size() > 1) {
            this.btnSwitch.draw(g, this.font, mx, my, true, dt);
            String fl = "File (" + (this.fileIdx + 1) + "/" + this.files.size() + "): " + this.files.get(this.fileIdx).getFileName() + " [Switch]";
            g.centeredText(this.font, this.font.plainSubstrByWidth(fl, this.panelW - 14), this.panelX + this.panelW / 2, this.fileBarY + 6, PolyUI.SKY);
        }

        for (RowSlot r : this.visible) {
            PolyUI.drawCard(g, this.panelX, r.y(), this.panelW, ROW_H, 6, PolyUI.CARD_BG, PolyUI.BORDER, PolyUI.SHEEN, false);
            g.text(this.font, this.font.plainSubstrByWidth(r.entry().key, Math.max(40, r.valX() - this.panelX - 14)), this.panelX + 8, r.y() + 9, PolyUI.TEXT_PRIMARY, false);
            if (r.entry().kind == ModConfigFiles.ValueKind.BOOLEAN) {
                boolean on = Boolean.parseBoolean(r.entry().value);
                int sx = r.valX() + this.valW - 30, sy = r.y() + 7;
                PolyUI.roundedFill(g, sx, sy, 24, 12, 6, on ? PolyUI.GREEN : PolyUI.INPUT_BG);
                PolyUI.roundedOutline(g, sx, sy, 24, 12, 6, on ? PolyUI.GREEN : PolyUI.BORDER_HOVER);
                PolyUI.roundedFill(g, sx + (on ? 14 : 2), sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
                g.text(this.font, on ? "ON" : "OFF", sx - 24, r.y() + 9, on ? PolyUI.GREEN : PolyUI.TEXT_DIM, false);
            } else {
                PolyUI.drawCard(g, r.valX(), r.y() + 3, this.valW, 20, 5, PolyUI.INPUT_BG, r.box() != null && r.box().isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
            }
        }
        if (this.visible.isEmpty()) g.centeredText(this.font, "No editable keys in this file", this.width / 2, (this.listTop + this.listBot) / 2 - 4, PolyUI.TEXT_DIM);

        if (this.totalPages > 1) {
            this.btnPrev.draw(g, this.font, mx, my, true, dt);
            this.btnNext.draw(g, this.font, mx, my, true, dt);
            g.centeredText(this.font, "Page " + (this.page + 1) + " / " + this.totalPages, this.width / 2, this.listBot - 14, PolyUI.TEXT_MUTED);
        }

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        this.btnSave.draw(g, this.font, mx, my, true, dt);
        this.btnBack.draw(g, this.font, mx, my, true, dt);
        super.extractRenderState(g, mx, my, d);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, dbl)) return true;
        for (RowSlot r : this.visible) if (r.box() != null && !hit(mx, my, r.valX(), r.y() + 3, this.valW, 20)) r.box().setFocused(false);
        if (e.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnSave.hit(mx, my)) {
            boolean ok = !this.files.isEmpty() && ModConfigFiles.writeEntries(this.files.get(this.fileIdx), this.entries);
            this.status = ok ? "Saved!" : "Write failed"; this.statusCol = ok ? PolyUI.GREEN : PolyUI.DANGER;
            return true;
        }
        if (this.files.size() > 1 && this.btnSwitch.hit(mx, my)) { this.fileIdx = (this.fileIdx + 1) % this.files.size(); loadFile(); this.rebuildWidgets(); return true; }
        if (this.btnPrev.enabled && this.btnPrev.hit(mx, my)) { this.page--; this.rebuildWidgets(); return true; }
        if (this.btnNext.enabled && this.btnNext.hit(mx, my)) { this.page++; this.rebuildWidgets(); return true; }
        for (RowSlot r : this.visible) {
            if (r.entry().kind == ModConfigFiles.ValueKind.BOOLEAN && hit(mx, my, this.panelX, r.y(), this.panelW, ROW_H)) {
                r.entry().value = Boolean.toString(!Boolean.parseBoolean(r.entry().value));
                return true;
            }
        }
        return false;
    }

    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { this.minecraft.gui.setScreen(this.parent); }
}
