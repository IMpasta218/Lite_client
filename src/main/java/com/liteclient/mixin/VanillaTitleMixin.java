package com.liteclient.mixin;

import com.liteclient.gui.FlatButton;
import com.liteclient.gui.LiteTitleScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class VanillaTitleMixin extends Screen {
    protected VanillaTitleMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void liteclient$addLiteUiButton(CallbackInfo ci) {
        this.addRenderableWidget(new FlatButton(
                this.width - 78, 8, 70, 20,
                Component.literal("Lite UI"), 0xFF3B6FF5,
                b -> this.minecraft.gui.setScreen(new LiteTitleScreen())
        ));
    }
}
