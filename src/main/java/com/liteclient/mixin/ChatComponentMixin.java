package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LiteChatHelper;
import com.liteclient.script.LiteScriptEngine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements LiteChatHelper.ChatAccess {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow @Final private List<GuiMessage.Line> trimmedMessages;
    @Shadow private int chatScrollbarPos;
    @Shadow private void refreshTrimmedMessages() { throw new AssertionError(); }
    @Shadow private double getScale() { throw new AssertionError(); }
    @Shadow private int getWidth() { throw new AssertionError(); }
    @Shadow private int getHeight() { throw new AssertionError(); }
    @Shadow private int getLineHeight() { throw new AssertionError(); }
    @Shadow public int getLinesPerPage() { throw new AssertionError(); }

    @Unique private static final DateTimeFormatter LITE_TS_FMT = DateTimeFormatter.ofPattern("HH:mm");
    @Unique private static int liteclient$lastMinute = -1;
    @Unique private static Component liteclient$cachedTs = null;
    @Unique private boolean liteclient$shifted = false;

    @ModifyConstant(method = {"addMessageToQueue", "addMessageToDisplayQueue"}, constant = @Constant(intValue = 100), require = 0)
    private int liteclient$longerChatHistory(int original) { return Math.max(100, LiteConfig.get().chatHistoryLimit); }

    @Inject(method = "clearMessages", at = @At("HEAD"), cancellable = true)
    private void liteclient$persistChat(boolean clearHistory, CallbackInfo ci) {
        if (LiteChatHelper.allowNextClear) { LiteChatHelper.allowNextClear = false; return; }
        if (LiteConfig.get().chatPersist) ci.cancel();
    }

    @ModifyVariable(
            method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0
    )
    private boolean liteclient$chatPeekForce(boolean focused) { return focused || LiteChatHelper.peekHeld; }

    @Inject(
            method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
            at = @At("HEAD")
    )
    private void liteclient$shiftChatHead(GuiGraphicsExtractor g, Font f, int ticks, int mx, int my, ChatComponent.DisplayMode mode, boolean focused, CallbackInfo ci) {
        if (LiteConfig.get().chatShiftUp) {
            g.pose().pushMatrix();
            g.pose().translate(0.0f, -12.0f);
            this.liteclient$shifted = true;
        }
    }

    @Inject(
            method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
            at = @At("RETURN")
    )
    private void liteclient$shiftChatTail(GuiGraphicsExtractor g, Font f, int ticks, int mx, int my, ChatComponent.DisplayMode mode, boolean focused, CallbackInfo ci) {
        if (this.liteclient$shifted) { this.liteclient$shifted = false; g.pose().popMatrix(); }
    }

    @Unique
    private String liteclient$lineTextAt(double mx, double my) {
        double sc = this.getScale();
        if (sc <= 0.01) return null;
        double shiftY = LiteConfig.get().chatShiftUp ? 12.0 : 0.0;
        double chatX = mx / sc - 4.0;
        double chatY = (this.minecraft.getWindow().getGuiScaledHeight() - 40.0 - shiftY - my) / sc;
        if (chatX < 0 || chatX > this.getWidth() + 8 || chatY < 0) return null;
        int lineIdx = (int) (chatY / Math.max(1, this.getLineHeight()));
        int perPage = this.getLinesPerPage();
        if (lineIdx < 0 || lineIdx >= perPage) return null;
        int idx = lineIdx + this.chatScrollbarPos;
        if (idx < 0 || idx >= this.trimmedMessages.size()) return null;
        StringBuilder sb = new StringBuilder();
        this.trimmedMessages.get(idx).content().accept((i, st, cp) -> { sb.appendCodePoint(cp); return true; });
        String s = sb.toString().trim();
        return s.isEmpty() ? null : s;
    }

    @Unique
    private int liteclient$findMessageIndex(String lineTxt) {
        if (lineTxt == null || lineTxt.isEmpty()) return -1;
        for (int i = 0; i < this.allMessages.size(); i++) {
            String full = this.allMessages.get(i).content().getString();
            if (full.equals(lineTxt) || full.contains(lineTxt)) return i;
        }
        return -1;
    }

    @Override
    public void liteclient$copyAt(double mx, double my) {
        String lt = liteclient$lineTextAt(mx, my);
        if (lt == null) return;
        int idx = liteclient$findMessageIndex(lt);
        String out = idx >= 0 ? liteclient$stripTimestamp(this.allMessages.get(idx).content().getString()) : liteclient$stripTimestamp(lt);
        this.minecraft.keyboardHandler.setClipboard(out);
        LiteChatHelper.showToast("Copied message!");
    }

    @Override
    public void liteclient$deleteAt(double mx, double my) {
        String lt = liteclient$lineTextAt(mx, my);
        if (lt == null) return;
        int idx = liteclient$findMessageIndex(lt);
        if (idx >= 0) {
            this.allMessages.remove(idx);
            this.refreshTrimmedMessages();
            LiteChatHelper.showToast("Deleted message");
        }
    }

    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"), argsOnly = true
    )
    private Component liteclient$processChat(Component message) {
        if (message == null) return null;
        String incoming = message.getString();
        if (incoming.trim().isEmpty()) return message;
        LiteScriptEngine.onChat(Minecraft.getInstance(), incoming);
        LiteConfig cfg = LiteConfig.get();
        Component out = message;
        if (cfg.compactChat && !this.allMessages.isEmpty()) {
            int limit = Math.min(this.allMessages.size(), Math.max(1, cfg.compactChatWindow));
            for (int i = 0; i < limit; i++) {
                String prevText = liteclient$stripTimestamp(this.allMessages.get(i).content().getString());
                int prevCount = liteclient$extractCount(prevText);
                String prevBase = prevCount > 1 ? liteclient$stripCount(prevText) : prevText;
                if (prevBase.equals(incoming)) {
                    this.allMessages.remove(i);
                    this.refreshTrimmedMessages();
                    out = message.copy().append(Component.literal(" [x" + (prevCount + 1) + "]").withStyle(ChatFormatting.GRAY));
                    break;
                }
            }
        }
        if (cfg.chatTimestamps) out = Component.empty().append(liteclient$timestampPrefix()).append(out);
        return out;
    }

    @Unique private static Component liteclient$timestampPrefix() {
        LocalTime now = LocalTime.now();
        int key = now.getHour() * 60 + now.getMinute();
        if (key != liteclient$lastMinute || liteclient$cachedTs == null) {
            liteclient$lastMinute = key;
            liteclient$cachedTs = Component.literal("[" + now.format(LITE_TS_FMT) + "] ").withStyle(ChatFormatting.DARK_GRAY);
        }
        return liteclient$cachedTs;
    }

    @Unique private static String liteclient$stripTimestamp(String s) {
        if (s.length() >= 8 && s.charAt(0) == '[' && s.charAt(3) == ':' && s.charAt(6) == ']' && s.charAt(7) == ' '
                && isDigit(s.charAt(1)) && isDigit(s.charAt(2)) && isDigit(s.charAt(4)) && isDigit(s.charAt(5))) return s.substring(8);
        return s;
    }
    @Unique private static boolean isDigit(char c) { return c >= '0' && c <= '9'; }
    @Unique private static int liteclient$extractCount(String s) {
        if (s.length() < 6 || s.charAt(s.length() - 1) != ']') return 1;
        int open = s.lastIndexOf(" [x"); if (open < 0 || open + 3 >= s.length() - 1) return 1;
        int val = 0; for (int i = open + 3; i < s.length() - 1; i++) { char c = s.charAt(i); if (!isDigit(c)) return 1; val = val * 10 + (c - '0'); if (val > 9999) return 1; }
        return val >= 2 ? val : 1;
    }
    @Unique private static String liteclient$stripCount(String s) { int open = s.lastIndexOf(" [x"); return open >= 0 ? s.substring(0, open) : s; }
}
