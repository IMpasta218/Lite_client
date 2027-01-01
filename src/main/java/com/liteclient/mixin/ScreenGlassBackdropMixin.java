package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LiteGuiThemeHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public class ScreenGlassBackdropMixin {
    @Inject(method = "extractTransparentBackground", at = @At("HEAD"), cancellable = true)
    private void liteclient$glassBackdrop(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!((Object) this instanceof AbstractContainerScreen<?>)) return;
        if (!LiteGuiThemeHelper.isGlassMode()) return;
        int w = ((Screen) (Object) this).width;
        int h = ((Screen) (Object) this).height;
        int col = LiteConfig.get().guiThemeMode == 3 ? 0x2605070C : 0x1EFFFFFF;
        g.fill(0, 0, w, h, col);
        ci.cancel();
    }
}
