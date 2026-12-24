package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.PolyUI;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Mixin(ChatScreen.class)
public abstract class ChatPlusMixin extends Screen {
    @Shadow protected EditBox input;
    @Shadow public abstract void handleChatInput(String message, boolean addToRecent);

    @Unique private static final String[][] LITE_EMOJIS = {
            {"★", "star"}, {"☆", "star outline"}, {"✦", "sparkle"}, {"♥", "heart love"},
            {"❤", "red heart love"}, {"♦", "diamond"}, {"♠", "spade"}, {"♣", "club"},
            {"☀", "sun"}, {"☁", "cloud"}, {"☂", "rain umbrella"}, {"☃", "snow"},
            {"⚡", "zap lightning"}, {"🔥", "fire flame"}, {"⚔", "sword pvp fight"}, {"🏹", "bow arrow"},
            {"🛡", "shield block"}, {"⛏", "pickaxe mine"}, {"💎", "gem diamond"}, {"👑", "crown king"},
            {"💀", "skull dead"}, {"✔", "check yes ok"}, {"✘", "cross no x"}, {"⚠", "warn alert"},
            {"➜", "arrow right"}, {"♪", "music note"}, {"♫", "song music"}, {"☺", "smile happy"},
            {"☻", "face happy"}, {"ツ", "smile tsu"}, {"o/", "wave hi bye"}, {"<3", "heart love"},
            {"gg", "gg good game"}, {"gl", "glhf good luck"}, {"¯\\_(ツ)_/¯", "shrug"}, {"(•‿•)", "cute smile"}
    };

    @Unique private boolean liteclient$emojiOpen = false;
    @Unique private String liteclient$emojiQuery = "";
    @Unique private EditBox liteclient$emojiBox;
    @Unique private final List<Integer> liteclient$hits = new ArrayList<>(LITE_EMOJIS.length);
    @Unique private int liteclient$b1X, liteclient$b1W, liteclient$b2X, liteclient$b2W;
    @Unique private int liteclient$clrX, liteclient$clrW, liteclient$emX, liteclient$emW, liteclient$barY;
    @Unique private int liteclient$popX, liteclient$popY, liteclient$popW, liteclient$popH;

    protected ChatPlusMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void liteclient$initChatPlus(CallbackInfo ci) {
        this.liteclient$emojiOpen = false;
        if (!LiteConfig.get().chatPolyStyle) return;

        this.liteclient$barY = this.height - 15;
        this.liteclient$emW = 36;
        this.liteclient$clrW = 34;
        String b1 = LiteConfig.get().chatBind1 == null ? "" : LiteConfig.get().chatBind1.trim();
        String b2 = LiteConfig.get().chatBind2 == null ? "" : LiteConfig.get().chatBind2.trim();
        this.liteclient$b1W = b1.isEmpty() ? 0 : Math.min(48, this.font.width(b1) + 10);
        this.liteclient$b2W = b2.isEmpty() ? 0 : Math.min(48, this.font.width(b2) + 10);

        int x = this.width - 4;
        this.liteclient$emX = x - this.liteclient$emW; x = this.liteclient$emX - 3;
        this.liteclient$clrX = x - this.liteclient$clrW; x = this.liteclient$clrX - 3;
        if (this.liteclient$b2W > 0) { this.liteclient$b2X = x - this.liteclient$b2W; x = this.liteclient$b2X - 3; }
        if (this.liteclient$b1W > 0) { this.liteclient$b1X = x - this.liteclient$b1W; x = this.liteclient$b1X - 4; }

        if (this.input != null) {
            this.input.setX(6);
            this.input.setWidth(Math.max(60, x - 8));
        }

        this.liteclient$popW = Math.min(216, this.width - 12);
        this.liteclient$popH = 148;
        this.liteclient$popX = this.width - this.liteclient$popW - 4;
        this.liteclient$popY = this.height - this.liteclient$popH - 20;

        this.liteclient$emojiBox = new EditBox(this.font, this.liteclient$popX + 20, this.liteclient$popY + 11, this.liteclient$popW - 28, 12, Component.literal("Search emoji"));
        this.liteclient$emojiBox.setBordered(false);
        this.liteclient$emojiBox.setMaxLength(24);
        this.liteclient$emojiBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.liteclient$emojiBox.setHint(Component.literal("Search emoji..."));
        this.liteclient$emojiBox.setValue(this.liteclient$emojiQuery);
        this.liteclient$emojiBox.setVisible(false);
        this.liteclient$emojiBox.setResponder(v -> {
            this.liteclient$emojiQuery = v == null ? "" : v.trim().toLowerCase(Locale.ROOT);
            liteclient$filterEmojis();
        });
        this.addRenderableWidget(this.liteclient$emojiBox);
        liteclient$filterEmojis();
    }

