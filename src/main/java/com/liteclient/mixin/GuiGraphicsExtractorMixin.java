package com.liteclient.mixin;

import com.liteclient.hud.LiteGuiThemeHelper;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {
    @Shadow public abstract void blit(RenderPipeline pipeline, Identifier id, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH, int color);
    @Shadow public abstract void blit(RenderPipeline pipeline, Identifier id, int x, int y, float u, float v, int w, int h, int texW, int texH, int color);

    @Unique private boolean liteclient$reenter = false;

    @Inject(
            method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void liteclient$tintContainerBlit13(
            RenderPipeline pipeline, Identifier id, int x, int y, float u, float v,
            int w, int h, int rw, int rh, int tw, int th, int color, CallbackInfo ci
    ) {
        if (this.liteclient$reenter) return;
        int next = LiteGuiThemeHelper.tintColor(id, color);
        if (next != color) {
            this.liteclient$reenter = true;
            try { this.blit(pipeline, id, x, y, u, v, w, h, rw, rh, tw, th, next); }
            finally { this.liteclient$reenter = false; }
            ci.cancel();
        }
    }

    @Inject(
            method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIII)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private void liteclient$tintContainerBlit11(
            RenderPipeline pipeline, Identifier id, int x, int y, float u, float v,
            int w, int h, int tw, int th, int color, CallbackInfo ci
    ) {
        if (this.liteclient$reenter) return;
        int next = LiteGuiThemeHelper.tintColor(id, color);
        if (next != color) {
            this.liteclient$reenter = true;
            try { this.blit(pipeline, id, x, y, u, v, w, h, tw, th, next); }
            finally { this.liteclient$reenter = false; }
            ci.cancel();
        }
    }

    @ModifyVariable(
            method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 2,
            require = 0
    )
    private int liteclient$adjustContainerTextColor(int color) {
        return LiteGuiThemeHelper.adjustLabelColor(color);
    }
}
