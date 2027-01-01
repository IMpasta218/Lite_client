package com.liteclient.mixin;

import com.liteclient.config.EmojiManager;
import com.liteclient.config.LiteConfig;
import com.liteclient.gui.LiteEmojiScreen;
import com.liteclient.gui.PolyUI;
import com.liteclient.hud.LiteChatHelper;
import com.liteclient.hud.LiteMediaController;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Mixin(ChatScreen.class)
public abstract class ChatPlusMixin extends Screen {
    @Shadow protected EditBox input;
    @Shadow public abstract void handleChatInput(String message, boolean addToRecent);

    @Unique private boolean liteclient$emojiOpen = false;
    @Unique private String liteclient$emojiQuery = "";
    @Unique private EditBox liteclient$emojiBox;
    @Unique private double liteclient$emojiScroll = 0.0;
    @Unique private final List<EmojiManager.EmojiEntry> liteclient$hits = new ArrayList<>();
    @Unique private final List<EmojiManager.EmojiEntry> liteclient$autoHits = new ArrayList<>(5);
    @Unique private int liteclient$autoStart = -1;
    @Unique private int liteclient$b1X, liteclient$b1W, liteclient$b2X, liteclient$b2W;
    @Unique private boolean liteclient$findOpen = false;
    @Unique private EditBox liteclient$findBox;
    @Unique private int liteclient$findX, liteclient$findW, liteclient$clrX, liteclient$clrW, liteclient$emX, liteclient$emW, liteclient$barY;
    @Unique private int liteclient$popX, liteclient$popY, liteclient$popW, liteclient$popH;

    protected ChatPlusMixin(Component title) { super(title); }