    @Unique
    private void liteclient$filterEmojis() {
        this.liteclient$hits.clear();
        String q = this.liteclient$emojiQuery;
        for (int i = 0; i < LITE_EMOJIS.length; i++) {
            if (q.isEmpty() || LITE_EMOJIS[i][1].contains(q) || LITE_EMOJIS[i][0].toLowerCase(Locale.ROOT).contains(q)) {
                this.liteclient$hits.add(i);
            }
        }
    }

    @Unique
    private void liteclient$toggleEmoji(boolean open) {
        this.liteclient$emojiOpen = open;
        if (this.liteclient$emojiBox != null) {
            this.liteclient$emojiBox.setVisible(open);
            this.liteclient$emojiBox.setFocused(open);
            this.setFocused(open ? this.liteclient$emojiBox : this.input);
            if (!open && this.input != null) this.input.setFocused(true);
        }
    }

    @Unique
    private static boolean liteclient$hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void liteclient$renderChatPlus(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (!LiteConfig.get().chatPolyStyle) return;
        int y = this.liteclient$barY, h = 13;
        if (this.input != null) {
            PolyUI.roundedOutline(g, 3, y - 1, this.input.getWidth() + 5, 15, 4, this.input.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER);
        }
        String b1 = LiteConfig.get().chatBind1 == null ? "" : LiteConfig.get().chatBind1.trim();
        String b2 = LiteConfig.get().chatBind2 == null ? "" : LiteConfig.get().chatBind2.trim();
        if (this.liteclient$b1W > 0) liteclient$chip(g, this.liteclient$b1X, y, this.liteclient$b1W, h, this.font.plainSubstrByWidth(b1, this.liteclient$b1W - 6), PolyUI.GREEN, liteclient$hit(mx, my, this.liteclient$b1X, y, this.liteclient$b1W, h));
        if (this.liteclient$b2W > 0) liteclient$chip(g, this.liteclient$b2X, y, this.liteclient$b2W, h, this.font.plainSubstrByWidth(b2, this.liteclient$b2W - 6), PolyUI.SKY, liteclient$hit(mx, my, this.liteclient$b2X, y, this.liteclient$b2W, h));
        liteclient$chip(g, this.liteclient$clrX, y, this.liteclient$clrW, h, "Clear", PolyUI.DANGER, liteclient$hit(mx, my, this.liteclient$clrX, y, this.liteclient$clrW, h));
        liteclient$chip(g, this.liteclient$emX, y, this.liteclient$emW, h, "Emoji", this.liteclient$emojiOpen ? PolyUI.ACCENT_HOVER : PolyUI.AMBER, this.liteclient$emojiOpen || liteclient$hit(mx, my, this.liteclient$emX, y, this.liteclient$emW, h));

        if (!this.liteclient$emojiOpen) return;
        int px = this.liteclient$popX, py = this.liteclient$popY, pw = this.liteclient$popW, ph = this.liteclient$popH;
        PolyUI.drawCard(g, px, py, pw, ph, 8, PolyUI.SURFACE, PolyUI.ACCENT, PolyUI.SHEEN, true);
        PolyUI.drawCard(g, px + 6, py + 6, pw - 12, 18, 5, PolyUI.INPUT_BG, PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, px + 11, py + 11, PolyUI.ACCENT_HOVER);
        if (this.liteclient$emojiBox != null) this.liteclient$emojiBox.extractRenderState(g, mx, my, delta);

        int cols = 6, cw = (pw - 16) / cols, ch = 18, gx = px + 8, gy = py + 28;
        int maxShow = Math.min(this.liteclient$hits.size(), 36);
        for (int i = 0; i < maxShow; i++) {
            int cx = gx + (i % cols) * cw, cy = gy + (i / cols) * (ch + 1);
            boolean hov = liteclient$hit(mx, my, cx, cy, cw - 2, ch);
            String gl = LITE_EMOJIS[this.liteclient$hits.get(i)][0];
            if (hov) PolyUI.drawCard(g, cx, cy, cw - 2, ch, 4, PolyUI.ACCENT_SOFT, PolyUI.ACCENT, 0, false);
            g.centeredText(this.font, this.font.plainSubstrByWidth(gl, cw - 2), cx + (cw - 2) / 2, cy + 5, hov ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
        }
        if (maxShow == 0) g.centeredText(this.font, "No match", px + pw / 2, py + ph / 2 + 6, PolyUI.TEXT_DIM);
    }

    @Unique
    private void liteclient$chip(GuiGraphicsExtractor g, int x, int y, int w, int h, String txt, int col, boolean hov) {
        PolyUI.drawCard(g, x, y, w, h, 4, hov ? PolyUI.withAlpha(col, 0x3A) : PolyUI.CARD_BG, hov ? col : PolyUI.withAlpha(col, 0x70), 0, false);
        g.centeredText(this.font, txt, x + w / 2, y + 3, hov ? PolyUI.TEXT_PRIMARY : col);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void liteclient$clickChatPlus(MouseButtonEvent e, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if (!LiteConfig.get().chatPolyStyle || e.button() != 0) return;
        double mx = e.x(), my = e.y();
        int y = this.liteclient$barY, h = 13;

        if (this.liteclient$emojiOpen) {
            int px = this.liteclient$popX, py = this.liteclient$popY, pw = this.liteclient$popW, ph = this.liteclient$popH;
            if (this.liteclient$emojiBox != null && liteclient$hit(mx, my, px + 6, py + 6, pw - 12, 18)) {
                this.liteclient$emojiBox.mouseClicked(e, dbl);
                this.setFocused(this.liteclient$emojiBox);
                cir.setReturnValue(true); return;
            }
            int cols = 6, cw = (pw - 16) / cols, ch = 18, gx = px + 8, gy = py + 28;
            int maxShow = Math.min(this.liteclient$hits.size(), 36);
            for (int i = 0; i < maxShow; i++) {
                int cx = gx + (i % cols) * cw, cy = gy + (i / cols) * (ch + 1);
                if (liteclient$hit(mx, my, cx, cy, cw - 2, ch)) {
                    if (this.input != null) this.input.insertText(LITE_EMOJIS[this.liteclient$hits.get(i)][0]);
                    liteclient$toggleEmoji(false);
                    cir.setReturnValue(true); return;
                }
            }
            if (liteclient$hit(mx, my, px, py, pw, ph)) { cir.setReturnValue(true); return; }
            if (!liteclient$hit(mx, my, this.liteclient$emX, y, this.liteclient$emW, h)) liteclient$toggleEmoji(false);
        }

        if (liteclient$hit(mx, my, this.liteclient$emX, y, this.liteclient$emW, h)) { liteclient$toggleEmoji(!this.liteclient$emojiOpen); cir.setReturnValue(true); return; }
        if (liteclient$hit(mx, my, this.liteclient$clrX, y, this.liteclient$clrW, h)) { if (this.minecraft != null) this.minecraft.gui.hud.getChat().clearMessages(false); cir.setReturnValue(true); return; }
        if (this.liteclient$b1W > 0 && liteclient$hit(mx, my, this.liteclient$b1X, y, this.liteclient$b1W, h)) { this.handleChatInput(LiteConfig.get().chatBind1.trim(), true); cir.setReturnValue(true); return; }
        if (this.liteclient$b2W > 0 && liteclient$hit(mx, my, this.liteclient$b2X, y, this.liteclient$b2W, h)) { this.handleChatInput(LiteConfig.get().chatBind2.trim(), true); cir.setReturnValue(true); }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void liteclient$keyChatPlus(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
        if (!this.liteclient$emojiOpen || this.liteclient$emojiBox == null || !this.liteclient$emojiBox.isFocused()) return;
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) { liteclient$toggleEmoji(false); cir.setReturnValue(true); return; }
        if ((e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) && !this.liteclient$hits.isEmpty()) {
            if (this.input != null) this.input.insertText(LITE_EMOJIS[this.liteclient$hits.get(0)][0]);
            liteclient$toggleEmoji(false); cir.setReturnValue(true); return;
        }
        if (this.liteclient$emojiBox.keyPressed(e)) cir.setReturnValue(true);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (this.liteclient$emojiOpen && this.liteclient$emojiBox != null && this.liteclient$emojiBox.isFocused()) {
            return this.liteclient$emojiBox.charTyped(e);
        }
        return super.charTyped(e);
    }
}
