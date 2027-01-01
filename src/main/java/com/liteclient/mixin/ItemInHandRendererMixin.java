package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Unique private static final float DEG2RAD = (float) (Math.PI / 180.0);
    @Unique private boolean liteclient$shieldPushed = false;
    @Unique private boolean liteclient$itemPushed = false;
    @Unique private final Quaternionf liteclient$rot = new Quaternionf();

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

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void liteclient$handPoseHead(
            LivingEntity entity, ItemStack stack, ItemDisplayContext ctx,
            PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci
    ) {
        this.liteclient$itemPushed = false;
        LiteConfig cfg = LiteConfig.get();
        if (!cfg.vmEnabled || stack.isEmpty()) return;
        if (ctx != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND && ctx != ItemDisplayContext.FIRST_PERSON_LEFT_HAND) return;

        Minecraft mc = Minecraft.getInstance();
        HumanoidArm mainArm = mc.options != null ? mc.options.mainHand().get() : HumanoidArm.RIGHT;
        boolean isRightHand = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        boolean isMain = (mainArm == HumanoidArm.RIGHT) == isRightHand;
        float sideSign = isRightHand ? 1.0f : -1.0f;

        boolean useMain = isMain || cfg.vmSync;
        float x = useMain ? cfg.vmMainX : cfg.vmOffX;
        float y = useMain ? cfg.vmMainY : cfg.vmOffY;
        float z = useMain ? cfg.vmMainZ : cfg.vmOffZ;
        float sc = useMain ? cfg.vmMainScale : cfg.vmOffScale;
        float rx = useMain ? cfg.vmMainRotX : cfg.vmOffRotX;
        float ry = useMain ? cfg.vmMainRotY : cfg.vmOffRotY;
        float rz = useMain ? cfg.vmMainRotZ : cfg.vmOffRotZ;

        // Mirror X & Y/Z rotations naturally for left-side rendering
        float sx = x * sideSign;
        float sry = ry * sideSign;
        float srz = rz * sideSign;
        if (sc <= 0.05f) sc = 1.0f;

        poseStack.pushPose();
        this.liteclient$itemPushed = true;
        if (sx != 0f || y != 0f || z != 0f) poseStack.translate(sx, y, z);
        if (rx != 0f || sry != 0f || srz != 0f) {
            this.liteclient$rot.rotationXYZ(rx * DEG2RAD, sry * DEG2RAD, srz * DEG2RAD);
            poseStack.mulPose(this.liteclient$rot);
        }
        if (Math.abs(sc - 1.0f) > 0.005f) poseStack.scale(sc, sc, sc);
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void liteclient$handPoseReturn(
            LivingEntity entity, ItemStack stack, ItemDisplayContext ctx,
            PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci
    ) {
        if (this.liteclient$itemPushed) {
            this.liteclient$itemPushed = false;
            poseStack.popPose();
        }
    }
}
