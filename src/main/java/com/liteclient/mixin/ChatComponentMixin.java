package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @ModifyConstant(
            method = {"addMessageToQueue", "addMessageToDisplayQueue"},
            constant = @Constant(intValue = 100),
            require = 1
    )
    private int liteclient$longerChatHistory(int original) {
        return Math.max(100, LiteConfig.get().chatHistoryLimit);
    }
}
