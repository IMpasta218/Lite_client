package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(QuadParticleRenderState.class)
public class QuadParticleRenderStateMixin {
    @ModifyVariable(method = "add", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int liteclient$fullbrightParticle(int packedLight) {
        LiteConfig cfg = LiteConfig.get();
        return (cfg.opEnabled && cfg.opFullbright) ? 0x00F000F0 : packedLight;
    }
}
