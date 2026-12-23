package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.friends.FriendsManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class FriendsScreen extends Screen {
    private static final int HEADER_H = 38;
    private static final int DOCK_H = 38;
    private static final int ADD_CARD_H = 40;
    private static final int ROW_H = 42;
    private static final int ROW_GAP = 5;
    private static final int STEP = ROW_H + ROW_GAP;

    private final Screen parent;
    private final List<FriendRow> rows = new ArrayList<>();

    private FriendsManager.FriendType addType = FriendsManager.FriendType.OFFLINE;
    private String draftName = "", draftServer = "";
    private String status = "Click a friend card to copy their username";
    private int statusColor = PolyUI.TEXT_MUTED;
    private String countLabel = "0";

    private EditBox nameBox, serverBox;
    private double scrollOffset = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;
    private float typeHover = 0.0f;

    private int padX, panelX, panelW, headerY, addY, listTop, listBottom, dockX, dockY, dockW;
    private int nameX, nameY, nameW, srvX, srvY, srvW, typeX, typeY, typeW, inputH = 22;

    private final PolyUI.Btn btnAdd = new PolyUI.Btn("+ Add", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);

    public FriendsScreen(Screen parent) {
        super(Component.literal("Friends"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.padX = Math.max(12, Math.min(36, this.width / 22));
        this.panelW = Math.min(440, this.width - this.padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10;
        this.addY = this.headerY + HEADER_H + 8;
        this.listTop = this.addY + ADD_CARD_H + 10;
        this.dockY = this.height - DOCK_H - 10;
        this.listBottom = this.dockY - 10;

        int innerX = this.panelX + 8;
        int innerW = this.panelW - 16;
        int gap = 5;
        this.typeW = 66;
        int addW = 50;
        int remW = Math.max(90, innerW - this.typeW - addW - gap * 3);
        this.nameW = remW / 2;
        this.srvW = remW - this.nameW;
        this.nameX = innerX;
        this.srvX = this.nameX + this.nameW + gap;
        this.typeX = this.srvX + this.srvW + gap;
        this.nameY = this.addY + (ADD_CARD_H - this.inputH) / 2;
        this.srvY = this.nameY;
        this.typeY = this.nameY;

        String prevName = this.nameBox != null ? this.nameBox.getValue() : this.draftName;
        String prevSrv = this.serverBox != null ? this.serverBox.getValue() : this.draftServer;

        this.nameBox = makeInput(this.nameX + 8, this.nameY + 7, this.nameW - 14, 16, "Username", prevName);
        this.nameBox.setResponder(v -> this.draftName = v == null ? "" : v);
        this.addRenderableWidget(this.nameBox);

        this.serverBox = makeInput(this.srvX + 8, this.srvY + 7, this.srvW - 14, 96, "Server IP (opt)", prevSrv);
        this.serverBox.setResponder(v -> this.draftServer = v == null ? "" : v);
        this.addRenderableWidget(this.serverBox);

        this.btnAdd.x = this.typeX + this.typeW + gap;
        this.btnAdd.y = this.nameY;
        this.btnAdd.w = addW;
        this.btnAdd.h = this.inputH;

        this.dockW = Math.min(this.panelW, 140);
        this.dockX = (this.width - this.dockW) / 2;
        this.btnBack.x = this.dockX + 12;
        this.btnBack.y = this.dockY + 7;
        this.btnBack.w = this.dockW - 24;
        this.btnBack.h = 24;

        reloadRows();
    }

    private EditBox makeInput(int x, int y, int w, int maxLen, String hint, String value) {
        EditBox box = new EditBox(this.font, x, y, Math.max(24, w), 12, Component.literal(hint));
        box.setBordered(false);
        box.setMaxLength(maxLen);
        box.setTextColor(PolyUI.TEXT_PRIMARY);
        box.setHint(Component.literal(hint));
        box.setValue(value == null ? "" : value);
        return box;
    }

    private void reloadRows() {
        this.rows.clear();
        List<FriendsManager.FriendEntry> list = FriendsManager.getFriends();
        for (int i = 0; i < list.size(); i++) {
            FriendsManager.FriendEntry f = list.get(i);
            String uname = f.username() == null || f.username().isEmpty() ? "?" : f.username();
            String ip = f.serverIp() == null ? "" : f.serverIp();
            String glyph = String.valueOf(Character.toUpperCase(uname.charAt(0)));
            PolyUI.Btn joinBtn = ip.isEmpty() ? null : new PolyUI.Btn("Join", PolyUI.Btn.PRIMARY);
            PolyUI.Btn delBtn = new PolyUI.Btn("Del", PolyUI.Btn.DANGER_STYLE);
            this.rows.add(new FriendRow(f, uname, ip, glyph, typeLabel(f.type()), typeColor(f.type()), joinBtn, delBtn));
        }
        this.countLabel = String.valueOf(this.rows.size());
        recalcScroll();
    }

    private void recalcScroll() {
        int viewH = Math.max(0, this.listBottom - this.listTop);
        int contentH = this.rows.isEmpty() ? 0 : this.rows.size() * STEP - ROW_GAP;
        this.maxScroll = Math.max(0.0, contentH - viewH);
        if (this.scrollOffset > this.maxScroll) this.scrollOffset = this.maxScroll;
        if (this.scrollOffset < 0.0) this.scrollOffset = 0.0;
    }

    private void addFriend() {
        String u = this.nameBox != null ? this.nameBox.getValue().trim() : this.draftName.trim();
        String s = this.serverBox != null ? this.serverBox.getValue().trim() : this.draftServer.trim();
        if (u.length() < 3) {
            this.status = "Enter at least 3 characters for username.";
            this.statusColor = PolyUI.AMBER;
            return;
        }
        FriendsManager.addOrUpdate(u, s, this.addType);
        this.draftName = "";
        this.draftServer = "";
        if (this.nameBox != null) this.nameBox.setValue("");
        if (this.serverBox != null) this.serverBox.setValue("");
        this.status = "Added " + u + " (" + typeLabel(this.addType) + ")";
        this.statusColor = PolyUI.GREEN;
        reloadRows();
    }

    private static String typeLabel(FriendsManager.FriendType t) {
        return switch (t) { case OFFLINE -> "Offline"; case ELYBY -> "Ely.by"; case OFFICIAL -> "Official"; };
    }

    private static int typeColor(FriendsManager.FriendType t) {
        return switch (t) { case OFFLINE -> PolyUI.AMBER; case ELYBY -> PolyUI.VIOLET; case OFFICIAL -> PolyUI.GREEN; };
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1_000_000_000.0f);
        this.lastFrameNs = now;

        LiteConfig cfg = LiteConfig.get();
        if (cfg.lowSpecMode) g.fill(0, 0, this.width, this.height, PolyUI.BG_BASE);
        else PolyUI.drawBackdrop(g, this.width, this.height);

        // Header bar
        PolyUI.drawCard(g, this.panelX, this.headerY, this.panelW, HEADER_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + (HEADER_H - 5) / 2, PolyUI.SKY);
        String title = "Friends";
        g.text(this.font, title, this.panelX + 22, this.headerY + (HEADER_H - 8) / 2, PolyUI.TEXT_PRIMARY, true);

        int bx = this.panelX + 22 + this.font.width(title) + 8;
        int bw = this.font.width(this.countLabel) + 12;
        PolyUI.drawPill(g, this.font, bx, this.headerY + (HEADER_H - 16) / 2, 16, this.countLabel, PolyUI.SKY, PolyUI.withAlpha(PolyUI.SKY, 0x22), PolyUI.withAlpha(PolyUI.SKY, 0x66));

        int stLeft = bx + bw + 10;
        int stMaxW = this.panelX + this.panelW - 10 - stLeft;
        if (stMaxW > 60) {
            String stDraw = this.font.plainSubstrByWidth(this.status, stMaxW);
            g.text(this.font, stDraw, this.panelX + this.panelW - 10 - this.font.width(stDraw), this.headerY + (HEADER_H - 8) / 2, this.statusColor, false);
        }

        // Add Friend card
        PolyUI.drawCard(g, this.panelX, this.addY, this.panelW, ADD_CARD_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        boolean nf = this.nameBox != null && this.nameBox.isFocused();
        boolean sf = this.serverBox != null && this.serverBox.isFocused();
        PolyUI.drawCard(g, this.nameX, this.nameY, this.nameW, this.inputH, 6, PolyUI.INPUT_BG, nf ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawCard(g, this.srvX, this.srvY, this.srvW, this.inputH, 6, PolyUI.INPUT_BG, sf ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);

        int tc = typeColor(this.addType);
        float tTgt = hit(mouseX, mouseY, this.typeX, this.typeY, this.typeW, this.inputH) ? 1.0f : 0.0f;
        this.typeHover += (tTgt - this.typeHover) * Math.min(1.0f, dt * 14.0f);
        int tBg = PolyUI.lerpColor(PolyUI.withAlpha(tc, 0x1E), PolyUI.withAlpha(tc, 0x38), this.typeHover);
        int tBd = PolyUI.lerpColor(PolyUI.withAlpha(tc, 0x70), tc, this.typeHover);
        PolyUI.drawCard(g, this.typeX, this.typeY, this.typeW, this.inputH, 6, tBg, tBd, PolyUI.SHEEN, false);
        PolyUI.drawGlowDot(g, this.typeX + 7, this.typeY + (this.inputH - 5) / 2, tc);
        g.text(this.font, typeLabel(this.addType), this.typeX + 16, this.typeY + (this.inputH - 8) / 2, PolyUI.TEXT_PRIMARY, false);

        this.btnAdd.draw(g, this.font, mouseX, mouseY, true, dt);

        // Scrollable friend list
        int rightPad = this.maxScroll > 0.0 ? 8 : 0;
        int cardW = Math.max(80, this.panelW - rightPad);

        g.enableScissor(this.panelX - 2, this.listTop - 2, this.panelX + this.panelW + 2, this.listBottom + 2);
        if (this.rows.isEmpty()) {
            g.centeredText(this.font, "No friends yet — add Official, Ely.by, or Offline above", this.width / 2, this.listTop + (this.listBottom - this.listTop) / 2 - 4, PolyUI.TEXT_MUTED);
        } else {
            int firstIdx = Math.max(0, (int) (this.scrollOffset / STEP));
            for (int i = firstIdx; i < this.rows.size(); i++) {
                int ry = this.listTop + i * STEP - (int) this.scrollOffset;
                if (ry > this.listBottom) break;
                if (ry + ROW_H < this.listTop) continue;

                FriendRow r = this.rows.get(i);
                boolean hov = hit(mouseX, mouseY, this.panelX, ry, cardW, ROW_H) && mouseY >= this.listTop && mouseY < this.listBottom;
                PolyUI.drawCard(g, this.panelX, ry, cardW, ROW_H, 6, hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER, PolyUI.SHEEN, false);

                // Tinted emblem
                PolyUI.drawCard(g, this.panelX + 8, ry + 7, 28, 28, 6, PolyUI.withAlpha(r.color, 0x24), PolyUI.withAlpha(r.color, 0x7A), 0, false);
                g.centeredText(this.font, r.glyph, this.panelX + 22, ry + 17, r.color);

                // Action buttons on right
                int rightEdge = this.panelX + cardW - 8;
                r.delBtn.x = rightEdge - 36; r.delBtn.y = ry + 10; r.delBtn.w = 36; r.delBtn.h = 22;
                r.delBtn.draw(g, this.font, mouseX, mouseY, mouseY >= this.listTop && mouseY < this.listBottom, dt);
                rightEdge = r.delBtn.x - 5;

                if (r.joinBtn != null) {
                    r.joinBtn.x = rightEdge - 46; r.joinBtn.y = ry + 10; r.joinBtn.w = 46; r.joinBtn.h = 22;
                    r.joinBtn.draw(g, this.font, mouseX, mouseY, mouseY >= this.listTop && mouseY < this.listBottom, dt);
                    rightEdge = r.joinBtn.x - 8;
                }

                // Username + type pill + optional server IP
                int tx = this.panelX + 44;
                int pillW = this.font.width(r.typeTag) + 12;
                int maxNameW = Math.max(30, rightEdge - tx - pillW - 10);
                String nameDraw = this.font.plainSubstrByWidth(r.username, maxNameW);
                g.text(this.font, nameDraw, tx, ry + 9, PolyUI.TEXT_PRIMARY, true);
                PolyUI.drawPill(g, this.font, tx + this.font.width(nameDraw) + 6, ry + 6, 14, r.typeTag, r.color, PolyUI.withAlpha(r.color, 0x1E), PolyUI.withAlpha(r.color, 0x6A));

                String sub = r.serverIp.isEmpty() ? "Click card to copy username" : r.serverIp;
                g.text(this.font, this.font.plainSubstrByWidth(sub, Math.max(40, rightEdge - tx - 4)), tx, ry + 24, r.serverIp.isEmpty() ? PolyUI.TEXT_DIM : PolyUI.TEXT_MUTED, false);
            }
        }
        g.disableScissor();

        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 4, this.listTop, this.listBottom, this.scrollOffset, this.maxScroll, this.rows.size() * STEP - ROW_GAP);

        // Bottom dock
        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        this.btnBack.draw(g, this.font, mouseX, mouseY, true, dt);

        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (super.mouseClicked(event, doubleClick)) return true;

        if (this.nameBox != null && !hit(mx, my, this.nameX, this.nameY, this.nameW, this.inputH)) this.nameBox.setFocused(false);
        if (this.serverBox != null && !hit(mx, my, this.srvX, this.srvY, this.srvW, this.inputH)) this.serverBox.setFocused(false);
        if (event.button() != 0) return false;

        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnAdd.hit(mx, my)) { addFriend(); return true; }
        if (hit(mx, my, this.typeX, this.typeY, this.typeW, this.inputH)) {
            this.addType = switch (this.addType) {
                case OFFLINE -> FriendsManager.FriendType.ELYBY;
                case ELYBY -> FriendsManager.FriendType.OFFICIAL;
                case OFFICIAL -> FriendsManager.FriendType.OFFLINE;
            };
            return true;
        }

        int rightPad = this.maxScroll > 0.0 ? 8 : 0;
        if (mx >= this.panelX && mx < this.panelX + this.panelW - rightPad && my >= this.listTop && my < this.listBottom) {
            int idx = (int) ((my - this.listTop + this.scrollOffset) / STEP);
            int localY = (int) ((my - this.listTop + this.scrollOffset) % STEP);
            if (idx >= 0 && idx < this.rows.size() && localY <= ROW_H) {
                FriendRow r = this.rows.get(idx);
                if (r.delBtn.hit(mx, my)) {
                    FriendsManager.remove(r.entry);
                    this.status = "Removed " + r.username;
                    this.statusColor = PolyUI.TEXT_MUTED;
                    reloadRows();
                    return true;
                }
                if (r.joinBtn != null && r.joinBtn.hit(mx, my)) {
                    try {
                        ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(r.serverIp),
                                new ServerData(r.username, r.serverIp, ServerData.Type.OTHER), false, null);
                    } catch (Exception ignored) {
                        this.status = "Invalid server IP: " + r.serverIp;
                        this.statusColor = PolyUI.DANGER;
                    }
                    return true;
                }
                this.minecraft.keyboardHandler.setClipboard(r.username);
                this.status = "Copied username: " + r.username;
                this.statusColor = PolyUI.GREEN;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.maxScroll > 0.0 && mouseY >= this.listTop && mouseY <= this.listBottom) {
            this.scrollOffset -= scrollY * 26.0; recalcScroll(); return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if ((event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)
                && ((this.nameBox != null && this.nameBox.isFocused()) || (this.serverBox != null && this.serverBox.isFocused()))) {
            addFriend();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() { this.minecraft.gui.setScreen(this.parent); }

    private record FriendRow(
            FriendsManager.FriendEntry entry, String username, String serverIp,
            String glyph, String typeTag, int color, PolyUI.Btn joinBtn, PolyUI.Btn delBtn
    ) {}
}
