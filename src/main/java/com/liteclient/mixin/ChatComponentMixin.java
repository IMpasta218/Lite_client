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
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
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
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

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
    @Shadow public boolean isChatFocused() { throw new AssertionError(); }

    @Unique private static final DateTimeFormatter LITE_TS_FMT = DateTimeFormatter.ofPattern("HH:mm");
    @Unique private static int liteclient$lastMinute = -1;
    @Unique private static Component liteclient$cachedTs = null;

    @Unique private boolean liteclient$shifted = false;
    @Unique private boolean liteclient$inDrawRender = false;
    @Unique private final Map<GuiMessage, Long> liteclient$arrivals = new IdentityHashMap<>();
    @Unique private final float[] liteclient$lineDx = new float[64];
    @Unique private final float[] liteclient$lineDy = new float[64];
    @Unique private final float[] liteclient$lineAlpha = new float[64];
    @Unique private float liteclient$stackOffset = 0.0f;
    @Unique private long liteclient$lastAnimNs = 0L;
    @Unique private int liteclient$animChatBot = 0;
    @Unique private int liteclient$animLineH = 9;
    @Unique private int liteclient$animCount = 0;
    @Unique private float liteclient$curDx = 0.0f, liteclient$curDy = 0.0f;
    @Unique private final Consumer<Matrix3x2f> liteclient$applyPose = m -> m.translate(this.liteclient$curDx, this.liteclient$curDy);
    @Unique private final Consumer<Matrix3x2f> liteclient$undoPose = m -> m.translate(-this.liteclient$curDx, -this.liteclient$curDy);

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
        this.liteclient$inDrawRender = true;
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
        this.liteclient$inDrawRender = false;
        if (this.liteclient$shifted) { this.liteclient$shifted = false; g.pose().popMatrix(); }
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("RETURN")
    )
    private void liteclient$onMessageAdded(Component msg, MessageSignature sig, GuiMessageSource src, GuiMessageTag tag, CallbackInfo ci) {
        if (!LiteConfig.get().chatAnimEnabled || this.allMessages.isEmpty()) return;
        long now = System.nanoTime();
        GuiMessage newest = this.allMessages.get(0);
        this.liteclient$arrivals.put(newest, now);
        if (this.liteclient$arrivals.size() > 36) {
            Iterator<Map.Entry<GuiMessage, Long>> it = this.liteclient$arrivals.entrySet().iterator();
            while (it.hasNext() && this.liteclient$arrivals.size() > 24) {
                if (now - it.next().getValue() > 3_000_000_000L) it.remove();
            }
        }
        if (this.chatScrollbarPos == 0) {
            int lh = Math.max(9, this.getLineHeight());
            int count = 0;
            for (int i = 0; i < this.trimmedMessages.size() && i < 8; i++) {
                if (this.trimmedMessages.get(i).parent() == newest) count++;
                else break;
            }
            this.liteclient$stackOffset = Math.min(lh * 4.0f, this.liteclient$stackOffset + Math.max(1, count) * lh);
        }
    }

    @Unique
    private void liteclient$prepareLineAnimations(int guiHeight, int ticks) {
        LiteConfig cfg = LiteConfig.get();
        this.liteclient$animCount = 0;
        if (!cfg.chatAnimEnabled || !this.liteclient$inDrawRender) return;

        long now = System.nanoTime();
        float dt = this.liteclient$lastAnimNs == 0L ? 0.016f : Math.min(0.05f, (now - this.liteclient$lastAnimNs) / 1e9f);
        this.liteclient$lastAnimNs = now;
        float speed = Math.max(0.4f, Math.min(2.5f, cfg.chatAnimSpeed));

        this.liteclient$stackOffset *= (float) Math.pow(0.00025, dt * speed);
        if (this.liteclient$stackOffset < 0.12f) this.liteclient$stackOffset = 0.0f;

        float sc = Math.max(0.1f, (float) this.getScale());
        this.liteclient$animChatBot = (int) Math.floor((guiHeight - 40.0f) / sc);
        this.liteclient$animLineH = Math.max(9, this.getLineHeight());

        boolean chatOpen = this.isChatFocused() || LiteChatHelper.peekHeld;
        int perPage = Math.min(64, Math.min(this.getLinesPerPage(), Math.max(0, this.trimmedMessages.size() - this.chatScrollbarPos)));
        this.liteclient$animCount = perPage;
        long inDurNs = (long) (240_000_000.0f / speed);
        int style = Math.floorMod(cfg.chatAnimStyle, 3);

        for (int i = 0; i < perPage; i++) {
            GuiMessage.Line line = this.trimmedMessages.get(i + this.chatScrollbarPos);
            float dx = 0.0f, dy = this.liteclient$stackOffset, a = 1.0f;

            Long arr = this.liteclient$arrivals.get(line.parent());
            if (arr != null) {
                long elapsed = now - arr;
                if (elapsed < inDurNs) {
                    float t = Math.max(0.0f, Math.min(1.0f, (float) elapsed / inDurNs));
                    float inv = 1.0f - t;
                    float ease = 1.0f - inv * inv * inv; // easeOutCubic
                    a *= ease;
                    if (style == 0) dx -= (1.0f - ease) * 130.0f;
                    else if (style == 2) { dx -= (1.0f - ease) * 42.0f; dy += (1.0f - ease) * 9.0f; }
                } else {
                    this.liteclient$arrivals.remove(line.parent());
                }
            }

            if (!chatOpen) {
                int ageTicks = ticks - line.addedTime();
                if (ageTicks >= 180) {
                    float rem = Math.max(0.0f, Math.min(1.0f, (200.0f - ageTicks) / 20.0f));
                    float outT = 1.0f - rem;
                    float outEase = outT * outT; // easeInQuad
                    a *= rem;
                    if (style == 0) dx -= outEase * 110.0f;
                    else if (style == 2) { dx -= outEase * 60.0f; dy -= outEase * 4.0f; }
                }
            }

            this.liteclient$lineDx[i] = dx;
            this.liteclient$lineDy[i] = dy;
            this.liteclient$lineAlpha[i] = Math.max(0.0f, Math.min(1.0f, a));
        }
    }

    @Unique
    private int liteclient$slotForY(int y) {
        if (this.liteclient$animCount <= 0 || this.liteclient$animLineH <= 0) return -1;
        int idx = (this.liteclient$animChatBot - y) / this.liteclient$animLineH;
        return (idx >= 0 && idx < this.liteclient$animCount) ? idx : -1;
    }

    @Unique
    private static int liteclient$scaleArgbAlpha(int argb, float mult) {
        if (mult >= 0.999f) return argb;
        int a = Math.round(((argb >>> 24) & 255) * Math.max(0.0f, mult));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    @ModifyVariable(
            method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0
    )
    private ChatComponent.ChatGraphicsAccess liteclient$wrapChatAccess(ChatComponent.ChatGraphicsAccess access, ChatComponent.ChatGraphicsAccess _a, int guiHeight, int ticks, ChatComponent.DisplayMode mode) {
        liteclient$prepareLineAnimations(guiHeight, ticks);
        if (this.liteclient$animCount <= 0) return access;
        return new ChatComponent.ChatGraphicsAccess() {
            @Override public void updatePose(Consumer<Matrix3x2f> c) { access.updatePose(c); }

            @Override public void fill(int x0, int y0, int x1, int y1, int col) {
                int s = liteclient$slotForY(y1);
                if (s < 0) { access.fill(x0, y0, x1, y1, col); return; }
                float dx = liteclient$lineDx[s], dy = liteclient$lineDy[s];
                int c = liteclient$scaleArgbAlpha(col, liteclient$lineAlpha[s]);
                if (Math.abs(dx) > 0.05f || Math.abs(dy) > 0.05f) {
                    liteclient$curDx = dx; liteclient$curDy = dy;
                    access.updatePose(liteclient$applyPose);
                    try { access.fill(x0, y0, x1, y1, c); }
                    finally { access.updatePose(liteclient$undoPose); }
                } else { access.fill(x0, y0, x1, y1, c); }
            }

            @Override public boolean handleMessage(int y, float alpha, FormattedCharSequence text) {
                int s = liteclient$slotForY(y);
                if (s < 0) return access.handleMessage(y, alpha, text);
                float dx = liteclient$lineDx[s], dy = liteclient$lineDy[s], a = alpha * liteclient$lineAlpha[s];
                if (a <= 0.004f) return false;
                if (Math.abs(dx) > 0.05f || Math.abs(dy) > 0.05f) {
                    liteclient$curDx = dx; liteclient$curDy = dy;
                    access.updatePose(liteclient$applyPose);
                    try { return access.handleMessage(y, a, text); }
                    finally { access.updatePose(liteclient$undoPose); }
                }
                return access.handleMessage(y, a, text);
            }

            @Override public void handleTag(int x, int y0, int y1, int w, float alpha, GuiMessageTag tag) {
                int s = liteclient$slotForY(y1);
                if (s < 0) { access.handleTag(x, y0, y1, w, alpha, tag); return; }
                float dx = liteclient$lineDx[s], dy = liteclient$lineDy[s], a = alpha * liteclient$lineAlpha[s];
                if (a <= 0.004f) return;
                if (Math.abs(dx) > 0.05f || Math.abs(dy) > 0.05f) {
                    liteclient$curDx = dx; liteclient$curDy = dy;
                    access.updatePose(liteclient$applyPose);
                    try { access.handleTag(x, y0, y1, w, a, tag); }
                    finally { access.updatePose(liteclient$undoPose); }
                } else { access.handleTag(x, y0, y1, w, a, tag); }
            }

            @Override public void handleTagIcon(int x, int yBot, boolean hovered, GuiMessageTag tag, GuiMessageTag.Icon icon) {
                int s = liteclient$slotForY(yBot);
                if (s < 0) { access.handleTagIcon(x, yBot, hovered, tag, icon); return; }
                if (liteclient$lineAlpha[s] <= 0.04f) return;
                float dx = liteclient$lineDx[s], dy = liteclient$lineDy[s];
                if (Math.abs(dx) > 0.05f || Math.abs(dy) > 0.05f) {
                    liteclient$curDx = dx; liteclient$curDy = dy;
                    access.updatePose(liteclient$applyPose);
                    try { access.handleTagIcon(x, yBot, hovered, tag, icon); }
                    finally { access.updatePose(liteclient$undoPose); }
                } else { access.handleTagIcon(x, yBot, hovered, tag, icon); }
            }
        };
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
