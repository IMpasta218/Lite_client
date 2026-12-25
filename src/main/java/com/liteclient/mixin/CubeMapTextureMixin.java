package com.liteclient.mixin;

import com.liteclient.gui.LitePanoramaManager;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CubeMapTexture.class)
public class CubeMapTextureMixin {
    @Inject(method = "loadContents", at = @At("HEAD"), cancellable = true)
    private void liteclient$customPanorama(ResourceManager manager, CallbackInfoReturnable<TextureContents> cir) {
        if (LitePanoramaManager.isCustomActive()) {
            TextureContents tc = LitePanoramaManager.buildContents();
            if (tc != null) cir.setReturnValue(tc);
        }
    }
}
