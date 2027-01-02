package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.config.PackManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
    @Unique
    private static boolean liteclient$shouldHide(ParticleOptions opts, double x, double y, double z) {
        LiteConfig cfg = LiteConfig.get();
        boolean noExp = PackManager.isNoExplosionsActive();
        if (!cfg.opEnabled && !cfg.hidePotionSwirls && !noExp) return false;
        Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(opts.getType());
        if (id == null) return false;
        String path = id.getPath();

        if (cfg.hidePotionSwirls && (path.equals("entity_effect") || path.equals("ambient_entity_effect"))) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.options.getCameraType().isFirstPerson()) {
                double dx = x - mc.player.getX(), dy = y - mc.player.getEyeY(), dz = z - mc.player.getZ();
                if (dx * dx + dy * dy + dz * dz < 3.4) return true;
            }
        }
        if (noExp && (path.equals("explosion") || path.equals("explosion_emitter") || path.equals("flash"))) return true;
        if (!cfg.opEnabled) return false;
        if (cfg.opHideBlockBreak && (path.equals("block") || path.equals("block_crumble") || path.equals("block_marker") || path.equals("dust_pillar"))) return true;
        if (cfg.opHideExplosions && (path.equals("explosion") || path.equals("explosion_emitter"))) return true;
        if (cfg.opHideRain && (path.equals("rain") || path.equals("splash"))) return true;
        if (cfg.opHidePortal && (path.equals("portal") || path.equals("reverse_portal") || path.equals("end_rod"))) return true;
        if (cfg.opHideSmoke && (path.equals("smoke") || path.equals("large_smoke") || path.equals("campfire_cosy_smoke") || path.equals("campfire_signal_smoke"))) return true;
        return false;
    }

    @Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
    private void liteclient$filterParticle(ParticleOptions opts, double x, double y, double z, double xd, double yd, double zd, CallbackInfoReturnable<Particle> cir) {
        if (opts != null && liteclient$shouldHide(opts, x, y, z)) cir.setReturnValue(null);
    }

    @Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("RETURN"))
    private void liteclient$scaleParticle(ParticleOptions opts, double x, double y, double z, double xd, double yd, double zd, CallbackInfoReturnable<Particle> cir) {
        LiteConfig cfg = LiteConfig.get();
        Particle p = cir.getReturnValue();
        if (p != null && cfg.opEnabled && Math.abs(cfg.opScale - 1.0f) > 0.02f) {
            p.scale(cfg.opScale);
        }
    }
}
