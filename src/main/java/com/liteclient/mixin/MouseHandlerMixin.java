package com.liteclient.mixin;

import com.liteclient.hud.HudTracker;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    @Inject(method = "onButton", at = @At("HEAD"))
    private void liteclient$onButton(long handle, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
        if (action != 1) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) return;
        int btn = buttonInfo.button();
        if (btn == InputConstants.MOUSE_BUTTON_LEFT) HudTracker.recordLeftClick();
        else if (btn == InputConstants.MOUSE_BUTTON_RIGHT) HudTracker.recordRightClick();
    }

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void liteclient$freelookTurn(double dt, CallbackInfo ci) {
        if (!HudTracker.isFreelookActive()) return;
        Minecraft mc = Minecraft.getInstance();
        double s = mc.options.sensitivity().get() * 0.6 + 0.2;
        double m = s * s * s * 8.0 * 0.15;
        float invX = mc.options.invertMouseX().get() ? -1.0f : 1.0f;
        float invY = mc.options.invertMouseY().get() ? -1.0f : 1.0f;
        HudTracker.addFreelookDelta((float) (this.accumulatedDX * m * invX), (float) (this.accumulatedDY * m * invY));
        this.accumulatedDX = 0.0;
        this.accumulatedDY = 0.0;
        ci.cancel();
    }
}
