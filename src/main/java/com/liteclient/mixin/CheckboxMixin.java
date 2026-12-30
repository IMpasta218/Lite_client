package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.PolyUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Checkbox.class)
public abstract class CheckboxMixin extends AbstractButton {
    @Shadow public abstract boolean selected();

    protected CheckboxMixin(int x, int y, int w, int h, Component msg) { super(x, y, w, h, msg); }

    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void liteclient$polyCheckbox(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (!LiteConfig.get().globalPolyUi) return;
        boolean on = this.selected();
        boolean hov = this.active && this.isHoveredOrFocused();
        int x = this.getX(), y = this.getY(), h = this.getHeight();
        int sw = 24, sh = 12, sy = y + (h - sh) / 2;

        int trackBg = on ? (hov ? PolyUI.ACCENT_HOVER : PolyUI.ACCENT) : PolyUI.INPUT_BG;
        int trackBd = on ? PolyUI.ACCENT_HOVER : (hov ? PolyUI.ACCENT : PolyUI.BORDER_HOVER);
        PolyUI.roundedFill(g, x, sy, sw, sh, 6, trackBg);
        PolyUI.roundedOutline(g, x, sy, sw, sh, 6, trackBd);
        int knobCol = on ? (PolyUI.isLightColor(trackBg) ? 0xFF0A0D14 : PolyUI.TEXT_PRIMARY) : PolyUI.TEXT_MUTED;
        PolyUI.roundedFill(g, x + (on ? 14 : 2), sy + 2, 8, 8, 4, knobCol);

        Font font = Minecraft.getInstance().font;
        String msg = this.getMessage().getString();
        if (!msg.isEmpty()) {
            g.text(font, msg, x + sw + 6, y + (h - 8) / 2,
                    this.active ? (on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED) : PolyUI.TEXT_DIM, false);
        }
        ci.cancel();
    }
}
