package com.liteclient.gui;

import com.liteclient.auth.AccountManager;
import com.liteclient.config.LiteConfig;
import com.liteclient.skin.ElyBySkinManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class AccountSwitcherScreen extends Screen {
    private enum ModeTab { OFFLINE, ELYBY, OFFICIAL }

    private static final int HEADER_H = 38;
    private static final int STATUS_H = 22;
    private static final int TAB_H = 26;
    private static final int DOCK_H = 38;
    private static final int ROW_H = 38;
    private static final int ROW_GAP = 5;
    private static final int STEP = ROW_H + ROW_GAP;

    private final Screen parent;
    private final List<AccountRow> rows = new ArrayList<>();
    private ModeTab modeTab = ModeTab.OFFLINE;

    private volatile String status = "Choose Offline, Ely.by (with skin), or Official Microsoft";
    private volatile int statusColor = PolyUI.TEXT_MUTED;

    private EditBox offBox, elyUserBox, elyPassBox;
    private double scrollOffset = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;

    private int padX, panelX, panelW, headerY, statusY, tabY, formY, formH, listTop, listBottom, dockX, dockY, dockW;
    private int tabW, tabGap = 6;
    private final int[] tabX = new int[3];
    private final float[] tabHover = new float[3];
    private int offX, offY, offW, elyUX, elyUY, elyUW, elyPX, elyPY, elyPW;

    private final PolyUI.Btn btnUseOffline = new PolyUI.Btn("Use Offline", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnElyLogin = new PolyUI.Btn("+ Add / Login Ely.by", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnRefreshSkin = new PolyUI.Btn("Refresh Skin", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnMsLogin = new PolyUI.Btn("+ Login Official Microsoft Account", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);

    public AccountSwitcherScreen(Screen parent) {
        super(Component.literal("Account Switcher"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.padX = Math.max(12, Math.min(36, this.width / 22));
        this.panelW = Math.min(410, this.width - this.padX * 2);
        this.panelX = (this.width - this.panelW) / 2;

        this.headerY = 10;
        this.statusY = this.headerY + HEADER_H + 6;
        this.tabY = this.statusY + STATUS_H + 8;
        this.tabW = (this.panelW - this.tabGap * 2) / 3;
        for (int i = 0; i < 3; i++) this.tabX[i] = this.panelX + i * (this.tabW + this.tabGap);

        this.formY = this.tabY + TAB_H + 8;
        this.formH = switch (this.modeTab) {
            case OFFLINE -> 40;
            case ELYBY -> 92;
            case OFFICIAL -> 42;
        };

        this.listTop = this.formY + this.formH + 10;
        this.dockY = this.height - DOCK_H - 10;
        this.listBottom = this.dockY - 10;

        this.offBox = null;
        this.elyUserBox = null;
        this.elyPassBox = null;

        int ix = this.panelX + 10, iw = this.panelW - 20;
        switch (this.modeTab) {
            case OFFLINE -> {
                int useW = 86;
                this.offX = ix; this.offY = this.formY + 9; this.offW = iw - useW - 6;
                this.offBox = makeInput(this.offX + 8, this.offY + 7, this.offW - 14, 16, "Offline username (3-16 chars)");
                this.addRenderableWidget(this.offBox);
                setRect(this.btnUseOffline, this.offX + this.offW + 6, this.offY, useW, 22);
            }
            case ELYBY -> {
                this.elyUX = ix; this.elyUY = this.formY + 9; this.elyUW = iw;
                this.elyUserBox = makeInput(this.elyUX + 8, this.elyUY + 7, this.elyUW - 14, 96, "Ely.by email or username");
                this.addRenderableWidget(this.elyUserBox);

                this.elyPX = ix; this.elyPY = this.formY + 36; this.elyPW = iw;
                this.elyPassBox = makeInput(this.elyPX + 8, this.elyPY + 7, this.elyPW - 14, 128, "Password (leave empty for skin-only)");
                this.addRenderableWidget(this.elyPassBox);

                int refW = 88;
                setRect(this.btnElyLogin, ix, this.formY + 63, iw - refW - 6, 22);
                setRect(this.btnRefreshSkin, ix + iw - refW, this.formY + 63, refW, 22);
            }
            case OFFICIAL -> setRect(this.btnMsLogin, ix, this.formY + 9, iw, 24);
        }

        this.dockW = Math.min(this.panelW, 140);
        this.dockX = (this.width - this.dockW) / 2;
        setRect(this.btnBack, this.dockX + 12, this.dockY + 7, this.dockW - 24, 24);

        reloadRows();
    }

    private EditBox makeInput(int x, int y, int w, int maxLen, String hint) {
        EditBox box = new EditBox(this.font, x, y, Math.max(24, w), 12, Component.literal(hint));
        box.setBordered(false);
        box.setMaxLength(maxLen);
        box.setTextColor(PolyUI.TEXT_PRIMARY);
        box.setHint(Component.literal(hint));
        return box;
    }

    private void reloadRows() {
        this.rows.clear();
        String curName = this.minecraft.getUser().getName();
        AccountManager.AccountType curType = AccountManager.getCurrentType();
        for (AccountManager.SavedAccount acc : AccountManager.getAccounts()) {
            String name = acc.username() == null || acc.username().isEmpty() ? "?" : acc.username();
            String tag = typeLabel(acc.type());
            int col = typeColor(acc.type());
            boolean active = acc.type() == curType && name.equalsIgnoreCase(curName);
            this.rows.add(new AccountRow(acc, name, String.valueOf(Character.toUpperCase(name.charAt(0))), tag, col, active, new PolyUI.Btn("Del", PolyUI.Btn.DANGER_STYLE)));
        }
        recalcScroll();
    }

    private void recalcScroll() {
        int viewH = Math.max(0, this.listBottom - this.listTop);
        int contentH = this.rows.isEmpty() ? 0 : this.rows.size() * STEP - ROW_GAP;
        this.maxScroll = Math.max(0.0, contentH - viewH);
        if (this.scrollOffset > this.maxScroll) this.scrollOffset = this.maxScroll;
        if (this.scrollOffset < 0.0) this.scrollOffset = 0.0;
    }

    private void submitOffline() {
        if (this.offBox == null) return;
        String name = this.offBox.getValue().trim();
        if (AccountManager.isValidUsername(name)) {
            AccountManager.addAndUseOffline(name);
            this.minecraft.gui.setScreen(new LiteTitleScreen());
        } else {
            this.status = "Use 3-16 characters (letters, numbers, or _).";
            this.statusColor = PolyUI.AMBER;
        }
    }

    private void submitElyBy() {
        if (this.elyUserBox == null) return;
        String login = this.elyUserBox.getValue().trim();
        if (login.isEmpty()) {
            this.status = "Enter your Ely.by email or username.";
            this.statusColor = PolyUI.AMBER;
            return;
        }
        String pass = this.elyPassBox != null ? this.elyPassBox.getValue() : "";
        this.status = "Connecting to Ely.by...";
        this.statusColor = PolyUI.SKY;
        AccountManager.loginElyByAsync(login, pass)
                .thenAccept(acc -> this.minecraft.execute(() -> this.minecraft.gui.setScreen(new LiteTitleScreen())))
                .exceptionally(ex -> {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    this.status = c.getMessage() != null ? c.getMessage() : "Ely.by login failed.";
                    this.statusColor = PolyUI.DANGER;
                    return null;
                });
    }

    private static String typeLabel(AccountManager.AccountType t) {
        return switch (t) { case OFFICIAL -> "Official"; case ELYBY -> "Ely.by"; case OFFLINE -> "Offline"; };
    }

    private static int typeColor(AccountManager.AccountType t) {
        return switch (t) { case OFFICIAL -> PolyUI.GREEN; case ELYBY -> PolyUI.VIOLET; case OFFLINE -> PolyUI.AMBER; };
    }

    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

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
        int curCol = typeColor(AccountManager.getCurrentType());
        PolyUI.drawCard(g, this.panelX, this.headerY, this.panelW, HEADER_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + (HEADER_H - 5) / 2, curCol);
        g.text(this.font, "Account Switcher", this.panelX + 22, this.headerY + (HEADER_H - 8) / 2, PolyUI.TEXT_PRIMARY, true);

        String curLabel = this.font.plainSubstrByWidth(this.minecraft.getUser().getName(), Math.max(40, this.panelW / 2 - 20));
        int pillW = this.font.width(curLabel) + 12;
        PolyUI.drawPill(g, this.font, this.panelX + this.panelW - pillW - 10, this.headerY + (HEADER_H - 16) / 2, 16, curLabel, curCol, PolyUI.withAlpha(curCol, 0x22), PolyUI.withAlpha(curCol, 0x70));

        // Status banner pill
        PolyUI.drawCard(g, this.panelX, this.statusY, this.panelW, STATUS_H, 6, PolyUI.INPUT_BG, PolyUI.BORDER, 0, false);
        String stDraw = this.font.plainSubstrByWidth(this.status, this.panelW - 18);
        g.centeredText(this.font, stDraw, this.width / 2, this.statusY + 7, this.statusColor);

        // Mode tabs
        String[] labels = {"Offline", "Ely.by", "Official"};
        int[] cols = {PolyUI.AMBER, PolyUI.VIOLET, PolyUI.GREEN};
        for (int i = 0; i < 3; i++) {
            boolean active = this.modeTab.ordinal() == i;
            boolean hov = hit(mouseX, mouseY, this.tabX[i], this.tabY, this.tabW, TAB_H);
            this.tabHover[i] += ((hov ? 1.0f : 0.0f) - this.tabHover[i]) * Math.min(1.0f, dt * 14.0f);
            int bg = active ? PolyUI.withAlpha(cols[i], 0x28) : PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.tabHover[i]);
            int bd = active ? cols[i] : PolyUI.lerpColor(PolyUI.BORDER, PolyUI.BORDER_HOVER, this.tabHover[i]);
            PolyUI.drawCard(g, this.tabX[i], this.tabY, this.tabW, TAB_H, 6, bg, bd, active ? PolyUI.SHEEN_BRIGHT : PolyUI.SHEEN, false);
            int lw = this.font.width(labels[i]);
            int lx = this.tabX[i] + (this.tabW - lw) / 2 + 4;
            PolyUI.drawGlowDot(g, lx - 10, this.tabY + (TAB_H - 5) / 2, active ? cols[i] : PolyUI.TEXT_DIM);
            g.text(this.font, labels[i], lx, this.tabY + (TAB_H - 8) / 2, active ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, active);
        }

        // Auth form card
        PolyUI.drawCard(g, this.panelX, this.formY, this.panelW, this.formH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        switch (this.modeTab) {
            case OFFLINE -> {
                boolean f = this.offBox != null && this.offBox.isFocused();
                PolyUI.drawCard(g, this.offX, this.offY, this.offW, 22, 6, PolyUI.INPUT_BG, f ? PolyUI.AMBER : PolyUI.BORDER, 0, false);
                this.btnUseOffline.draw(g, this.font, mouseX, mouseY, true, dt);
            }
            case ELYBY -> {
                boolean uf = this.elyUserBox != null && this.elyUserBox.isFocused();
                boolean pf = this.elyPassBox != null && this.elyPassBox.isFocused();
                PolyUI.drawCard(g, this.elyUX, this.elyUY, this.elyUW, 22, 6, PolyUI.INPUT_BG, uf ? PolyUI.VIOLET : PolyUI.BORDER, 0, false);
                PolyUI.drawCard(g, this.elyPX, this.elyPY, this.elyPW, 22, 6, PolyUI.INPUT_BG, pf ? PolyUI.VIOLET : PolyUI.BORDER, 0, false);
                this.btnElyLogin.draw(g, this.font, mouseX, mouseY, true, dt);
                this.btnRefreshSkin.draw(g, this.font, mouseX, mouseY, true, dt);
            }
            case OFFICIAL -> this.btnMsLogin.draw(g, this.font, mouseX, mouseY, true, dt);
        }

        // Scrollable saved accounts list
        int rightPad = this.maxScroll > 0.0 ? 8 : 0;
        int cardW = Math.max(80, this.panelW - rightPad);

        g.enableScissor(this.panelX - 2, this.listTop - 2, this.panelX + this.panelW + 2, this.listBottom + 2);
        if (this.rows.isEmpty()) {
            g.centeredText(this.font, "No saved accounts yet", this.width / 2, this.listTop + (this.listBottom - this.listTop) / 2 - 4, PolyUI.TEXT_DIM);
        } else {
            int firstIdx = Math.max(0, (int) (this.scrollOffset / STEP));
            for (int i = firstIdx; i < this.rows.size(); i++) {
                int ry = this.listTop + i * STEP - (int) this.scrollOffset;
                if (ry > this.listBottom) break;
                if (ry + ROW_H < this.listTop) continue;

                AccountRow r = this.rows.get(i);
                boolean hov = hit(mouseX, mouseY, this.panelX, ry, cardW, ROW_H) && mouseY >= this.listTop && mouseY < this.listBottom;
                int bg = r.active ? PolyUI.CARD_SELECTED : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG);
                int bd = r.active ? r.color : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER);
                PolyUI.drawCard(g, this.panelX, ry, cardW, ROW_H, 6, bg, bd, r.active ? PolyUI.SHEEN_BRIGHT : PolyUI.SHEEN, r.active);
                if (r.active) PolyUI.roundedFill(g, this.panelX + 4, ry + 10, 3, ROW_H - 20, 1, r.color);

                int ex = this.panelX + (r.active ? 11 : 8);
                PolyUI.drawCard(g, ex, ry + 6, 26, 26, 6, PolyUI.withAlpha(r.color, 0x24), PolyUI.withAlpha(r.color, 0x7A), 0, false);
                g.centeredText(this.font, r.glyph, ex + 13, ry + 15, r.color);

                r.delBtn.x = this.panelX + cardW - 42; r.delBtn.y = ry + 8; r.delBtn.w = 36; r.delBtn.h = 22;
                r.delBtn.draw(g, this.font, mouseX, mouseY, mouseY >= this.listTop && mouseY < this.listBottom, dt);

                int rightEdge = r.delBtn.x - 8;
                if (r.active) {
                    int apW = this.font.width("Active") + 12;
                    PolyUI.drawPill(g, this.font, rightEdge - apW, ry + 11, 16, "Active", r.color, PolyUI.withAlpha(r.color, 0x22), PolyUI.withAlpha(r.color, 0x72));
                    rightEdge -= apW + 8;
                }

                int tx = ex + 34;
                int tagW = this.font.width(r.tag) + 12;
                String nameDraw = this.font.plainSubstrByWidth(r.username, Math.max(30, rightEdge - tx - tagW - 10));
                g.text(this.font, nameDraw, tx, ry + 10, PolyUI.TEXT_PRIMARY, true);
                PolyUI.drawPill(g, this.font, tx + this.font.width(nameDraw) + 6, ry + 11, 15, r.tag, r.color, PolyUI.withAlpha(r.color, 0x1E), PolyUI.withAlpha(r.color, 0x6A));
                g.text(this.font, r.active ? "Currently signed in" : "Click to switch", tx, ry + 23, PolyUI.TEXT_DIM, false);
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

        if (this.offBox != null && !hit(mx, my, this.offX, this.offY, this.offW, 22)) this.offBox.setFocused(false);
        if (this.elyUserBox != null && !hit(mx, my, this.elyUX, this.elyUY, this.elyUW, 22)) this.elyUserBox.setFocused(false);
        if (this.elyPassBox != null && !hit(mx, my, this.elyPX, this.elyPY, this.elyPW, 22)) this.elyPassBox.setFocused(false);
        if (event.button() != 0) return false;

        if (this.btnBack.hit(mx, my)) { onClose(); return true; }

        for (int i = 0; i < 3; i++) {
            if (hit(mx, my, this.tabX[i], this.tabY, this.tabW, TAB_H)) {
                this.modeTab = ModeTab.values()[i];
                this.status = switch (this.modeTab) {
                    case OFFLINE -> "Non-official offline account (3-16 chars)";
                    case ELYBY -> "Ely.by login or username-only for Ely.by skin";
                    case OFFICIAL -> "Official Microsoft Account (Device Code)";
                };
                this.statusColor = PolyUI.TEXT_MUTED;
                this.rebuildWidgets();
                return true;
            }
        }

        if (this.modeTab == ModeTab.OFFLINE && this.btnUseOffline.hit(mx, my)) { submitOffline(); return true; }
        if (this.modeTab == ModeTab.ELYBY) {
            if (this.btnElyLogin.hit(mx, my)) { submitElyBy(); return true; }
            if (this.btnRefreshSkin.hit(mx, my)) {
                ElyBySkinManager.clearCache();
                String target = (this.elyUserBox != null && !this.elyUserBox.getValue().isBlank())
                        ? this.elyUserBox.getValue().trim() : this.minecraft.getUser().getName();
                ElyBySkinManager.prefetch(target);
                this.status = "Refreshing Ely.by skin for " + target + "...";
                this.statusColor = PolyUI.SKY;
                return true;
            }
        }
        if (this.modeTab == ModeTab.OFFICIAL && this.btnMsLogin.hit(mx, my)) {
            this.status = "Starting Microsoft Device Code login...";
            this.statusColor = PolyUI.SKY;
            AccountManager.loginMicrosoftAsync(msg -> { this.status = msg; this.statusColor = PolyUI.SKY; })
                    .thenAccept(acc -> this.minecraft.execute(() -> this.minecraft.gui.setScreen(new LiteTitleScreen())))
                    .exceptionally(ex -> {
                        Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                        this.status = c.getMessage() != null ? c.getMessage() : "Microsoft login failed.";
                        this.statusColor = PolyUI.DANGER;
                        return null;
                    });
            return true;
        }

        int rightPad = this.maxScroll > 0.0 ? 8 : 0;
        if (mx >= this.panelX && mx < this.panelX + this.panelW - rightPad && my >= this.listTop && my < this.listBottom) {
            int idx = (int) ((my - this.listTop + this.scrollOffset) / STEP);
            int localY = (int) ((my - this.listTop + this.scrollOffset) % STEP);
            if (idx >= 0 && idx < this.rows.size() && localY <= ROW_H) {
                AccountRow r = this.rows.get(idx);
                if (r.delBtn.hit(mx, my)) {
                    AccountManager.remove(r.account);
                    this.status = "Removed " + r.username;
                    this.statusColor = PolyUI.TEXT_MUTED;
                    reloadRows();
                    return true;
                }
                AccountManager.switchTo(r.account);
                this.minecraft.gui.setScreen(new LiteTitleScreen());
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
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
            if (this.modeTab == ModeTab.OFFLINE && this.offBox != null && this.offBox.isFocused()) { submitOffline(); return true; }
            if (this.modeTab == ModeTab.ELYBY && ((this.elyUserBox != null && this.elyUserBox.isFocused()) || (this.elyPassBox != null && this.elyPassBox.isFocused()))) { submitElyBy(); return true; }
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() { this.minecraft.gui.setScreen(this.parent); }

    private record AccountRow(AccountManager.SavedAccount account, String username, String glyph, String tag, int color, boolean active, PolyUI.Btn delBtn) {}
}
