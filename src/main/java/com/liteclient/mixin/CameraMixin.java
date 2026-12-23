package com.liteclient.mixin;

import com.liteclient.hud.HudTracker;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public class CameraMixin {
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void liteclient$onCalculateFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        float mult = HudTracker.getZoomMultiplier();
        if (mult < 0.999f) cir.setReturnValue(cir.getReturnValue() * mult);
    }
}
