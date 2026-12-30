package com.liteclient.mixin;

import net.minecraft.client.gui.components.PlayerSkinWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerSkinWidget.class)
public interface PlayerSkinWidgetAccessor {
    @Accessor("rotationX") float liteclient$getRotX();
    @Accessor("rotationX") void liteclient$setRotX(float x);
    @Accessor("rotationY") float liteclient$getRotY();
    @Accessor("rotationY") void liteclient$setRotY(float y);
}
