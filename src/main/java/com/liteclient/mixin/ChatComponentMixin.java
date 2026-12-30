package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import net.minecraft.ChatFormatting;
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

import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow private void refreshTrimmedMessages() { throw new AssertionError(); }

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
    private Component liteclient$compactDuplicates(Component message) {
        LiteConfig cfg = LiteConfig.get();
        if (!cfg.compactChat || message == null || this.allMessages.isEmpty()) return message;
        String incoming = message.getString();
        if (incoming.trim().isEmpty()) return message;
        com.liteclient.script.LiteScriptEngine.onChat(net.minecraft.client.Minecraft.getInstance(), incoming);

        int limit = Math.min(this.allMessages.size(), Math.max(1, cfg.compactChatWindow));
        for (int i = 0; i < limit; i++) {
            String prevText = this.allMessages.get(i).content().getString();
            int prevCount = liteclient$extractCount(prevText);
            String prevBase = prevCount > 1 ? liteclient$stripCount(prevText) : prevText;
            if (prevBase.equals(incoming)) {
                this.allMessages.remove(i);
                this.refreshTrimmedMessages();
                return message.copy().append(
                        Component.literal(" [x" + (prevCount + 1) + "]").withStyle(ChatFormatting.GRAY)
                );
            }
        }
        return message;
    }

    @Unique
    private static int liteclient$extractCount(String s) {
        if (s.length() < 6 || s.charAt(s.length() - 1) != ']') return 1;
        int open = s.lastIndexOf(" [x");
        if (open < 0 || open + 3 >= s.length() - 1) return 1;
        int val = 0;
        for (int i = open + 3; i < s.length() - 1; i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return 1;
            val = val * 10 + (c - '0');
            if (val > 9999) return 1;
        }
        return val >= 2 ? val : 1;
    }

    @Unique
    private static String liteclient$stripCount(String s) {
        int open = s.lastIndexOf(" [x");
        return open >= 0 ? s.substring(0, open) : s;
    }
}
