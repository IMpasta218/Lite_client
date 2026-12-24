package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.LiteTitleScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public class GuiScreenMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void liteclient$onSetScreen(Screen screen, CallbackInfo ci) {
        if (LiteConfig.get().customTitleScreen && screen instanceof TitleScreen && !(screen instanceof LiteTitleScreen)) {
            if (LiteTitleScreen.bypassTitleRedirect) {
                LiteTitleScreen.bypassTitleRedirect = false;
                return;
            }
            ((Gui) (Object) this).setScreen(new LiteTitleScreen());
            ci.cancel();
        }
    }
}
