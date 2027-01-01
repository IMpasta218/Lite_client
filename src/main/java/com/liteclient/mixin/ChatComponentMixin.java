package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.script.LiteScriptEngine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow private void refreshTrimmedMessages() { throw new AssertionError(); }

    @Unique private static final DateTimeFormatter LITE_TS_FMT = DateTimeFormatter.ofPattern("HH:mm");
    @Unique private static int liteclient$lastMinute = -1;
    @Unique private static Component liteclient$cachedTs = null;

    @ModifyConstant(
            method = {"addMessageToQueue", "addMessageToDisplayQueue"},
            constant = @Constant(intValue = 100),
            require = 1
    )
    private int liteclient$longerChatHistory(int original) {
        return Math.max(100, LiteConfig.get().chatHistoryLimit);
    }

    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"),
            argsOnly = true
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

        if (cfg.chatTimestamps) {
            out = Component.empty().append(liteclient$timestampPrefix()).append(out);
        }
        return out;
    }

    @Unique
    private static Component liteclient$timestampPrefix() {
        LocalTime now = LocalTime.now();
        int key = now.getHour() * 60 + now.getMinute();
        if (key != liteclient$lastMinute || liteclient$cachedTs == null) {
            liteclient$lastMinute = key;
            liteclient$cachedTs = Component.literal("[" + now.format(LITE_TS_FMT) + "] ").withStyle(ChatFormatting.DARK_GRAY);
        }
        return liteclient$cachedTs;
    }

    @Unique
    private static String liteclient$stripTimestamp(String s) {
        if (s.length() >= 8 && s.charAt(0) == '[' && s.charAt(3) == ':' && s.charAt(6) == ']' && s.charAt(7) == ' '
                && isDigit(s.charAt(1)) && isDigit(s.charAt(2)) && isDigit(s.charAt(4)) && isDigit(s.charAt(5))) {
            return s.substring(8);
        }
        return s;
    }

    @Unique private static boolean isDigit(char c) { return c >= '0' && c <= '9'; }

    @Unique
    private static int liteclient$extractCount(String s) {
        if (s.length() < 6 || s.charAt(s.length() - 1) != ']') return 1;
        int open = s.lastIndexOf(" [x");
        if (open < 0 || open + 3 >= s.length() - 1) return 1;
        int val = 0;
        for (int i = open + 3; i < s.length() - 1; i++) {
            char c = s.charAt(i); if (!isDigit(c)) return 1;
            val = val * 10 + (c - '0'); if (val > 9999) return 1;
        }
        return val >= 2 ? val : 1;
    }

    @Unique
    private static String liteclient$stripCount(String s) {
        int open = s.lastIndexOf(" [x");
        return open >= 0 ? s.substring(0, open) : s;
    }
}
