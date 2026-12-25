package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LitePhotoMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screenshot.class)
public class ScreenshotMixin {
    @Inject(method = "grab(Lnet/minecraft/client/Minecraft;Z)V", at = @At("HEAD"), cancellable = true)
    private static void liteclient$enhanceF2(Minecraft mc, boolean isHuge, CallbackInfo ci) {
        if (!isHuge && LiteConfig.get().photoHookF2 && !LitePhotoMode.isCapturing()) {
            LitePhotoMode.capture(mc);
            ci.cancel();
        }
    }
}