    @ModifyVariable(method = "handleChatInput", at = @At("HEAD"), argsOnly = true)
    private String liteclient$expandShortcodes(String message) {
        return LiteConfig.get().chatPolyStyle ? EmojiManager.replaceShortcodes(message) : message;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void liteclient$initChatPlus(CallbackInfo ci) {
        this.liteclient$emojiOpen = false;
        this.liteclient$emojiScroll = 0.0;
        if (!LiteConfig.get().chatPolyStyle) return;

        this.liteclient$barY = this.height - 15;
        this.liteclient$emW = 36; this.liteclient$clrW = 34;
        String b1 = LiteConfig.get().chatBind1 == null ? "" : LiteConfig.get().chatBind1.trim();
        String b2 = LiteConfig.get().chatBind2 == null ? "" : LiteConfig.get().chatBind2.trim();
        this.liteclient$findOpen = false;
        this.liteclient$findW = 30;
        this.liteclient$b1W = b1.isEmpty() ? 0 : Math.min(54, this.font.width(b1) + 10);
        this.liteclient$b2W = b2.isEmpty() ? 0 : Math.min(54, this.font.width(b2) + 10);

        int x = this.width - 4;
        this.liteclient$emX = x - this.liteclient$emW; x = this.liteclient$emX - 3;
        this.liteclient$clrX = x - this.liteclient$clrW; x = this.liteclient$clrX - 3;
        this.liteclient$findX = x - this.liteclient$findW; x = this.liteclient$findX - 3;
        if (this.liteclient$b2W > 0) { this.liteclient$b2X = x - this.liteclient$b2W; x = this.liteclient$b2X - 3; }
        if (this.liteclient$b1W > 0) { this.liteclient$b1X = x - this.liteclient$b1W; x = this.liteclient$b1X - 4; }
        if (this.input != null) { this.input.setX(6); this.input.setWidth(Math.max(60, x - 8)); }

        this.liteclient$popW = Math.min(232, this.width - 12); this.liteclient$popH = 160;
        this.liteclient$popX = this.width - this.liteclient$popW - 4;
        this.liteclient$popY = this.height - this.liteclient$popH - 20;

        this.liteclient$emojiBox = new EditBox(this.font, this.liteclient$popX + 20, this.liteclient$popY + 11, this.liteclient$popW - 56, 12, Component.literal("Search emoji"));
        this.liteclient$emojiBox.setBordered(false); this.liteclient$emojiBox.setMaxLength(24);
        this.liteclient$emojiBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.liteclient$emojiBox.setHint(Component.literal("Search :code:..."));
        this.liteclient$emojiBox.setValue(this.liteclient$emojiQuery);
        this.liteclient$emojiBox.setVisible(false);
        this.liteclient$emojiBox.setResponder(v -> { this.liteclient$emojiQuery = v == null ? "" : v.trim().toLowerCase(Locale.ROOT).replace(":", ""); this.liteclient$emojiScroll = 0.0; liteclient$filterEmojis(); });
        this.addRenderableWidget(this.liteclient$emojiBox);
        this.liteclient$findBox = new EditBox(this.font, this.liteclient$findX - 96, this.liteclient$barY - 17, 118, 12, Component.literal("Filter chat"));
        this.liteclient$findBox.setBordered(false); this.liteclient$findBox.setMaxLength(40);
        this.liteclient$findBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.liteclient$findBox.setHint(Component.literal("Filter chat..."));
        this.liteclient$findBox.setVisible(false);
        this.liteclient$findBox.setResponder(q -> { if (this.minecraft != null) LiteChatHelper.applySearch(this.minecraft.gui.hud.getChat(), q); });
        this.addWidget(this.liteclient$findBox);
        liteclient$filterEmojis();
    }

    @Unique private void liteclient$filterEmojis() {
        this.liteclient$hits.clear();
        String q = this.liteclient$emojiQuery;
        for (EmojiManager.EmojiEntry em : EmojiManager.getAll()) {
            if (q.isEmpty() || em.keywords().contains(q) || em.glyph().toLowerCase(Locale.ROOT).contains(q)) this.liteclient$hits.add(em);
        }
    }

    @Unique private void liteclient$updateAuto() {
        this.liteclient$autoHits.clear(); this.liteclient$autoStart = -1;
        if (this.input == null || this.liteclient$emojiOpen) return;
        String val = this.input.getValue();
        if (val.isEmpty() || val.charAt(0) == '/') return;
        int colon = val.lastIndexOf(':');
        if (colon < 0 || val.length() - colon > 20 || val.indexOf(' ', colon) >= 0) return;
        if (colon > 0 && val.charAt(colon - 1) != ' ') return;
        String q = val.substring(colon + 1).toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return;
        this.liteclient$autoStart = colon;
        for (EmojiManager.EmojiEntry em : EmojiManager.getAll()) {
            if (em.code().startsWith(q) || em.code().contains(q)) {
                this.liteclient$autoHits.add(em);
                if (this.liteclient$autoHits.size() >= 5) break;
            }
        }
    }

    @Unique private void liteclient$toggleEmoji(boolean open) {
        this.liteclient$emojiOpen = open;
        if (this.liteclient$emojiBox != null) {
            this.liteclient$emojiBox.setVisible(open); this.liteclient$emojiBox.setFocused(open);
            this.setFocused(open ? this.liteclient$emojiBox : this.input);
            if (!open && this.input != null) this.input.setFocused(true);
        }
    }

    @Unique private static boolean liteclient$hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    @Unique private void liteclient$chip(GuiGraphicsExtractor g, int x, int y, int w, int h, String txt, int col, boolean hov) {
        PolyUI.drawCard(g, x, y, w, h, 4, hov ? PolyUI.withAlpha(col, 0x3A) : PolyUI.CARD_BG, hov ? col : PolyUI.withAlpha(col, 0x70), 0, false);
        g.centeredText(this.font, txt, x + w / 2, y + 3, hov ? PolyUI.TEXT_PRIMARY : col);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void liteclient$renderChatPlus(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        LiteConfig mcfg = LiteConfig.get();
        LiteConfig.HudWidgetConfig mw = mcfg.widget("mediaPlayer");
        if (mcfg.hudEnabled && mw.enabled) {
            LiteMediaController.ensureStarted();
            if (LiteMediaController.hasMedia() && this.minecraft != null) {
                LiteMediaController.renderWidget(g, this.minecraft, mw.x, mw.y, mcfg.hudBgAlpha, false, true, mx, my, mw.scale <= 0.1f ? 1.0f : mw.scale);
            }
        }

        if (!LiteConfig.get().chatPolyStyle) return;
        int y = this.liteclient$barY, h = 13;
        String b1 = LiteConfig.get().chatBind1 == null ? "" : LiteConfig.get().chatBind1.trim();
        String b2 = LiteConfig.get().chatBind2 == null ? "" : LiteConfig.get().chatBind2.trim();
        if (this.liteclient$b1W > 0) liteclient$chip(g, this.liteclient$b1X, y, this.liteclient$b1W, h, this.font.plainSubstrByWidth(b1, this.liteclient$b1W - 6), PolyUI.GREEN, liteclient$hit(mx, my, this.liteclient$b1X, y, this.liteclient$b1W, h));
        if (this.liteclient$b2W > 0) liteclient$chip(g, this.liteclient$b2X, y, this.liteclient$b2W, h, this.font.plainSubstrByWidth(b2, this.liteclient$b2W - 6), PolyUI.SKY, liteclient$hit(mx, my, this.liteclient$b2X, y, this.liteclient$b2W, h));
        liteclient$chip(g, this.liteclient$findX, y, this.liteclient$findW, h, "Find", this.liteclient$findOpen ? PolyUI.SKY : PolyUI.TEXT_MUTED, this.liteclient$findOpen || liteclient$hit(mx, my, this.liteclient$findX, y, this.liteclient$findW, h));
        liteclient$chip(g, this.liteclient$clrX, y, this.liteclient$clrW, h, "Clear", PolyUI.DANGER, liteclient$hit(mx, my, this.liteclient$clrX, y, this.liteclient$clrW, h));
        if (this.liteclient$findOpen && this.liteclient$findBox != null) {
            PolyUI.drawCard(g, this.liteclient$findX - 102, y - 20, 128, 17, 4, PolyUI.INPUT_BG, this.liteclient$findBox.isFocused() ? PolyUI.SKY : PolyUI.BORDER, 0, false);
            this.liteclient$findBox.extractRenderState(g, mx, my, delta);
        }
        String _toast = LiteChatHelper.activeToast();
        if (!_toast.isEmpty()) PolyUI.drawPill(g, this.font, 6, y - 19, 14, _toast, PolyUI.GREEN, PolyUI.withAlpha(PolyUI.BG_BASE, 0xD0), PolyUI.GREEN);
        liteclient$chip(g, this.liteclient$emX, y, this.liteclient$emW, h, "Emoji", this.liteclient$emojiOpen ? PolyUI.ACCENT_HOVER : PolyUI.AMBER, this.liteclient$emojiOpen || liteclient$hit(mx, my, this.liteclient$emX, y, this.liteclient$emW, h));

        liteclient$updateAuto();
        if (!this.liteclient$autoHits.isEmpty()) {
            int ax = 4, ay = y - 18;
            for (EmojiManager.EmojiEntry em : this.liteclient$autoHits) {
                String lbl = ":" + em.code() + ": " + em.glyph();
                int aw = Math.min(110, this.font.width(lbl) + 10);
                liteclient$chip(g, ax, ay, aw, 14, this.font.plainSubstrByWidth(lbl, aw - 6), em.custom() ? PolyUI.GREEN : PolyUI.ACCENT_HOVER, liteclient$hit(mx, my, ax, ay, aw, 14));
                ax += aw + 3;
                if (ax > this.width - 60) break;
            }
        }
        if (!this.liteclient$emojiOpen) return;
        int px = this.liteclient$popX, py = this.liteclient$popY, pw = this.liteclient$popW, ph = this.liteclient$popH;
        PolyUI.drawCard(g, px, py, pw, ph, 8, PolyUI.SURFACE, PolyUI.ACCENT, PolyUI.SHEEN, true);
        PolyUI.drawCard(g, px + 6, py + 6, pw - 36, 18, 5, PolyUI.INPUT_BG, PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, px + 11, py + 11, PolyUI.ACCENT_HOVER);
        if (this.liteclient$emojiBox != null) this.liteclient$emojiBox.extractRenderState(g, mx, my, delta);
        liteclient$chip(g, px + pw - 26, py + 6, 20, 18, "+", PolyUI.GREEN, liteclient$hit(mx, my, px + pw - 26, py + 6, 20, 18));

        int cols = 6, cw = (pw - 18) / cols, ch = 19, gx = px + 8, gy = py + 28, bot = py + ph - 18;
        int totalRows = (this.liteclient$hits.size() + cols - 1) / cols;
        int maxScroll = Math.max(0, totalRows * ch - (bot - gy));
        this.liteclient$emojiScroll = Math.max(0.0, Math.min(maxScroll, this.liteclient$emojiScroll));
        int so = (int) this.liteclient$emojiScroll;
        String hoverInfo = "Type :code: in chat • + to add custom";

        g.enableScissor(px + 4, gy, px + pw - 4, bot);
        for (int i = 0; i < this.liteclient$hits.size(); i++) {
            int cx = gx + (i % cols) * cw, cy = gy + (i / cols) * ch - so;
            if (cy > bot || cy + ch < gy) continue;
            EmojiManager.EmojiEntry em = this.liteclient$hits.get(i);
            boolean hov = my >= gy && my < bot && liteclient$hit(mx, my, cx, cy, cw - 2, ch - 2);
            if (hov) { PolyUI.drawCard(g, cx, cy, cw - 2, ch - 2, 4, PolyUI.ACCENT_SOFT, em.custom() ? PolyUI.GREEN : PolyUI.ACCENT, 0, false); hoverInfo = ":" + em.code() + ": → " + em.glyph(); }
            g.centeredText(this.font, this.font.plainSubstrByWidth(em.glyph(), cw - 2), cx + (cw - 2) / 2, cy + 5, hov ? PolyUI.TEXT_PRIMARY : (em.custom() ? PolyUI.GREEN : PolyUI.TEXT_MUTED));
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, px + pw - 6, gy, bot, this.liteclient$emojiScroll, maxScroll, totalRows * ch);
        g.centeredText(this.font, this.font.plainSubstrByWidth(hoverInfo, pw - 14), px + pw / 2, py + ph - 13, PolyUI.TEXT_DIM);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void liteclient$clickChatPlus(MouseButtonEvent e, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if (e.button() == 0) {
            LiteConfig mcfg = LiteConfig.get();
            LiteConfig.HudWidgetConfig mw = mcfg.widget("mediaPlayer");
            if (mcfg.hudEnabled && mw.enabled && LiteMediaController.hasMedia()) {
                if (LiteMediaController.handleWidgetClick(e.x(), e.y(), mw.x, mw.y, mw.scale <= 0.1f ? 1.0f : mw.scale)) {
                    cir.setReturnValue(true);
                    return;
                }
            }
        }

        if (!LiteConfig.get().chatPolyStyle || e.button() != 0) return;
        double mx = e.x(), my = e.y(); int y = this.liteclient$barY, h = 13;

        if (!this.liteclient$autoHits.isEmpty() && this.liteclient$autoStart >= 0) {
            int ax = 4, ay = y - 18;
            for (EmojiManager.EmojiEntry em : this.liteclient$autoHits) {
                int aw = Math.min(110, this.font.width(":" + em.code() + ": " + em.glyph()) + 10);
                if (liteclient$hit(mx, my, ax, ay, aw, 14) && this.input != null) {
                    this.input.setValue(this.input.getValue().substring(0, this.liteclient$autoStart) + em.glyph());
                    this.input.setFocused(true); this.setFocused(this.input); cir.setReturnValue(true); return;
                }
                ax += aw + 3;
            }
        }
        if (this.liteclient$emojiOpen) {
            int px = this.liteclient$popX, py = this.liteclient$popY, pw = this.liteclient$popW, ph = this.liteclient$popH;
            if (liteclient$hit(mx, my, px + pw - 26, py + 6, 20, 18)) { if (this.minecraft != null) this.minecraft.gui.setScreen(new LiteEmojiScreen((Screen) (Object) this)); cir.setReturnValue(true); return; }
            if (this.liteclient$emojiBox != null && liteclient$hit(mx, my, px + 6, py + 6, pw - 36, 18)) { this.liteclient$emojiBox.mouseClicked(e, dbl); this.setFocused(this.liteclient$emojiBox); cir.setReturnValue(true); return; }
            int cols = 6, cw = (pw - 18) / cols, ch = 19, gx = px + 8, gy = py + 28, bot = py + ph - 18, so = (int) this.liteclient$emojiScroll;
            if (my >= gy && my < bot && mx >= gx && mx < px + pw - 8) {
                int col = (int) ((mx - gx) / cw), row = (int) ((my - gy + so) / ch), idx = row * cols + col;
                if (col >= 0 && col < cols && idx >= 0 && idx < this.liteclient$hits.size()) {
                    if (this.input != null) this.input.insertText(this.liteclient$hits.get(idx).glyph());
                    liteclient$toggleEmoji(false); cir.setReturnValue(true); return;
                }
            }
            if (liteclient$hit(mx, my, px, py, pw, ph)) { cir.setReturnValue(true); return; }
            if (!liteclient$hit(mx, my, this.liteclient$emX, y, this.liteclient$emW, h)) liteclient$toggleEmoji(false);
        }
        if (liteclient$hit(mx, my, this.liteclient$emX, y, this.liteclient$emW, h)) { liteclient$toggleEmoji(!this.liteclient$emojiOpen); cir.setReturnValue(true); return; }
        if (liteclient$hit(mx, my, this.liteclient$findX, y, this.liteclient$findW, h)) {
            this.liteclient$findOpen = !this.liteclient$findOpen;
            if (this.liteclient$findBox != null) {
                this.liteclient$findBox.setVisible(this.liteclient$findOpen);
                this.liteclient$findBox.setFocused(this.liteclient$findOpen);
                this.setFocused(this.liteclient$findOpen ? this.liteclient$findBox : this.input);
                if (!this.liteclient$findOpen) { this.liteclient$findBox.setValue(""); if (this.minecraft != null) LiteChatHelper.applySearch(this.minecraft.gui.hud.getChat(), ""); }
            }
            cir.setReturnValue(true); return;
        }
        if (this.liteclient$findOpen && this.liteclient$findBox != null && liteclient$hit(mx, my, this.liteclient$findX - 102, y - 20, 128, 17)) {
            this.liteclient$findBox.mouseClicked(e, dbl); this.setFocused(this.liteclient$findBox); this.liteclient$findBox.setFocused(true); cir.setReturnValue(true); return;
        }
        if (LiteConfig.get().chatCopyDelete && this.minecraft != null && my < y - 22 && !this.liteclient$emojiOpen) {
            boolean ctrl = (e.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
            boolean shift = (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
            if (ctrl) { LiteChatHelper.copyLineAt(this.minecraft.gui.hud.getChat(), mx, my); cir.setReturnValue(true); return; }
            if (shift) { LiteChatHelper.deleteLineAt(this.minecraft.gui.hud.getChat(), mx, my); cir.setReturnValue(true); return; }
        }
        if (liteclient$hit(mx, my, this.liteclient$clrX, y, this.liteclient$clrW, h)) { if (this.minecraft != null) { LiteChatHelper.allowNextClear = true; this.minecraft.gui.hud.getChat().clearMessages(false); } cir.setReturnValue(true); return; }
        if (this.liteclient$b1W > 0 && liteclient$hit(mx, my, this.liteclient$b1X, y, this.liteclient$b1W, h)) { this.handleChatInput(LiteConfig.get().chatBind1.trim(), true); cir.setReturnValue(true); return; }
        if (this.liteclient$b2W > 0 && liteclient$hit(mx, my, this.liteclient$b2X, y, this.liteclient$b2W, h)) { this.handleChatInput(LiteConfig.get().chatBind2.trim(), true); cir.setReturnValue(true); }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void liteclient$scrollEmoji(double mx, double my, double sx, double sy, CallbackInfoReturnable<Boolean> cir) {
        if (this.liteclient$emojiOpen && liteclient$hit(mx, my, this.liteclient$popX, this.liteclient$popY, this.liteclient$popW, this.liteclient$popH)) {
            this.liteclient$emojiScroll = Math.max(0.0, this.liteclient$emojiScroll - sy * 19.0); cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void liteclient$keyChatPlus(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
        if (this.liteclient$findOpen && this.liteclient$findBox != null && this.liteclient$findBox.isFocused()) {
            if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
                this.liteclient$findOpen = false; this.liteclient$findBox.setVisible(false); this.liteclient$findBox.setFocused(false); this.liteclient$findBox.setValue("");
                if (this.minecraft != null) LiteChatHelper.applySearch(this.minecraft.gui.hud.getChat(), "");
                if (this.input != null) { this.input.setFocused(true); this.setFocused(this.input); }
                cir.setReturnValue(true); return;
            }
            if (this.liteclient$findBox.keyPressed(e)) { cir.setReturnValue(true); return; }
        }
        if (!this.liteclient$emojiOpen || this.liteclient$emojiBox == null || !this.liteclient$emojiBox.isFocused()) return;
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) { liteclient$toggleEmoji(false); cir.setReturnValue(true); return; }
        if ((e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) && !this.liteclient$hits.isEmpty()) {
            if (this.input != null) this.input.insertText(this.liteclient$hits.get(0).glyph());
            liteclient$toggleEmoji(false); cir.setReturnValue(true); return;
        }
        if (this.liteclient$emojiBox.keyPressed(e)) cir.setReturnValue(true);
    }

    @Override public void removed() {
        if (this.minecraft != null && !LiteChatHelper.searchQuery.isEmpty()) LiteChatHelper.applySearch(this.minecraft.gui.hud.getChat(), "");
        super.removed();
    }

    @Override public boolean charTyped(CharacterEvent e) {
        if (this.liteclient$findOpen && this.liteclient$findBox != null && this.liteclient$findBox.isFocused()) return this.liteclient$findBox.charTyped(e);
        if (this.liteclient$emojiOpen && this.liteclient$emojiBox != null && this.liteclient$emojiBox.isFocused()) return this.liteclient$emojiBox.charTyped(e);
        return super.charTyped(e);
    }
}
