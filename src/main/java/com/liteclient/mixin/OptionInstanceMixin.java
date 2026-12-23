package com.liteclient.mixin;

import com.liteclient.config.PackManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OptionInstance.class)
public class OptionInstanceMixin<T> {
    private static final Double FULLBRIGHT_GAMMA = 10.0;

    @SuppressWarnings("unchecked")
    @Inject(method = "get", at = @At("RETURN"), cancellable = true)
    private void liteclient$onGetGamma(CallbackInfoReturnable<T> cir) {
        if (!PackManager.isFullbrightActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && (Object) this == mc.options.gamma()) {
            cir.setReturnValue((T) FULLBRIGHT_GAMMA);
        }
    }
}
