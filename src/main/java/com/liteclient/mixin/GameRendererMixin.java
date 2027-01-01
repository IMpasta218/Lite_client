package com.liteclient.mixin;

import com.liteclient.hud.LiteBlurController;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void liteclient$onRenderLevelEnd(DeltaTracker deltaTracker, CallbackInfo ci) {
        LiteBlurController.onRenderLevelEnd((GameRenderer) (Object) this);
    }
}
