package com.liteclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LiteSingleplayerScreen extends Screen {
    private static final int TOP_MARGIN = 10;
    private static final int HEADER_H = 38;
    private static final int DOCK_H = 40;
    private static final int BOT_MARGIN = 10;
    private static final int ROW_H = 50;
    private static final int ROW_GAP = 6;
    private static final int STEP = ROW_H + ROW_GAP;
    private static final int BTN_H = 26;

    private final Screen parent;
    private final List<WorldEntry> allWorlds = new ArrayList<>();
    private final List<WorldEntry> filtered = new ArrayList<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);

    private EditBox searchBox;
    private String searchQuery = "";
    private String countLabel = "0";
    private int selectedIndex = -1;
    private double scrollOffset = 0.0;
    private double maxScroll = 0.0;
    private boolean loadStarted = false;
    private boolean loading = true;
    private String statusMessage = "Loading worlds...";

    private long lastClickTime = 0L;
    private int lastClickIndex = -1;
    private long lastFrameNs = 0L;
    private WorldEntry confirmDelete = null;

    private int padX, listLeft, listRight, listTop, listBottom;
    private int headerX, headerY, headerW;
    private int dockX, dockY, dockW;
    private int searchX, searchY, searchW, searchH;

    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnCreate = new PolyUI.Btn("+ New World", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnPlay = new PolyUI.Btn("Play", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnEdit = new PolyUI.Btn("Edit", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDelete = new PolyUI.Btn("Delete", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnRefresh = new PolyUI.Btn("Refresh", PolyUI.Btn.GHOST);
    private final PolyUI.Btn[] footerButtons = {btnBack, btnCreate, btnPlay, btnEdit, btnDelete, btnRefresh};

    private int modalX, modalY, modalW, modalH;
    private final PolyUI.Btn btnModalCancel = new PolyUI.Btn("Cancel", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnModalDelete = new PolyUI.Btn("Delete", PolyUI.Btn.DANGER_STYLE);

    public LiteSingleplayerScreen(Screen parent) {
        super(Component.literal("Singleplayer"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.padX = Math.max(12, Math.min(34, this.width / 24));
        this.headerX = this.padX;
        this.headerY = TOP_MARGIN;
        this.headerW = this.width - this.padX * 2;
        this.listLeft = this.padX;
        this.listRight = this.width - this.padX;
        this.listTop = this.headerY + HEADER_H + 10;
        this.dockY = this.height - DOCK_H - BOT_MARGIN;
        this.listBottom = this.dockY - 10;

        this.searchW = Math.max(115, Math.min(220, this.headerW / 3));
        this.searchH = 24;
        this.searchX = this.headerX + this.headerW - this.searchW - 8;
        this.searchY = this.headerY + (HEADER_H - this.searchH) / 2;

        String prev = this.searchBox != null ? this.searchBox.getValue() : this.searchQuery;
        this.searchBox = new EditBox(
                this.font,
                this.searchX + 20,
                this.searchY + 8,
                Math.max(36, this.searchW - 28),
                12,
                Component.literal("Search worlds")
        );
        this.searchBox.setBordered(false);
        this.searchBox.setMaxLength(64);
        this.searchBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.searchBox.setHint(Component.literal("Search worlds..."));
        this.searchBox.setValue(prev);
        this.searchBox.setResponder(this::onSearchChanged);
        this.addRenderableWidget(this.searchBox);

        layoutFooterButtons();
        layoutModal();
        updateButtonStates();
        recalcScroll();

        if (!this.loadStarted) {
            this.loadStarted = true;
            reloadWorlds();
        }
    }

    private void layoutFooterButtons() {
        int gap = 6;
        int availW = Math.max(160, this.headerW - 16);
        int count = this.footerButtons.length;
        int totalGap = gap * (count - 1);
        int bw = Math.min(104, (availW - totalGap) / count);
        int totalW = bw * count + totalGap;
        this.dockW = Math.min(this.headerW, totalW + 16);
        this.dockX = (this.width - this.dockW) / 2;
        int startX = (this.width - totalW) / 2;
        int by = this.dockY + (DOCK_H - BTN_H) / 2;
        for (int i = 0; i < count; i++) {
            PolyUI.Btn b = this.footerButtons[i];
            b.x = startX + i * (bw + gap); b.y = by; b.w = bw; b.h = BTN_H;
        }
    }

    private void layoutModal() {
        this.modalW = Math.min(310, Math.max(210, this.width - 40));
        this.modalH = 122;
        this.modalX = (this.width - this.modalW) / 2;
        this.modalY = (this.height - this.modalH) / 2;
        int bw = (this.modalW - 38) / 2;
        int by = this.modalY + this.modalH - 36;
        this.btnModalCancel.x = this.modalX + 15; this.btnModalCancel.y = by; this.btnModalCancel.w = bw; this.btnModalCancel.h = 24;
        this.btnModalDelete.x = this.modalX + 23 + bw; this.btnModalDelete.y = by; this.btnModalDelete.w = bw; this.btnModalDelete.h = 24;
    }

    private void onSearchChanged(String value) {
        this.searchQuery = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        applyFilter();
    }

    private void reloadWorlds() {
        this.loading = true;
        this.statusMessage = "Loading worlds...";
        updateButtonStates();
        String prevId = getSelectedId();
        try {
            LevelStorageSource source = this.minecraft.getLevelSource();
            source.loadLevelSummaries(source.findLevelCandidates()).whenComplete((list, err) -> {
                if (this.minecraft == null) return;
                this.minecraft.execute(() -> {
                    this.loading = false;
                    this.allWorlds.clear();
                    if (err != null || list == null) {
                        this.statusMessage = "Failed to load worlds";
                        applyFilter();
                        return;
                    }
                    Collections.sort(list);
                    for (int i = 0; i < list.size(); i++) this.allWorlds.add(buildEntry(list.get(i)));
                    this.statusMessage = this.allWorlds.isEmpty() ? "No worlds yet — click + New World" : "";
                    applyFilter();
                    if (prevId != null) {
                        for (int i = 0; i < this.filtered.size(); i++) {
                            if (this.filtered.get(i).id.equals(prevId)) { this.selectedIndex = i; break; }
                        }
                    }
                    updateButtonStates();
                });
            });
        } catch (Exception e) {
            this.loading = false;
            this.statusMessage = "Unable to read saves folder";
            applyFilter();
        }
    }

    private WorldEntry buildEntry(LevelSummary s) {
        String id = s.getLevelId();
        String name = s.getLevelName();
        if (name == null || name.isEmpty()) name = id;
        String modeTag, glyph;
        int modeColor;
        if (s.isHardcore()) {
            modeTag = "HARDCORE"; glyph = "H"; modeColor = PolyUI.DANGER;
        } else {
            GameType mode = s.getGameMode();
            if (mode == null) { modeTag = "UNKNOWN"; glyph = "?"; modeColor = PolyUI.TEXT_MUTED; }
            else switch (mode) {
                case CREATIVE -> { modeTag = "CREATIVE"; glyph = "C"; modeColor = PolyUI.SKY; }
                case ADVENTURE -> { modeTag = "ADVENTURE"; glyph = "A"; modeColor = PolyUI.AMBER; }
                case SPECTATOR -> { modeTag = "SPECTATOR"; glyph = "P"; modeColor = PolyUI.VIOLET; }
                default -> { modeTag = "SURVIVAL"; glyph = "S"; modeColor = PolyUI.GREEN; }
            }
        }
        long lp = s.getLastPlayed();
        String played = lp > 0L ? this.dateFormat.format(new Date(lp)) : "Never played";
        String ver = s.getWorldVersionName() != null ? s.getWorldVersionName().getString() : "";
        String cmds = s.hasCommands() ? " · Cmds" : "";
        String meta = ver.isEmpty() ? played + cmds : played + " · " + ver + cmds;
        return new WorldEntry(s, id, name, name.toLowerCase(Locale.ROOT), id.toLowerCase(Locale.ROOT), modeTag, glyph, modeColor, meta);
    }

    private void applyFilter() {
        String prevId = getSelectedId();
        this.filtered.clear();
        String q = this.searchQuery;
        for (int i = 0; i < this.allWorlds.size(); i++) {
            WorldEntry e = this.allWorlds.get(i);
            if (q.isEmpty() || e.nameLower.contains(q) || e.idLower.contains(q)) this.filtered.add(e);
        }
        this.countLabel = String.valueOf(this.filtered.size());
        this.selectedIndex = -1;
        if (prevId != null) {
            for (int i = 0; i < this.filtered.size(); i++) {
                if (this.filtered.get(i).id.equals(prevId)) { this.selectedIndex = i; break; }
            }
        }
        if (this.selectedIndex < 0 && !this.filtered.isEmpty()) this.selectedIndex = 0;
        recalcScroll();
        updateButtonStates();
    }

    private void recalcScroll() {
        int viewH = Math.max(0, this.listBottom - this.listTop);
        int contentH = this.filtered.isEmpty() ? 0 : this.filtered.size() * STEP - ROW_GAP;
        this.maxScroll = Math.max(0.0, contentH - viewH);
        if (this.scrollOffset > this.maxScroll) this.scrollOffset = this.maxScroll;
        if (this.scrollOffset < 0.0) this.scrollOffset = 0.0;
    }

    private void updateButtonStates() {
        WorldEntry sel = getSelected();
        boolean hasSel = sel != null;
        this.btnPlay.enabled = hasSel && !sel.summary.isLocked() && !sel.summary.isDisabled();
        this.btnEdit.enabled = hasSel && sel.summary.canEdit();
        this.btnDelete.enabled = hasSel && sel.summary.canDelete();
        this.btnRefresh.enabled = !this.loading;
    }

    private WorldEntry getSelected() {
        if (this.selectedIndex < 0 || this.selectedIndex >= this.filtered.size()) return null;
        return this.filtered.get(this.selectedIndex);
    }

    private String getSelectedId() { WorldEntry sel = getSelected(); return sel != null ? sel.id : null; }

    private void ensureSelectedVisible() {
        if (this.selectedIndex < 0) return;
        int rowTop = this.selectedIndex * STEP, rowBottom = rowTop + ROW_H, viewH = Math.max(1, this.listBottom - this.listTop);
        if (rowTop < this.scrollOffset) this.scrollOffset = rowTop;
        else if (rowBottom > this.scrollOffset + viewH) this.scrollOffset = rowBottom - viewH;
        recalcScroll();
    }

    private void openDeleteModal(WorldEntry target) {
        if (target == null) return;
        this.confirmDelete = target;
        if (this.searchBox != null) this.searchBox.setFocused(false);
    }

    private void playSelected() {
        WorldEntry sel = getSelected();
        if (sel == null || sel.summary.isLocked() || sel.summary.isDisabled()) return;
        com.liteclient.config.LiteConfig lc = com.liteclient.config.LiteConfig.get();
        lc.lastPlayedType = 1; lc.lastPlayedName = sel.name; lc.lastPlayedTarget = sel.id;
        com.liteclient.config.LiteConfig.save();
        this.minecraft.createWorldOpenFlows().openWorld(sel.id, () -> this.minecraft.gui.setScreen(this));
    }

    private void openCreateWorld() { CreateWorldScreen.openFresh(this.minecraft, () -> this.minecraft.gui.setScreen(this)); }

    private void editSelected() {
        WorldEntry sel = getSelected();
        if (sel == null || !sel.summary.canEdit()) return;
        LevelStorageSource.LevelStorageAccess access = null;
        try {
            access = this.minecraft.getLevelSource().createAccess(sel.id);
            final LevelStorageSource.LevelStorageAccess finalAccess = access;
            this.minecraft.gui.setScreen(EditWorldScreen.create(this.minecraft, access, saved -> {
                closeAccessQuietly(finalAccess);
                this.minecraft.gui.setScreen(this);
                reloadWorlds();
            }));
        } catch (IOException e) {
            closeAccessQuietly(access);
            this.statusMessage = "Could not open world editor";
        }
    }

    private void deleteWorldConfirmed(WorldEntry target) {
        if (target == null) return;
        try (LevelStorageSource.LevelStorageAccess access = this.minecraft.getLevelSource().createAccess(target.id)) {
            access.deleteLevel();
        } catch (IOException e) {
            this.statusMessage = "Failed to delete world";
        }
        this.confirmDelete = null;
        reloadWorlds();
    }

    private static void closeAccessQuietly(LevelStorageSource.LevelStorageAccess access) {
        if (access == null) return;
        try { access.close(); } catch (IOException ignored) {}
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1_000_000_000.0f);
        this.lastFrameNs = now;

        PolyUI.drawBackdrop(g, this.width, this.height);

        // Floating rounded header bar
        PolyUI.drawCard(g, this.headerX, this.headerY, this.headerW, HEADER_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, true);
        int dotX = this.headerX + 12, dotY = this.headerY + (HEADER_H - 5) / 2;
        PolyUI.drawGlowDot(g, dotX, dotY, PolyUI.ACCENT);

        String titleStr = "Singleplayer";
        int titleX = dotX + 11;
        g.text(this.font, titleStr, titleX, this.headerY + (HEADER_H - 8) / 2, PolyUI.TEXT_PRIMARY, true);

        int badgeX = titleX + this.font.width(titleStr) + 8;
        if (badgeX + 34 < this.searchX - 8) {
            PolyUI.drawPill(g, this.font, badgeX, this.headerY + (HEADER_H - 16) / 2, 16, this.countLabel, PolyUI.ACCENT_HOVER, PolyUI.ACCENT_SOFT, PolyUI.withAlpha(PolyUI.ACCENT, 0x60));
        }

        // Rounded pill search box
        boolean focused = this.searchBox != null && this.searchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, this.searchH, 6, PolyUI.INPUT_BG, focused ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 8, focused ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM);

        // World cards
        int rightPad = this.maxScroll > 0.0 ? 10 : 0;
        int cardW = Math.max(60, (this.listRight - rightPad) - this.listLeft);
        boolean blockHover = this.confirmDelete != null;

        g.enableScissor(this.listLeft - 2, this.listTop - 2, this.listRight + 2, this.listBottom + 2);
        if (this.filtered.isEmpty()) {
            String empty = this.loading ? "Loading worlds..."
                    : (!this.searchQuery.isEmpty() ? "No worlds match \"" + this.searchQuery + "\""
                    : (this.statusMessage.isEmpty() ? "No worlds yet — click + New World" : this.statusMessage));
            g.centeredText(this.font, empty, this.width / 2, this.listTop + (this.listBottom - this.listTop) / 2 - 4, PolyUI.TEXT_MUTED);
        } else {
            int firstIdx = Math.max(0, (int) (this.scrollOffset / STEP));
            for (int i = firstIdx; i < this.filtered.size(); i++) {
                int ry = this.listTop + i * STEP - (int) this.scrollOffset;
                if (ry > this.listBottom) break;
                if (ry + ROW_H < this.listTop) continue;

                WorldEntry w = this.filtered.get(i);
                boolean selected = i == this.selectedIndex;
                boolean hovered = !blockHover && mouseX >= this.listLeft && mouseX < this.listLeft + cardW
                        && mouseY >= ry && mouseY < ry + ROW_H && mouseY >= this.listTop && mouseY < this.listBottom;

                int bg = selected ? PolyUI.CARD_SELECTED : (hovered ? PolyUI.CARD_HOVER : PolyUI.CARD_BG);
                int border = selected ? PolyUI.ACCENT : (hovered ? PolyUI.BORDER_HOVER : PolyUI.BORDER);
                PolyUI.drawCard(g, this.listLeft, ry, cardW, ROW_H, 6, bg, border, selected ? PolyUI.SHEEN_BRIGHT : PolyUI.SHEEN, selected);
                if (selected) PolyUI.roundedFill(g, this.listLeft + 4, ry + 11, 3, ROW_H - 22, 1, PolyUI.ACCENT_HOVER);

                // Tinted emblem badge
                int ex = this.listLeft + (selected ? 12 : 10), ey = ry + (ROW_H - 30) / 2;
                PolyUI.drawCard(g, ex, ey, 30, 30, 6, PolyUI.withAlpha(w.modeColor, 0x24), PolyUI.withAlpha(w.modeColor, 0x7A), 0, false);
                g.centeredText(this.font, w.glyph, ex + 15, ey + 11, w.modeColor);

                // Mode pill + subtle play arrow on hover/selected
                int pillW = this.font.width(w.modeTag) + 12;
                int rightEdge = this.listLeft + cardW - 10;
                int pillX = rightEdge - pillW;
                if ((selected || hovered) && cardW > 220) {
                    PolyUI.drawPlayTriangle(g, rightEdge - 6, ry + (ROW_H - 7) / 2, selected ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_MUTED);
                    pillX -= 14;
                }
                PolyUI.drawPill(g, this.font, pillX, ry + 10, 16, w.modeTag, w.modeColor, PolyUI.withAlpha(w.modeColor, 0x1E), PolyUI.withAlpha(w.modeColor, 0x70));

                int tx = ex + 40;
                g.text(this.font, this.font.plainSubstrByWidth(w.name, Math.max(40, pillX - tx - 10)), tx, ry + 12, PolyUI.TEXT_PRIMARY, true);
                String metaDraw = this.font.plainSubstrByWidth(w.metaText, Math.max(40, cardW - (tx - this.listLeft) - 14));
                g.text(this.font, metaDraw, tx, ry + 28, PolyUI.TEXT_MUTED, false);

                if (cardW > 320 && this.font.width(metaDraw) + this.font.width(w.id) + 120 < cardW) {
                    g.text(this.font, w.id, rightEdge - this.font.width(w.id), ry + 30, PolyUI.TEXT_DIM, false);
                }
            }
        }
        g.disableScissor();

        PolyUI.drawScrollbar(g, this.listRight - 4, this.listTop, this.listBottom, this.scrollOffset, this.maxScroll, this.filtered.size() * STEP - ROW_GAP);

        // Floating rounded bottom dock
        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, true);
        for (int i = 0; i < this.footerButtons.length; i++) this.footerButtons[i].draw(g, this.font, mouseX, mouseY, !blockHover, dt);

        super.extractRenderState(g, mouseX, mouseY, a);

        if (this.confirmDelete != null) {
            g.fill(0, 0, this.width, this.height, 0xA805070C);
            PolyUI.drawCard(g, this.modalX, this.modalY, this.modalW, this.modalH, 8, PolyUI.SURFACE, PolyUI.DANGER_BORDER, PolyUI.SHEEN, true);
            g.centeredText(this.font, "Delete World?", this.modalX + this.modalW / 2, this.modalY + 18, PolyUI.TEXT_PRIMARY);
            g.centeredText(this.font, this.font.plainSubstrByWidth(this.confirmDelete.name, this.modalW - 30), this.modalX + this.modalW / 2, this.modalY + 38, PolyUI.ACCENT_HOVER);
            g.centeredText(this.font, "This cannot be undone.", this.modalX + this.modalW / 2, this.modalY + 54, PolyUI.TEXT_MUTED);
            this.btnModalCancel.draw(g, this.font, mouseX, mouseY, true, dt);
            this.btnModalDelete.draw(g, this.font, mouseX, mouseY, true, dt);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (this.confirmDelete != null) {
            if (event.button() == 0) {
                if (this.btnModalCancel.hit(mx, my)) { this.confirmDelete = null; return true; }
                if (this.btnModalDelete.hit(mx, my)) { deleteWorldConfirmed(this.confirmDelete); return true; }
            }
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        if (this.searchBox != null && !(mx >= this.searchX && mx <= this.searchX + this.searchW && my >= this.searchY && my <= this.searchY + this.searchH)) {
            this.searchBox.setFocused(false);
        }
        if (event.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnCreate.hit(mx, my)) { openCreateWorld(); return true; }
        if (this.btnPlay.hit(mx, my) && this.btnPlay.enabled) { playSelected(); return true; }
        if (this.btnEdit.hit(mx, my) && this.btnEdit.enabled) { editSelected(); return true; }
        if (this.btnDelete.hit(mx, my) && this.btnDelete.enabled) { openDeleteModal(getSelected()); return true; }
        if (this.btnRefresh.hit(mx, my) && this.btnRefresh.enabled) { reloadWorlds(); return true; }

        int rightPad = this.maxScroll > 0.0 ? 10 : 0;
        if (mx >= this.listLeft && mx < this.listRight - rightPad && my >= this.listTop && my < this.listBottom) {
            int idx = (int) ((my - this.listTop + this.scrollOffset) / STEP);
            int localY = (int) ((my - this.listTop + this.scrollOffset) % STEP);
            if (idx >= 0 && idx < this.filtered.size() && localY <= ROW_H) {
                long now = System.currentTimeMillis();
                boolean isDbl = doubleClick || (idx == this.lastClickIndex && (now - this.lastClickTime) < 280L);
                this.selectedIndex = idx; this.lastClickIndex = idx; this.lastClickTime = now;
                updateButtonStates();
                if (isDbl) playSelected();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.confirmDelete != null) return true;
        if (this.maxScroll > 0.0 && mouseY >= this.listTop && mouseY <= this.listBottom) {
            this.scrollOffset -= scrollY * 28.0; recalcScroll(); return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) { return this.confirmDelete != null || super.charTyped(event); }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (this.confirmDelete != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) { this.confirmDelete = null; return true; }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { deleteWorldConfirmed(this.confirmDelete); return true; }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        boolean typing = this.searchBox != null && this.searchBox.isFocused();
        if (!typing) {
            if (key == GLFW.GLFW_KEY_DOWN && !this.filtered.isEmpty()) { this.selectedIndex = Math.min(this.filtered.size() - 1, this.selectedIndex + 1); ensureSelectedVisible(); updateButtonStates(); return true; }
            if (key == GLFW.GLFW_KEY_UP && !this.filtered.isEmpty()) { this.selectedIndex = Math.max(0, this.selectedIndex - 1); ensureSelectedVisible(); updateButtonStates(); return true; }
            if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && this.btnPlay.enabled) { playSelected(); return true; }
            if (key == GLFW.GLFW_KEY_DELETE && this.btnDelete.enabled) { openDeleteModal(getSelected()); return true; }
        } else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && this.btnPlay.enabled) {
            playSelected(); return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() { this.minecraft.gui.setScreen(this.parent); }

    private record WorldEntry(LevelSummary summary, String id, String name, String nameLower, String idLower, String modeTag, String glyph, int modeColor, String metaText) {}
}
