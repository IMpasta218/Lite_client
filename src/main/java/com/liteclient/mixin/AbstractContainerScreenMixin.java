package com.liteclient.mixin;

import com.liteclient.hud.LiteGuiThemeHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin {
    @Inject(method = "extractLabels", at = @At("HEAD"))
    private void liteclient$labelsStart(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
        LiteGuiThemeHelper.inContainerLabels = true;
    }

    @Inject(method = "extractLabels", at = @At("RETURN"))
    private void liteclient$labelsEnd(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
        LiteGuiThemeHelper.inContainerLabels = false;
    }
}
