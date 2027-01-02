package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.HudTracker;
import com.liteclient.hud.LiteCombatFlush;
import net.minecraft.world.item.Items;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;
    @Unique private double liteclient$zoomRemX = 0.0, liteclient$zoomRemY = 0.0;
    @Unique private long liteclient$lastZoomTurnNs = 0L;

    @Inject(method = "onButton", at = @At("HEAD"))
    private void liteclient$onButton(long handle, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
        if (action != 1) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) return;
        int btn = buttonInfo.button();
        if (btn == InputConstants.MOUSE_BUTTON_LEFT) HudTracker.recordLeftClick();
        else if (btn == InputConstants.MOUSE_BUTTON_RIGHT) {
            HudTracker.recordRightClick();
            if (mc.player != null) {
                LiteConfig _cfg = LiteConfig.get();
                var _m = mc.player.getMainHandItem().getItem();
                var _o = mc.player.getOffhandItem().getItem();
                boolean _obs = _cfg.crystalOptimizer && (_m == Items.OBSIDIAN || _o == Items.OBSIDIAN);
                boolean _anc = _cfg.anchorOptimizer && (_m == Items.RESPAWN_ANCHOR || _o == Items.RESPAWN_ANCHOR || _m == Items.GLOWSTONE || _o == Items.GLOWSTONE);
                if (_obs || _anc) ((LiteCombatFlush.McAccess) (Object) mc).liteclient$resetRightClickDelay();
            }
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void liteclient$zoomScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() == null && HudTracker.handleZoomScroll(yOffset)) {
            ci.cancel();
        }
    }

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void liteclient$freelookTurn(double dt, CallbackInfo ci) {
        if (!HudTracker.isFreelookActive()) {
            if (LiteConfig.get().zoomEnabled && HudTracker.isZoomHeld()) {
                long now = System.nanoTime();
                double frameDt = this.liteclient$lastZoomTurnNs == 0L ? 0.016 : Math.min(0.05, Math.max(0.001, (now - this.liteclient$lastZoomTurnNs) * 1e-9));
                this.liteclient$lastZoomTurnNs = now;
                double sensScale = Math.max(0.06, Math.min(1.0, HudTracker.getCurrentZoomMult()));
                this.liteclient$zoomRemX += this.accumulatedDX * sensScale;
                this.liteclient$zoomRemY += this.accumulatedDY * sensScale;
                double alpha = 1.0 - Math.exp(-frameDt * 20.0);
                double outX = this.liteclient$zoomRemX * alpha;
                double outY = this.liteclient$zoomRemY * alpha;
                this.liteclient$zoomRemX -= outX;
                this.liteclient$zoomRemY -= outY;
                this.accumulatedDX = outX;
                this.accumulatedDY = outY;
            } else {
                this.liteclient$zoomRemX = 0.0;
                this.liteclient$zoomRemY = 0.0;
                this.liteclient$lastZoomTurnNs = 0L;
            }
            return;
        }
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
