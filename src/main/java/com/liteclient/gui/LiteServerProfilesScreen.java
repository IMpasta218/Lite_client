package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.config.ProfileManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class LiteServerProfilesScreen extends Screen {
    private static final int HEADER_H = 38, FORM_H = 40, DOCK_H = 36, ROW_H = 28, GAP = 4, STEP = ROW_H + GAP;

    private final Screen parent;
    private final List<RuleRow> rows = new ArrayList<>();
    private final List<String> profileNames = new ArrayList<>();
    private List<String> savedIps = null;

    private EditBox ipBox;
    private String draftIp = "", pickedProfile = "", status = "Click any rule or saved server to edit its IP & profile";
    private int statusCol = PolyUI.TEXT_MUTED;
    private double scroll = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;

    private int panelX, panelW, headerY, formY, listTop, listBot, dockY, dockW, dockX;
    private int ipX, ipW, inputY;
    private final PolyUI.Btn btnProfCycle = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnSaveRule = new PolyUI.Btn("Bind", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);

    private record RuleRow(String ip, String profile, String sourceTag, boolean bound) {}

    public LiteServerProfilesScreen(Screen parent) {
        super(Component.literal("Server Auto-Profiles"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(30, this.width / 24));
        this.panelW = Math.min(500, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.formY = this.headerY + HEADER_H + 8;
        this.listTop = this.formY + FORM_H + 10;
        this.dockY = this.height - DOCK_H - 10;
        this.listBot = this.dockY - 8;
        this.dockW = Math.min(this.panelW, 140); this.dockX = (this.width - this.dockW) / 2;

        int iw = this.panelW - 16, profW = 104, saveW = 54, gap = 6;
        this.ipW = Math.max(90, iw - profW - saveW - gap * 2);
        this.ipX = this.panelX + 8;
        this.inputY = this.formY + 9;
        setRect(this.btnProfCycle, this.ipX + this.ipW + gap, this.inputY, profW, 22);
        setRect(this.btnSaveRule, this.btnProfCycle.x + profW + gap, this.inputY, saveW, 22);
        setRect(this.btnBack, this.dockX + 12, this.dockY + 6, this.dockW - 24, 24);

        if (this.savedIps == null) {
            this.savedIps = new ArrayList<>();
            try {
                ServerList sl = new ServerList(this.minecraft);
                sl.load();
                for (int i = 0; i < sl.size(); i++) {
                    ServerData sd = sl.get(i);
                    String n = ProfileManager.normalizeIp(sd.ip);
                    if (!n.isEmpty() && !this.savedIps.contains(n)) this.savedIps.add(n);
                }
            } catch (Throwable ignored) {}
        }

        String prev = this.ipBox != null ? this.ipBox.getValue() : this.draftIp;
        this.ipBox = new EditBox(this.font, this.ipX + 8, this.inputY + 7, Math.max(24, this.ipW - 14), 12, Component.literal("Server IP"));
        this.ipBox.setBordered(false); this.ipBox.setMaxLength(96); this.ipBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.ipBox.setHint(Component.literal("Server IP (e.g. hypixel.net)"));
        this.ipBox.setValue(prev == null ? "" : prev);
        this.ipBox.setResponder(v -> this.draftIp = v == null ? "" : v);
        this.addRenderableWidget(this.ipBox);

        reload();
    }

    private void reload() {
        this.profileNames.clear();
        this.profileNames.addAll(ProfileManager.listProfiles());
        if (this.pickedProfile.isEmpty() || !this.profileNames.contains(this.pickedProfile)) {
            this.pickedProfile = this.profileNames.isEmpty() ? "PvP" : this.profileNames.get(0);
        }
        this.rows.clear();
        Map<String, String> bound = LiteConfig.get().serverProfiles;
        for (Map.Entry<String, String> e : bound.entrySet()) {
            this.rows.add(new RuleRow(e.getKey(), e.getValue(), "Rule", true));
        }
        if (this.minecraft != null && this.minecraft.getCurrentServer() != null) {
            String cur = ProfileManager.normalizeIp(this.minecraft.getCurrentServer().ip);
            if (!cur.isEmpty() && !bound.containsKey(cur)) this.rows.add(new RuleRow(cur, "None", "Current", false));
        }
        if (this.savedIps != null) {
            for (String ip : this.savedIps) {
                if (!bound.containsKey(ip) && this.rows.stream().noneMatch(r -> r.ip().equals(ip))) {
                    this.rows.add(new RuleRow(ip, "None", "Saved", false));
                }
            }
        }
        int vh = Math.max(0, this.listBot - this.listTop);
        int ch = this.rows.isEmpty() ? 0 : this.rows.size() * STEP - GAP;
        this.maxScroll = Math.max(0.0, ch - vh);
        this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll));
    }

    private void saveRule() {
        String raw = this.ipBox != null ? this.ipBox.getValue() : this.draftIp;
        String ip = ProfileManager.normalizeIp(raw);
        if (ip.isEmpty()) { this.status = "Enter a valid server IP first"; this.statusCol = PolyUI.AMBER; return; }
        ProfileManager.setServerProfile(ip, this.pickedProfile);
        this.status = ip + " -> " + this.pickedProfile; this.statusCol = PolyUI.GREEN;
        reload();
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, PolyUI.GREEN);
        String ttl = "Server Profiles";
        g.text(this.font, ttl, this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        int stX = this.panelX + 22 + this.font.width(ttl) + 10;
        String st = this.font.plainSubstrByWidth(this.status, Math.max(40, this.panelX + this.panelW - stX - 10));
        g.text(this.font, st, this.panelX + this.panelW - this.font.width(st) - 10, this.headerY + 15, this.statusCol, false);

        PolyUI.drawCard(g, this.panelX, this.formY, this.panelW, FORM_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        PolyUI.drawCard(g, this.ipX, this.inputY, this.ipW, 22, 6, PolyUI.INPUT_BG, this.ipBox != null && this.ipBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        this.btnProfCycle.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, this.font.plainSubstrByWidth(this.pickedProfile, this.btnProfCycle.w - 10), this.btnProfCycle.x + this.btnProfCycle.w / 2, this.btnProfCycle.y + 7, PolyUI.SKY);
        this.btnSaveRule.draw(g, this.font, mx, my, true, dt);

        int rPad = this.maxScroll > 0 ? 8 : 0, cw = this.panelW - rPad, so = (int) this.scroll;
        g.enableScissor(this.panelX - 2, this.listTop - 2, this.panelX + this.panelW + 2, this.listBot + 2);
        if (this.rows.isEmpty()) {
            g.centeredText(this.font, "Enter any server IP above and click Bind", this.width / 2, this.listTop + (this.listBot - this.listTop) / 2 - 4, PolyUI.TEXT_DIM);
        } else {
            int first = Math.max(0, so / STEP);
            for (int i = first; i < this.rows.size(); i++) {
                int ry = this.listTop + i * STEP - so;
                if (ry > this.listBot) break;
                if (ry + ROW_H < this.listTop) continue;
                RuleRow r = this.rows.get(i);
                boolean hov = my >= this.listTop && my < this.listBot && hit(mx, my, this.panelX, ry, cw, ROW_H);
                PolyUI.drawCard(g, this.panelX, ry, cw, ROW_H, 6, r.bound() ? PolyUI.CARD_SELECTED : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), r.bound() ? PolyUI.GREEN : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), PolyUI.SHEEN, false);
                PolyUI.drawGlowDot(g, this.panelX + 8, ry + 11, r.bound() ? PolyUI.GREEN : PolyUI.TEXT_DIM);

                int right = this.panelX + cw - 6;
                if (r.bound()) {
                    int dx = right - 30;
                    boolean dh = hov && mx >= dx;
                    PolyUI.drawCard(g, dx, ry + 5, 30, 18, 4, dh ? PolyUI.DANGER : PolyUI.DANGER_BG, dh ? PolyUI.DANGER : PolyUI.DANGER_BORDER, 0, false);
                    g.centeredText(this.font, "Del", dx + 15, ry + 10, dh ? PolyUI.TEXT_PRIMARY : 0xFFF3A1AA);
                    right = dx - 6;
                }
                int pw = this.font.width(r.profile()) + 12;
                PolyUI.drawPill(g, this.font, right - pw, ry + 6, 16, r.profile(), r.bound() ? PolyUI.GREEN : PolyUI.TEXT_DIM, PolyUI.withAlpha(r.bound() ? PolyUI.GREEN : PolyUI.TEXT_DIM, 0x22), PolyUI.withAlpha(r.bound() ? PolyUI.GREEN : PolyUI.TEXT_DIM, 0x6A));
                int maxIp = Math.max(40, right - pw - this.panelX - 28);
                g.text(this.font, this.font.plainSubstrByWidth(r.ip() + " • " + r.sourceTag(), maxIp), this.panelX + 18, ry + 10, r.bound() ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, r.bound());
            }
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 4, this.listTop, this.listBot, this.scroll, this.maxScroll, this.rows.size() * STEP);

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        this.btnBack.draw(g, this.font, mx, my, true, dt);
        super.extractRenderState(g, mx, my, d);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, dbl)) return true;
        if (this.ipBox != null && !hit(mx, my, this.ipX, this.inputY, this.ipW, 22)) this.ipBox.setFocused(false);
        if (e.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnSaveRule.hit(mx, my)) { saveRule(); return true; }
        if (this.btnProfCycle.hit(mx, my) && !this.profileNames.isEmpty()) {
            this.pickedProfile = this.profileNames.get((this.profileNames.indexOf(this.pickedProfile) + 1) % this.profileNames.size());
            return true;
        }
        int rPad = this.maxScroll > 0 ? 8 : 0, cw = this.panelW - rPad, so = (int) this.scroll;
        if (my >= this.listTop && my < this.listBot && mx >= this.panelX && mx < this.panelX + cw) {
            int idx = (int) ((my - this.listTop + so) / STEP), ly = (int) ((my - this.listTop + so) % STEP);
            if (idx >= 0 && idx < this.rows.size() && ly <= ROW_H) {
                RuleRow r = this.rows.get(idx);
                if (r.bound() && mx >= this.panelX + cw - 36) {
                    ProfileManager.removeServerProfile(r.ip());
                    this.status = "Removed " + r.ip(); this.statusCol = PolyUI.TEXT_MUTED;
                    reload(); return true;
                }
                this.draftIp = r.ip();
                if (this.ipBox != null) { this.ipBox.setValue(r.ip()); this.ipBox.setFocused(true); }
                if (r.bound() && this.profileNames.contains(r.profile())) this.pickedProfile = r.profile();
                this.status = "Editing " + r.ip() + " (pick profile & click Bind)"; this.statusCol = PolyUI.SKY;
                return true;
            }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.maxScroll > 0.0 && my >= this.listTop && my < this.listBot) { this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll - sy * 24.0)); return true; }
        return super.mouseScrolled(mx, my, sx, sy);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if ((e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) && this.ipBox != null && this.ipBox.isFocused()) { saveRule(); return true; }
        return super.keyPressed(e);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { this.minecraft.gui.setScreen(this.parent); }
}
