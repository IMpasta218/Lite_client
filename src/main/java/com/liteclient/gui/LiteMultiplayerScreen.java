package com.liteclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.lwjgl.glfw.GLFW;

import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LiteMultiplayerScreen extends Screen {
    private static final int TOP_MARGIN = 10;
    private static final int HEADER_H = 38;
    private static final int DOCK_H = 40;
    private static final int BOT_MARGIN = 10;
    private static final int ROW_H = 52;
    private static final int ROW_GAP = 6;
    private static final int STEP = ROW_H + ROW_GAP;
    private static final int BTN_H = 26;

    private final Screen parent;
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final ExecutorService pingPool = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "LiteClient-ServerPing");
        t.setDaemon(true);
        return t;
    });

    private ServerList servers;
    private final List<ServerEntry> allServers = new ArrayList<>();
    private final List<ServerEntry> filtered = new ArrayList<>();

    private EditBox searchBox;
    private String searchQuery = "";
    private String countLabel = "0";
    private int selectedIndex = -1;
    private double scrollOffset = 0.0;
    private double maxScroll = 0.0;

    private long lastClickTime = 0L;
    private int lastClickIndex = -1;
    private long lastFrameNs = 0L;
    private ServerEntry confirmDelete = null;
    private ServerData editingCopy = null;

    private int padX, listLeft, listRight, listTop, listBottom;
    private int headerX, headerY, headerW;
    private int dockX, dockY, dockW;
    private int searchX, searchY, searchW, searchH;

    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnJoin = new PolyUI.Btn("Join", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnDirect = new PolyUI.Btn("Direct", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnAdd = new PolyUI.Btn("+ Add", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnEdit = new PolyUI.Btn("Edit", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDelete = new PolyUI.Btn("Delete", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnRefresh = new PolyUI.Btn("Refresh", PolyUI.Btn.GHOST);
    private final PolyUI.Btn[] footerButtons = {btnBack, btnJoin, btnDirect, btnAdd, btnEdit, btnDelete, btnRefresh};

    private int modalX, modalY, modalW, modalH;
    private final PolyUI.Btn btnModalCancel = new PolyUI.Btn("Cancel", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnModalDelete = new PolyUI.Btn("Remove", PolyUI.Btn.DANGER_STYLE);

    public LiteMultiplayerScreen(Screen parent) {
        super(Component.literal("Multiplayer"));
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
                Component.literal("Search servers")
        );
        this.searchBox.setBordered(false);
        this.searchBox.setMaxLength(64);
        this.searchBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.searchBox.setHint(Component.literal("Search servers..."));
        this.searchBox.setValue(prev);
        this.searchBox.setResponder(this::onSearchChanged);
        this.addRenderableWidget(this.searchBox);

        layoutFooterButtons();
        layoutModal();

        if (this.servers == null) {
            this.servers = new ServerList(this.minecraft);
            this.servers.load();
            rebuildEntries(true);
        } else {
            applyFilter(getSelectedData());
        }
        recalcScroll();
        updateButtonStates();
    }

    private void layoutFooterButtons() {
        int gap = 5;
        int availW = Math.max(180, this.headerW - 16);
        int count = this.footerButtons.length;
        int totalGap = gap * (count - 1);
        int bw = Math.min(90, (availW - totalGap) / count);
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
        applyFilter(getSelectedData());
    }

    private void rebuildEntries(boolean pingAll) {
        ServerData prev = getSelectedData();
        this.allServers.clear();
        for (int i = 0; i < this.servers.size(); i++) {
            ServerEntry entry = new ServerEntry(this.servers.get(i));
            this.allServers.add(entry);
            if (pingAll) startPing(entry);
        }
        applyFilter(prev);
    }

    private void refreshAll() {
        this.pinger.removeAll();
        this.servers.load();
        rebuildEntries(true);
    }

    private void startPing(ServerEntry entry) {
        if (this.pingPool.isShutdown()) return;
        ServerData data = entry.data;
        data.setState(ServerData.State.PINGING);
        entry.refreshCache(true);

        boolean useNative = this.minecraft.options.useNativeTransport();
        this.pingPool.submit(() -> {
            try {
                this.pinger.pingServer(
                        data,
                        () -> { if (this.minecraft != null) this.minecraft.execute(this.servers::save); },
                        () -> {},
                        EventLoopGroupHolder.remote(useNative)
                );
            } catch (UnknownHostException e) {
                data.setState(ServerData.State.UNREACHABLE);
                data.motd = Component.literal("Can't resolve hostname");
            } catch (Exception e) {
                data.setState(ServerData.State.UNREACHABLE);
                data.motd = Component.literal("Can't connect to server");
            }
        });
    }

    private void applyFilter(ServerData selectTarget) {
        this.filtered.clear();
        String q = this.searchQuery;
        for (int i = 0; i < this.allServers.size(); i++) {
            ServerEntry e = this.allServers.get(i);
            if (q.isEmpty() || e.nameLower.contains(q) || e.ipLower.contains(q)) this.filtered.add(e);
        }
        this.countLabel = String.valueOf(this.filtered.size());
        this.selectedIndex = -1;
        if (selectTarget != null) {
            for (int i = 0; i < this.filtered.size(); i++) {
                if (this.filtered.get(i).data == selectTarget) { this.selectedIndex = i; break; }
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
        boolean hasSel = getSelected() != null;
        this.btnJoin.enabled = hasSel;
        this.btnEdit.enabled = hasSel;
        this.btnDelete.enabled = hasSel;
    }

    private ServerEntry getSelected() {
        if (this.selectedIndex < 0 || this.selectedIndex >= this.filtered.size()) return null;
        return this.filtered.get(this.selectedIndex);
    }

    private ServerData getSelectedData() { ServerEntry sel = getSelected(); return sel != null ? sel.data : null; }

    private void ensureSelectedVisible() {
        if (this.selectedIndex < 0) return;
        int rowTop = this.selectedIndex * STEP, rowBottom = rowTop + ROW_H, viewH = Math.max(1, this.listBottom - this.listTop);
        if (rowTop < this.scrollOffset) this.scrollOffset = rowTop;
        else if (rowBottom > this.scrollOffset + viewH) this.scrollOffset = rowBottom - viewH;
        recalcScroll();
    }

    private void openDeleteModal(ServerEntry target) {
        if (target == null) return;
        this.confirmDelete = target;
        if (this.searchBox != null) this.searchBox.setFocused(false);
    }

    private void connect(ServerData data) {
        if (data == null || data.ip == null || !ServerAddress.isValidAddress(data.ip)) return;
        com.liteclient.config.LiteConfig lc = com.liteclient.config.LiteConfig.get();
        lc.lastPlayedType = 2; lc.lastPlayedName = (data.name == null || data.name.isEmpty()) ? data.ip : data.name; lc.lastPlayedTarget = data.ip;
        com.liteclient.config.LiteConfig.save();
        ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(data.ip), data, false, null);
    }

    private void openDirectConnect() {
        ServerData temp = new ServerData("Direct Connect", "", ServerData.Type.OTHER);
        this.editingCopy = temp;
        this.minecraft.gui.setScreen(new DirectJoinServerScreen(this, ok -> {
            if (ok) connect(this.editingCopy);
            else this.minecraft.gui.setScreen(this);
        }, temp));
    }

    private void openAddServer() {
        ServerData temp = new ServerData("Minecraft Server", "", ServerData.Type.OTHER);
        this.editingCopy = temp;
        this.minecraft.gui.setScreen(new ManageServerScreen(this, Component.literal("Add Server"), ok -> {
            if (ok) {
                this.servers.add(this.editingCopy, false);
                this.servers.save();
                rebuildEntries(false);
                int idx = this.allServers.size() - 1;
                if (idx >= 0) {
                    ServerEntry added = this.allServers.get(idx);
                    startPing(added);
                    applyFilter(added.data);
                    ensureSelectedVisible();
                }
            }
            this.minecraft.gui.setScreen(this);
        }, temp));
    }

    private void openEditServer() {
        ServerEntry sel = getSelected();
        if (sel == null) return;
        ServerData target = sel.data;
        ServerData copy = new ServerData(target.name, target.ip, ServerData.Type.OTHER);
        copy.copyFrom(target);
        this.editingCopy = copy;
        this.minecraft.gui.setScreen(new ManageServerScreen(this, Component.literal("Edit Server"), ok -> {
            if (ok) {
                target.copyFrom(this.editingCopy);
                target.name = this.editingCopy.name;
                target.ip = this.editingCopy.ip;
                this.servers.save();
                sel.syncIdentity();
                startPing(sel);
                applyFilter(target);
            }
            this.minecraft.gui.setScreen(this);
        }, copy));
    }

    private void moveServer(int index, int delta) {
        if (!this.searchQuery.isEmpty()) return;
        int target = index + delta;
        if (index < 0 || index >= this.servers.size() || target < 0 || target >= this.servers.size()) return;
        this.servers.swap(index, target);
        this.servers.save();
        ServerEntry moved = this.allServers.get(index);
        this.allServers.set(index, this.allServers.get(target));
        this.allServers.set(target, moved);
        applyFilter(moved.data);
        ensureSelectedVisible();
    }

    private void deleteServerConfirmed(ServerEntry target) {
        if (target == null) return;
        this.servers.remove(target.data);
        this.servers.save();
        this.confirmDelete = null;
        rebuildEntries(false);
    }

    @Override
    public void tick() { super.tick(); this.pinger.tick(); }

    @Override
    public void removed() { this.pinger.removeAll(); this.pingPool.shutdownNow(); }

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

        String titleStr = "Multiplayer";
        int titleX = dotX + 11;
        g.text(this.font, titleStr, titleX, this.headerY + (HEADER_H - 8) / 2, PolyUI.TEXT_PRIMARY, true);

        int badgeX = titleX + this.font.width(titleStr) + 8;
        if (badgeX + 34 < this.searchX - 8) {
            PolyUI.drawPill(g, this.font, badgeX, this.headerY + (HEADER_H - 16) / 2, 16, this.countLabel, PolyUI.ACCENT_HOVER, PolyUI.ACCENT_SOFT, PolyUI.withAlpha(PolyUI.ACCENT, 0x60));
        }

        boolean focused = this.searchBox != null && this.searchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, this.searchH, 6, PolyUI.INPUT_BG, focused ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 8, focused ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM);

        int rightPad = this.maxScroll > 0.0 ? 10 : 0;
        int cardW = Math.max(60, (this.listRight - rightPad) - this.listLeft);
        boolean blockHover = this.confirmDelete != null;
        boolean canReorder = this.searchQuery.isEmpty();

        g.enableScissor(this.listLeft - 2, this.listTop - 2, this.listRight + 2, this.listBottom + 2);
        if (this.filtered.isEmpty()) {
            String empty = !this.searchQuery.isEmpty() ? "No servers match \"" + this.searchQuery + "\"" : "No servers yet — click + Add or Direct";
            g.centeredText(this.font, empty, this.width / 2, this.listTop + (this.listBottom - this.listTop) / 2 - 4, PolyUI.TEXT_MUTED);
        } else {
            int firstIdx = Math.max(0, (int) (this.scrollOffset / STEP));
            for (int i = firstIdx; i < this.filtered.size(); i++) {
                int ry = this.listTop + i * STEP - (int) this.scrollOffset;
                if (ry > this.listBottom) break;
                if (ry + ROW_H < this.listTop) continue;

                ServerEntry e = this.filtered.get(i);
                e.refreshCache(false);

                boolean selected = i == this.selectedIndex;
                boolean hovered = !blockHover && mouseX >= this.listLeft && mouseX < this.listLeft + cardW
                        && mouseY >= ry && mouseY < ry + ROW_H && mouseY >= this.listTop && mouseY < this.listBottom;

                int bg = selected ? PolyUI.CARD_SELECTED : (hovered ? PolyUI.CARD_HOVER : PolyUI.CARD_BG);
                int border = selected ? PolyUI.ACCENT : (hovered ? PolyUI.BORDER_HOVER : PolyUI.BORDER);
                PolyUI.drawCard(g, this.listLeft, ry, cardW, ROW_H, 6, bg, border, selected ? PolyUI.SHEEN_BRIGHT : PolyUI.SHEEN, selected);
                if (selected) PolyUI.roundedFill(g, this.listLeft + 4, ry + 11, 3, ROW_H - 22, 1, PolyUI.ACCENT_HOVER);

                int ex = this.listLeft + (selected ? 12 : 10), ey = ry + (ROW_H - 32) / 2;
                PolyUI.drawCard(g, ex, ey, 32, 32, 6, PolyUI.withAlpha(e.pingColor, 0x22), PolyUI.withAlpha(e.pingColor, 0x76), 0, false);
                g.centeredText(this.font, e.glyph, ex + 16, ey + 12, e.pingColor);

                int rightEdge = this.listLeft + cardW - 10;
                if (canReorder && (selected || hovered)) {
                    int ax = rightEdge - 16;
                    boolean canUp = i > 0, canDown = i < this.filtered.size() - 1;
                    PolyUI.roundedFill(g, ax, ry + 8, 16, 16, 4, PolyUI.INPUT_BG);
                    PolyUI.roundedOutline(g, ax, ry + 8, 16, 16, 4, canUp ? PolyUI.BORDER_HOVER : PolyUI.BORDER);
                    PolyUI.drawChevronUp(g, ax + 8, ry + 14, canUp ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_DIM);

                    PolyUI.roundedFill(g, ax, ry + 28, 16, 16, 4, PolyUI.INPUT_BG);
                    PolyUI.roundedOutline(g, ax, ry + 28, 16, 16, 4, canDown ? PolyUI.BORDER_HOVER : PolyUI.BORDER);
                    PolyUI.drawChevronDown(g, ax + 8, ry + 34, canDown ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_DIM);
                    rightEdge = ax - 10;
                }

                int pingPillW = this.font.width(e.pingText) + 12;
                int pingPillX = rightEdge - pingPillW;
                PolyUI.drawPill(g, this.font, pingPillX, ry + 9, 16, e.pingText, e.pingColor, PolyUI.withAlpha(e.pingColor, 0x1E), PolyUI.withAlpha(e.pingColor, 0x68));
                PolyUI.drawGlowDot(g, pingPillX - 10, ry + 15, e.pingColor);

                if (!e.playersText.isEmpty()) {
                    g.text(this.font, e.playersText, rightEdge - this.font.width(e.playersText), ry + 30, PolyUI.TEXT_MUTED, false);
                }

                int tx = ex + 42;
                int maxLeftW = Math.max(40, pingPillX - tx - 18);
                String nameDraw = this.font.plainSubstrByWidth(e.displayName, maxLeftW);
                g.text(this.font, nameDraw, tx, ry + 12, PolyUI.TEXT_PRIMARY, true);
                int ipX = tx + this.font.width(nameDraw) + 8;
                int ipW = pingPillX - ipX - 16;
                if (ipW > 50) g.text(this.font, this.font.plainSubstrByWidth(e.displayIp, ipW), ipX, ry + 12, PolyUI.TEXT_DIM, false);

                int motdMaxW = Math.max(40, rightEdge - tx - (e.playersText.isEmpty() ? 6 : this.font.width(e.playersText) + 14));
                g.text(this.font, this.font.plainSubstrByWidth(e.motdText, motdMaxW), tx, ry + 30, PolyUI.TEXT_MUTED, false);
            }
        }
        g.disableScissor();

        PolyUI.drawScrollbar(g, this.listRight - 4, this.listTop, this.listBottom, this.scrollOffset, this.maxScroll, this.filtered.size() * STEP - ROW_GAP);

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, true);
        for (int i = 0; i < this.footerButtons.length; i++) this.footerButtons[i].draw(g, this.font, mouseX, mouseY, !blockHover, dt);

        super.extractRenderState(g, mouseX, mouseY, a);

        if (this.confirmDelete != null) {
            g.fill(0, 0, this.width, this.height, 0xA805070C);
            PolyUI.drawCard(g, this.modalX, this.modalY, this.modalW, this.modalH, 8, PolyUI.SURFACE, PolyUI.DANGER_BORDER, PolyUI.SHEEN, true);
            g.centeredText(this.font, "Remove Server?", this.modalX + this.modalW / 2, this.modalY + 18, PolyUI.TEXT_PRIMARY);
            g.centeredText(this.font, this.font.plainSubstrByWidth(this.confirmDelete.displayName, this.modalW - 30), this.modalX + this.modalW / 2, this.modalY + 38, PolyUI.ACCENT_HOVER);
            g.centeredText(this.font, this.font.plainSubstrByWidth(this.confirmDelete.displayIp, this.modalW - 30), this.modalX + this.modalW / 2, this.modalY + 54, PolyUI.TEXT_MUTED);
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
                if (this.btnModalDelete.hit(mx, my)) { deleteServerConfirmed(this.confirmDelete); return true; }
            }
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        if (this.searchBox != null && !(mx >= this.searchX && mx <= this.searchX + this.searchW && my >= this.searchY && my <= this.searchY + this.searchH)) {
            this.searchBox.setFocused(false);
        }
        if (event.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnJoin.hit(mx, my) && this.btnJoin.enabled) { connect(getSelectedData()); return true; }
        if (this.btnDirect.hit(mx, my)) { openDirectConnect(); return true; }
        if (this.btnAdd.hit(mx, my)) { openAddServer(); return true; }
        if (this.btnEdit.hit(mx, my) && this.btnEdit.enabled) { openEditServer(); return true; }
        if (this.btnDelete.hit(mx, my) && this.btnDelete.enabled) { openDeleteModal(getSelected()); return true; }
        if (this.btnRefresh.hit(mx, my)) { refreshAll(); return true; }

        int rightPad = this.maxScroll > 0.0 ? 10 : 0;
        int cardW = Math.max(60, (this.listRight - rightPad) - this.listLeft);
        if (mx >= this.listLeft && mx < this.listLeft + cardW && my >= this.listTop && my < this.listBottom) {
            int idx = (int) ((my - this.listTop + this.scrollOffset) / STEP);
            int localY = (int) ((my - this.listTop + this.scrollOffset) % STEP);
            if (idx >= 0 && idx < this.filtered.size() && localY <= ROW_H) {
                int ax = this.listLeft + cardW - 26;
                if (this.searchQuery.isEmpty() && mx >= ax && mx < ax + 16) {
                    if (localY >= 8 && localY <= 24 && idx > 0) { moveServer(idx, -1); return true; }
                    if (localY >= 28 && localY <= 44 && idx < this.filtered.size() - 1) { moveServer(idx, 1); return true; }
                }
                long now = System.currentTimeMillis();
                boolean isDbl = doubleClick || (idx == this.lastClickIndex && (now - this.lastClickTime) < 280L);
                this.selectedIndex = idx; this.lastClickIndex = idx; this.lastClickTime = now;
                updateButtonStates();
                if (isDbl) connect(getSelectedData());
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
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { deleteServerConfirmed(this.confirmDelete); return true; }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        boolean typing = this.searchBox != null && this.searchBox.isFocused();
        if (!typing) {
            if (key == GLFW.GLFW_KEY_DOWN && !this.filtered.isEmpty()) { this.selectedIndex = Math.min(this.filtered.size() - 1, this.selectedIndex + 1); ensureSelectedVisible(); updateButtonStates(); return true; }
            if (key == GLFW.GLFW_KEY_UP && !this.filtered.isEmpty()) { this.selectedIndex = Math.max(0, this.selectedIndex - 1); ensureSelectedVisible(); updateButtonStates(); return true; }
            if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && this.btnJoin.enabled) { connect(getSelectedData()); return true; }
            if (key == GLFW.GLFW_KEY_DELETE && this.btnDelete.enabled) { openDeleteModal(getSelected()); return true; }
        } else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && this.btnJoin.enabled) {
            connect(getSelectedData()); return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() { this.minecraft.gui.setScreen(this.parent); }

    private static final class ServerEntry {
        final ServerData data;
        String displayName, displayIp, nameLower, ipLower, glyph;
        private ServerData.State lastState;
        private long lastPing = Long.MIN_VALUE;
        private Component lastMotd, lastStatus;
        String motdText = "Pinging...", playersText = "", pingText = "...";
        int pingColor = PolyUI.TEXT_DIM;

        ServerEntry(ServerData data) { this.data = data; syncIdentity(); refreshCache(true); }

        void syncIdentity() {
            this.displayName = (this.data.name == null || this.data.name.isEmpty()) ? "Minecraft Server" : this.data.name;
            this.displayIp = this.data.ip == null ? "" : this.data.ip;
            this.nameLower = this.displayName.toLowerCase(Locale.ROOT);
            this.ipLower = this.displayIp.toLowerCase(Locale.ROOT);
            this.glyph = String.valueOf(Character.toUpperCase(this.displayName.charAt(0)));
        }

        void refreshCache(boolean force) {
            ServerData.State st = this.data.state();
            long ping = this.data.ping;
            Component motd = this.data.motd, status = this.data.status;
            if (!force && st == this.lastState && ping == this.lastPing && motd == this.lastMotd && status == this.lastStatus) return;
            this.lastState = st; this.lastPing = ping; this.lastMotd = motd; this.lastStatus = status;

            String motdRaw = motd != null ? motd.getString() : "";
            if (motdRaw.indexOf('\n') >= 0 || motdRaw.indexOf('\r') >= 0) motdRaw = motdRaw.replace('\n', ' ').replace('\r', ' ');

            if (st == ServerData.State.PINGING || st == ServerData.State.INITIAL) {
                this.motdText = motdRaw.isEmpty() ? "Pinging server..." : motdRaw; this.playersText = ""; this.pingText = "..."; this.pingColor = PolyUI.TEXT_DIM;
            } else if (st == ServerData.State.UNREACHABLE) {
                this.motdText = motdRaw.isEmpty() ? "Can't connect to server" : motdRaw; this.playersText = ""; this.pingText = "Offline"; this.pingColor = PolyUI.DANGER;
            } else if (st == ServerData.State.INCOMPATIBLE) {
                this.motdText = motdRaw.isEmpty() ? "Incompatible version" : motdRaw; this.playersText = status != null ? status.getString() : ""; this.pingText = "Version"; this.pingColor = PolyUI.AMBER;
            } else {
                this.motdText = motdRaw; this.playersText = status != null ? status.getString() : "";
                if (ping >= 0L) { this.pingText = ping + "ms"; this.pingColor = ping < 80L ? PolyUI.GREEN : (ping < 180L ? PolyUI.AMBER : PolyUI.DANGER); }
                else { this.pingText = "Online"; this.pingColor = PolyUI.GREEN; }
            }
        }
    }
}
