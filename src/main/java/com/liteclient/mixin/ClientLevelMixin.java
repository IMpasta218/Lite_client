package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {
    @Inject(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",
            at = @At("HEAD"), cancellable = true)
    private void liteclient$onAddParticle(ParticleOptions data, double x, double y, double z,
                                          double xd, double yd, double zd, CallbackInfo ci) {
        if (LiteConfig.get().hidePotionSwirls && data.getType() == ParticleTypes.ENTITY_EFFECT) {
            ci.cancel();
        }
    }
}
