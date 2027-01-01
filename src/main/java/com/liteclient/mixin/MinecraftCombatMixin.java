package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftCombatMixin {
    @Shadow public int missTime;

    @Inject(method = "startAttack", at = @At("HEAD"), require = 0)
    private void liteclient$clearMissTime(CallbackInfoReturnable<Boolean> cir) {
        if (LiteConfig.get().noMissDelay) {
            this.missTime = 0;
        }
    }
}
