package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
    @Unique
    private static boolean liteclient$firePushed = false;

    @Inject(method = "submitFire", at = @At("HEAD"), cancellable = true)
    private static void liteclient$onSubmitFireHead(
            PoseStack poseStack, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci
    ) {
        float off = LiteConfig.get().lowFireOffset;
        if (off >= 0.99f) {
            ci.cancel();
            return;
        }
        if (off > 0.001f) {
            poseStack.pushPose();
            poseStack.translate(0.0f, -off * 0.55f, 0.0f);
            liteclient$firePushed = true;
        }
    }

    @Inject(method = "submitFire", at = @At("RETURN"))
    private static void liteclient$onSubmitFireReturn(
            PoseStack poseStack, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci
    ) {
        if (liteclient$firePushed) {
            liteclient$firePushed = false;
            poseStack.popPose();
        }
    }
}
