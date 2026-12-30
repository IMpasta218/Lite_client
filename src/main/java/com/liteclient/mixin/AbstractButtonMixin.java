package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.FlatButton;
import com.liteclient.gui.PolyUI;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin extends AbstractWidget {
    protected AbstractButtonMixin(int x, int y, int w, int h, Component msg) { super(x, y, w, h, msg); }

    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void liteclient$polyButton(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!LiteConfig.get().globalPolyUi) return;
        Object self = this;
        if (self instanceof FlatButton || self instanceof Checkbox) return;

        int r = Math.min(6, Math.min(this.getWidth(), this.getHeight()) / 2);
        int bg, bd, sheen;
        if (!this.active) {
            bg = PolyUI.withAlpha(PolyUI.INPUT_BG, 0xD8);
            bd = PolyUI.BORDER;
            sheen = 0;
        } else if (this.isHoveredOrFocused()) {
            bg = PolyUI.lerpColor(PolyUI.CARD_HOVER, PolyUI.ACCENT, 0.22f);
            bd = PolyUI.ACCENT;
            sheen = PolyUI.SHEEN_BRIGHT;
        } else {
            bg = PolyUI.withAlpha(PolyUI.CARD_BG, 0xE8);
            bd = PolyUI.BORDER_HOVER;
            sheen = PolyUI.SHEEN;
        }
        PolyUI.drawCard(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), r, bg, bd, sheen, false);
        ci.cancel();
    }
}
