package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Unique
    private boolean liteclient$shieldPushed = false;

    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void liteclient$onShieldHead(
            AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
            float swingProgress, ItemStack stack, float equipProgress,
            PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci
    ) {
        float off = LiteConfig.get().lowShieldOffset;
        if (off > 0.001f && stack.is(Items.SHIELD)) {
            poseStack.pushPose();
            poseStack.translate(0.0f, -off * 0.45f, 0.0f);
            this.liteclient$shieldPushed = true;
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void liteclient$onShieldReturn(
            AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
            float swingProgress, ItemStack stack, float equipProgress,
            PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci
    ) {
        if (this.liteclient$shieldPushed) {
            this.liteclient$shieldPushed = false;
            poseStack.popPose();
        }
    }
}
