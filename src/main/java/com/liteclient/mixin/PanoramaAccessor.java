package com.liteclient.mixin;

import net.minecraft.client.renderer.Panorama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Panorama.class)
public interface PanoramaAccessor {
    @Accessor("spin")
    float liteclient$getSpin();

    @Accessor("spin")
    void liteclient$setSpin(float spin);

    @Accessor("shouldSpin")
    void liteclient$setShouldSpin(boolean shouldSpin);
}
