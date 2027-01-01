package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.script.LiteScriptEngine;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class LiteScriptsScreen extends Screen {
    private static final int HEADER_H = 36, DOCK_H = 36, ROW_H = 24, GAP = 4, STEP = ROW_H + GAP, LINE_H = 12;
    private static final Set<String> KW = Set.of("onTick", "onHud", "onChat", "onKey", "onJoin", "onDeath", "if", "else", "while", "let", "return", "true", "false");

    private final Screen parent;
    private final List<String> lines = new ArrayList<>();
    private LiteScriptEngine.ScriptEntry active = null;
    private EditBox nameBox;
    private int curLine = 0, curCol = 0, scrollLine = 0, listScroll = 0, tmplIdx = 0;
    private boolean showDocs = false;
    private String statusMsg = "";
    private long lastFrameNs = 0L;

    private int panelX, panelW, headerY, bodyY, bodyH, dockY, leftW, edX, edY, edW, edH, nameX, nameW;
    private final PolyUI.Btn btnNew = new PolyUI.Btn("+ New", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnTmpl = new PolyUI.Btn("Template", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDel = new PolyUI.Btn("Del", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnDocs = new PolyUI.Btn("Docs", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnRun = new PolyUI.Btn("Run Once", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnSave = new PolyUI.Btn("Save & Compile", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);

    public LiteScriptsScreen(Screen parent) { super(Component.literal("LiteScripts")); this.parent = parent; }

    @Override
    protected void init() {
        int padX = Math.max(10, Math.min(24, this.width / 28));
        this.panelW = Math.min(610, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 8; this.bodyY = this.headerY + HEADER_H + 6;
        this.dockY = this.height - DOCK_H - 8;
        this.bodyH = Math.max(120, this.dockY - 6 - this.bodyY);
        this.leftW = Math.min(156, Math.max(118, this.panelW / 4));

        setRect(this.btnBack, this.panelX + this.panelW - 56, this.headerY + 7, 48, 22);
        setRect(this.btnDocs, this.btnBack.x - 52, this.headerY + 7, 46, 22);

        setRect(this.btnNew, this.panelX + 6, this.bodyY + 6, (this.leftW - 16) / 2, 20);
        setRect(this.btnTmpl, this.btnNew.x + this.btnNew.w + 4, this.bodyY + 6, (this.leftW - 16) / 2, 20);
        setRect(this.btnDel, this.panelX + 6, this.bodyY + this.bodyH - 26, this.leftW - 12, 20);

        this.edX = this.panelX + this.leftW + 6;
        this.edW = this.panelW - this.leftW - 6;
        this.nameX = this.edX + 6; this.nameW = Math.min(150, this.edW / 3);
        this.edY = this.bodyY + 32; this.edH = this.bodyH - 38;

        this.nameBox = new EditBox(this.font, this.nameX + 6, this.bodyY + 11, Math.max(30, this.nameW - 12), 12, Component.literal("Name"));
        this.nameBox.setBordered(false); this.nameBox.setMaxLength(28); this.nameBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.addRenderableWidget(this.nameBox);

        int bx = this.panelX + this.panelW - 6;
        setRect(this.btnSave, bx - 96, this.dockY + 6, 96, 24);
        setRect(this.btnRun, this.btnSave.x - 74, this.dockY + 6, 68, 24);

        List<LiteScriptEngine.ScriptEntry> all = LiteScriptEngine.list();
        if (this.active == null && !all.isEmpty()) selectScript(all.get(0));
        else if (this.active != null) selectScript(this.active);
    }

    private void selectScript(LiteScriptEngine.ScriptEntry se) {
        this.active = se;
        this.lines.clear();
        if (se != null) {
            for (String l : se.source.split("\n", -1)) this.lines.add(l);
            if (this.nameBox != null) this.nameBox.setValue(se.name);
        }
        if (this.lines.isEmpty()) this.lines.add("");
        this.curLine = 0; this.curCol = 0; this.scrollLine = 0;
    }

    private String collectSource() { return String.join("\n", this.lines); }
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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 15, PolyUI.VIOLET);
        g.text(this.font, "LiteScripts IDE", this.panelX + 22, this.headerY + 14, PolyUI.TEXT_PRIMARY, true);
        this.btnDocs.draw(g, this.font, mx, my, !this.showDocs, dt);
        this.btnBack.draw(g, this.font, mx, my, !this.showDocs, dt);

        // Left script list card
        PolyUI.drawCard(g, this.panelX, this.bodyY, this.leftW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        this.btnNew.draw(g, this.font, mx, my, !this.showDocs, dt);
        this.btnTmpl.draw(g, this.font, mx, my, !this.showDocs, dt);
        this.btnDel.enabled = this.active != null;
        this.btnDel.draw(g, this.font, mx, my, !this.showDocs, dt);

        List<LiteScriptEngine.ScriptEntry> all = LiteScriptEngine.list();
        int lTop = this.bodyY + 32, lBot = this.bodyY + this.bodyH - 32;
        g.enableScissor(this.panelX + 4, lTop, this.panelX + this.leftW - 4, lBot);
        for (int i = 0; i < all.size(); i++) {
            int ry = lTop + i * STEP - this.listScroll;
            if (ry > lBot || ry + ROW_H < lTop) continue;
            LiteScriptEngine.ScriptEntry se = all.get(i);
            boolean sel = se == this.active, hov = !this.showDocs && hit(mx, my, this.panelX + 6, ry, this.leftW - 12, ROW_H);
            PolyUI.drawCard(g, this.panelX + 6, ry, this.leftW - 12, ROW_H, 5, sel ? PolyUI.CARD_SELECTED : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), sel ? PolyUI.ACCENT : (!se.error.isEmpty() ? PolyUI.DANGER : PolyUI.BORDER), 0, false);
            int sx = this.panelX + this.leftW - 34, sy = ry + 6;
            PolyUI.roundedFill(g, sx, sy, 22, 12, 6, se.enabled ? PolyUI.GREEN : PolyUI.INPUT_BG);
            PolyUI.roundedOutline(g, sx, sy, 22, 12, 6, se.enabled ? PolyUI.GREEN : PolyUI.BORDER_HOVER);
            PolyUI.roundedFill(g, sx + (se.enabled ? 12 : 2), sy + 2, 8, 8, 4, se.enabled ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
            g.text(this.font, this.font.plainSubstrByWidth(se.name, Math.max(20, sx - this.panelX - 14)), this.panelX + 11, ry + 8, sel ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, sel);
        }
        g.disableScissor();

        // Right code editor card
        PolyUI.drawCard(g, this.edX, this.bodyY, this.edW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, false);
        PolyUI.drawCard(g, this.nameX, this.bodyY + 6, this.nameW, 20, 5, PolyUI.INPUT_BG, this.nameBox != null && this.nameBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        String st = this.active == null ? "No script" : (!this.active.error.isEmpty() ? this.active.error : (this.statusMsg.isEmpty() ? "Compiled OK ✔" : this.statusMsg));
        int stCol = (this.active != null && !this.active.error.isEmpty()) ? PolyUI.DANGER : PolyUI.GREEN;
        int stX = this.nameX + this.nameW + 8;
        g.text(this.font, this.font.plainSubstrByWidth(st, Math.max(30, this.edX + this.edW - stX - 8)), stX, this.bodyY + 12, stCol, false);

        PolyUI.drawCard(g, this.edX + 6, this.edY, this.edW - 12, this.edH, 6, PolyUI.INPUT_BG, (this.nameBox == null || !this.nameBox.isFocused()) ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        int gutterW = 24, codeX = this.edX + 8 + gutterW, codeY = this.edY + 6;
        g.fill(this.edX + 6 + gutterW, this.edY + 2, this.edX + 7 + gutterW, this.edY + this.edH - 2, PolyUI.BORDER);

        int visRows = Math.max(1, (this.edH - 12) / LINE_H);
        this.scrollLine = Math.max(0, Math.min(Math.max(0, this.lines.size() - visRows), this.scrollLine));
        g.enableScissor(this.edX + 7, this.edY + 2, this.edX + this.edW - 7, this.edY + this.edH - 2);
        for (int r = 0; r < visRows && (r + this.scrollLine) < this.lines.size(); r++) {
            int ln = r + this.scrollLine, ry = codeY + r * LINE_H;
            if (ln == this.curLine) g.fill(this.edX + 7 + gutterW, ry - 1, this.edX + this.edW - 7, ry + LINE_H - 1, 0x22FFFFFF);
            g.text(this.font, String.valueOf(ln + 1), this.edX + 10, ry + 1, ln == this.curLine ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM, false);
            drawSyntaxLine(g, this.lines.get(ln), codeX, ry + 1);
            if (ln == this.curLine && (this.nameBox == null || !this.nameBox.isFocused()) && ((System.currentTimeMillis() / 500L) & 1L) == 0L) {
                String before = this.lines.get(ln).substring(0, Math.min(this.curCol, this.lines.get(ln).length()));
                int cx = codeX + this.font.width(before);
                g.fill(cx, ry, cx + 1, ry + 10, PolyUI.TEXT_PRIMARY);
            }
        }
        g.disableScissor();

        PolyUI.drawCard(g, this.panelX, this.dockY, this.panelW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, false);
        g.text(this.font, "Ctrl+S Save • Ctrl+V Paste • Tab Indent", this.panelX + 10, this.dockY + 14, PolyUI.TEXT_DIM, false);
        this.btnRun.draw(g, this.font, mx, my, !this.showDocs, dt);
        this.btnSave.draw(g, this.font, mx, my, !this.showDocs, dt);
        super.extractRenderState(g, mx, my, d);

        if (this.showDocs) {
            int mw = Math.min(440, this.panelW - 20), mh = 186, x = (this.width - mw) / 2, y = (this.height - mh) / 2;
            g.fill(0, 0, this.width, this.height, 0xB805070C);
            PolyUI.drawCard(g, x, y, mw, mh, 8, PolyUI.SURFACE, PolyUI.VIOLET, PolyUI.SHEEN, true);
            g.centeredText(this.font, "LiteScripts Reference", x + mw / 2, y + 12, PolyUI.VIOLET);
            String[] doc = {
                "Events: onTick {}  onHud(\"Name\") { return txt }  onJoin {}  onDeath {}",
                "        onChat(\"match\") {}  onKey(\"G\") {}",
                "Vars:   hp maxHp food armor xpLevel fps ping tps cps lmb rmb combo",
                "        x y z yaw pitch speed sprinting sneaking onFire inWater",
                "        player server biome dimension ticks chat",
                "Calls:  msg(s) say(s) cmd(s) toast(t, s) cooldown(k, ticks) clearChat()",
                "        playMcTrack(name) setTheme(\"#RRGGBB\") round(n) random(n)",
                "Flow:   let x = 0   if (cond) {} else {}   while (cond) {}"
            };
            for (int i = 0; i < doc.length; i++) g.text(this.font, this.font.plainSubstrByWidth(doc[i], mw - 20), x + 10, y + 32 + i * 16, i % 2 == 0 ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
            g.centeredText(this.font, "Click anywhere or press ESC to close", x + mw / 2, y + mh - 16, PolyUI.ACCENT_HOVER);
        }
    }

    private void drawSyntaxLine(GuiGraphicsExtractor g, String line, int x, int y) {
        int cmt = line.indexOf("//");
        String code = cmt >= 0 ? line.substring(0, cmt) : line;
        int cx = x, i = 0, n = code.length();
        while (i < n) {
            char ch = code.charAt(i);
            if (ch == '"') {
                int end = i + 1; while (end < n && code.charAt(end) != '"') { if (code.charAt(end) == '\\') end++; end++; }
                if (end < n) end++;
                String s = code.substring(i, Math.min(n, end));
                g.text(this.font, s, cx, y, PolyUI.GREEN, false); cx += this.font.width(s); i = end; continue;
            }
            if (Character.isLetter(ch) || ch == '_') {
                int e = i; while (e < n && (Character.isLetterOrDigit(code.charAt(e)) || code.charAt(e) == '_')) e++;
                String w = code.substring(i, e);
                g.text(this.font, w, cx, y, KW.contains(w) ? PolyUI.VIOLET : PolyUI.TEXT_PRIMARY, false);
                cx += this.font.width(w); i = e; continue;
            }
            if (Character.isDigit(ch)) {
                int e = i; while (e < n && (Character.isDigit(code.charAt(e)) || code.charAt(e) == '.')) e++;
                String num = code.substring(i, e);
                g.text(this.font, num, cx, y, PolyUI.AMBER, false); cx += this.font.width(num); i = e; continue;
            }
            String one = String.valueOf(ch);
            g.text(this.font, one, cx, y, PolyUI.TEXT_MUTED, false); cx += this.font.width(one); i++;
        }
        if (cmt >= 0) g.text(this.font, line.substring(cmt), cx, y, PolyUI.TEXT_DIM, false);
    }

    private void ensureCursorVisible() {
        int vis = Math.max(1, (this.edH - 12) / LINE_H);
        if (this.curLine < this.scrollLine) this.scrollLine = this.curLine;
        else if (this.curLine >= this.scrollLine + vis) this.scrollLine = this.curLine - vis + 1;
    }

    private void insertText(String txt) {
        if (this.active == null || txt == null || txt.isEmpty()) return;
        String norm = txt.replace("\r", "");
        String cur = this.lines.get(this.curLine);
        int c = Math.min(this.curCol, cur.length());
        String before = cur.substring(0, c), after = cur.substring(c);
        String[] parts = norm.split("\n", -1);
        if (parts.length == 1) {
            this.lines.set(this.curLine, before + parts[0] + after);
            this.curCol = c + parts[0].length();
        } else {
            this.lines.set(this.curLine, before + parts[0]);
            for (int i = 1; i < parts.length - 1; i++) this.lines.add(this.curLine + i, parts[i]);
            this.lines.add(this.curLine + parts.length - 1, parts[parts.length - 1] + after);
            this.curLine += parts.length - 1;
            this.curCol = parts[parts.length - 1].length();
        }
        ensureCursorVisible();
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (this.showDocs) { this.showDocs = false; return true; }
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, dbl)) return true;
        if (this.nameBox != null && !hit(mx, my, this.nameX, this.bodyY + 6, this.nameW, 20)) this.nameBox.setFocused(false);
        if (e.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (this.btnDocs.hit(mx, my)) { this.showDocs = true; return true; }
        if (this.btnNew.hit(mx, my)) { selectScript(LiteScriptEngine.createNew("Script" + (LiteScriptEngine.list().size() + 1), LiteScriptEngine.template(this.tmplIdx))); this.statusMsg = "Created!"; return true; }
        if (this.btnTmpl.hit(mx, my)) { this.tmplIdx = (this.tmplIdx + 1) % 4; selectScript(LiteScriptEngine.createNew("Template" + (this.tmplIdx + 1), LiteScriptEngine.template(this.tmplIdx))); this.statusMsg = "Added template"; return true; }
        if (this.btnDel.enabled && this.btnDel.hit(mx, my)) { LiteScriptEngine.delete(this.active); List<LiteScriptEngine.ScriptEntry> all = LiteScriptEngine.list(); selectScript(all.isEmpty() ? null : all.get(0)); return true; }
        if (this.btnSave.hit(mx, my) && this.active != null) { LiteScriptEngine.saveScript(this.active, this.nameBox != null ? this.nameBox.getValue() : this.active.name, collectSource()); this.statusMsg = this.active.error.isEmpty() ? "Saved & Compiled ✔" : ""; return true; }
        if (this.btnRun.hit(mx, my) && this.active != null) { LiteScriptEngine.saveScript(this.active, this.nameBox != null ? this.nameBox.getValue() : this.active.name, collectSource()); LiteScriptEngine.runTopOnce(this.minecraft, this.active); this.statusMsg = "Ran top-level"; return true; }

        int lTop = this.bodyY + 32, lBot = this.bodyY + this.bodyH - 32;
        if (mx >= this.panelX + 6 && mx < this.panelX + this.leftW - 6 && my >= lTop && my < lBot) {
            int idx = (int) ((my - lTop + this.listScroll) / STEP);
            List<LiteScriptEngine.ScriptEntry> all = LiteScriptEngine.list();
            if (idx >= 0 && idx < all.size()) {
                LiteScriptEngine.ScriptEntry se = all.get(idx);
                if (mx >= this.panelX + this.leftW - 36) LiteScriptEngine.toggle(se);
                else selectScript(se);
                return true;
            }
        }
        if (this.active != null && hit(mx, my, this.edX + 6, this.edY, this.edW - 12, this.edH)) {
            int row = Math.max(0, Math.min(this.lines.size() - 1, this.scrollLine + (int) ((my - (this.edY + 6)) / LINE_H)));
            String line = this.lines.get(row);
            int targetX = (int) mx - (this.edX + 32), best = 0;
            for (int c = 0; c <= line.length(); c++) if (this.font.width(line.substring(0, c)) <= targetX + 3) best = c;
            this.curLine = row; this.curCol = best;
            return true;
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!this.showDocs && mx < this.edX) {
            int maxL = Math.max(0, LiteScriptEngine.list().size() * STEP - (this.bodyH - 64));
            this.listScroll = Math.max(0, Math.min(maxL, this.listScroll + (sy > 0 ? -20 : 20)));
            return true;
        }
        if (!this.showDocs && mx >= this.edX) {
            int vis = Math.max(1, (this.edH - 12) / LINE_H);
            this.scrollLine = Math.max(0, Math.min(Math.max(0, this.lines.size() - vis), this.scrollLine + (sy > 0 ? -2 : 2)));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public boolean charTyped(CharacterEvent e) {
        if (this.showDocs) return true;
        if (this.nameBox != null && this.nameBox.isFocused()) return super.charTyped(e);
        if (this.active != null && e.isAllowedChatCharacter()) { insertText(e.codepointAsString()); return true; }
        return super.charTyped(e);
    }

    @Override public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (this.showDocs) { if (k == GLFW.GLFW_KEY_ESCAPE) { this.showDocs = false; return true; } return true; }
        if (k == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (this.nameBox != null && this.nameBox.isFocused()) return super.keyPressed(e);
        if (this.active == null) return super.keyPressed(e);
        boolean ctrl = (e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
        if (ctrl && k == GLFW.GLFW_KEY_S) { LiteScriptEngine.saveScript(this.active, this.nameBox != null ? this.nameBox.getValue() : this.active.name, collectSource()); this.statusMsg = this.active.error.isEmpty() ? "Saved & Compiled ✔" : ""; return true; }
        if (ctrl && k == GLFW.GLFW_KEY_V) { insertText(this.minecraft.keyboardHandler.getClipboard()); return true; }
        if (ctrl && k == GLFW.GLFW_KEY_C) { this.minecraft.keyboardHandler.setClipboard(collectSource()); this.statusMsg = "Copied script!"; return true; }
        String line = this.lines.get(this.curLine);
        if (k == GLFW.GLFW_KEY_TAB) { insertText("  "); return true; }
        if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
            int ind = 0; while (ind < line.length() && line.charAt(ind) == ' ') ind++;
            insertText("\n" + " ".repeat(ind)); return true;
        }
        if (k == GLFW.GLFW_KEY_BACKSPACE) {
            if (this.curCol > 0) { this.lines.set(this.curLine, line.substring(0, this.curCol - 1) + line.substring(this.curCol)); this.curCol--; }
            else if (this.curLine > 0) { String prev = this.lines.remove(this.curLine); this.curLine--; this.curCol = this.lines.get(this.curLine).length(); this.lines.set(this.curLine, this.lines.get(this.curLine) + prev); }
            ensureCursorVisible(); return true;
        }
        if (k == GLFW.GLFW_KEY_DELETE) {
            if (this.curCol < line.length()) this.lines.set(this.curLine, line.substring(0, this.curCol) + line.substring(this.curCol + 1));
            else if (this.curLine + 1 < this.lines.size()) this.lines.set(this.curLine, line + this.lines.remove(this.curLine + 1));
            return true;
        }
        if (k == GLFW.GLFW_KEY_LEFT) { if (this.curCol > 0) this.curCol--; else if (this.curLine > 0) { this.curLine--; this.curCol = this.lines.get(this.curLine).length(); } ensureCursorVisible(); return true; }
        if (k == GLFW.GLFW_KEY_RIGHT) { if (this.curCol < line.length()) this.curCol++; else if (this.curLine + 1 < this.lines.size()) { this.curLine++; this.curCol = 0; } ensureCursorVisible(); return true; }
        if (k == GLFW.GLFW_KEY_UP && this.curLine > 0) { this.curLine--; this.curCol = Math.min(this.curCol, this.lines.get(this.curLine).length()); ensureCursorVisible(); return true; }
        if (k == GLFW.GLFW_KEY_DOWN && this.curLine + 1 < this.lines.size()) { this.curLine++; this.curCol = Math.min(this.curCol, this.lines.get(this.curLine).length()); ensureCursorVisible(); return true; }
        if (k == GLFW.GLFW_KEY_HOME) { this.curCol = 0; return true; }
        if (k == GLFW.GLFW_KEY_END) { this.curCol = line.length(); return true; }
        return super.keyPressed(e);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { this.minecraft.gui.setScreen(this.parent); }
}
