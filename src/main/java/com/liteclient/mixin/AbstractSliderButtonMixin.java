package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.PolyUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin extends AbstractWidget {
    @Shadow protected double value;

    protected AbstractSliderButtonMixin(int x, int y, int w, int h, Component msg) { super(x, y, w, h, msg); }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void liteclient$polySlider(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (!LiteConfig.get().globalPolyUi) return;
        int x = this.getX(), y = this.getY(), w = this.getWidth(), h = this.getHeight();
        boolean hov = this.active && this.isHoveredOrFocused();
        int r = Math.min(6, h / 2);

        PolyUI.drawCard(g, x, y, w, h, r, PolyUI.withAlpha(PolyUI.INPUT_BG, 0xEC),
                hov ? PolyUI.ACCENT : PolyUI.BORDER_HOVER, PolyUI.SHEEN, false);

        double v = Math.max(0.0, Math.min(1.0, this.value));
        int fillW = Math.max(6, (int) Math.round((w - 4) * v));
        if (this.active && v > 0.004) {
            PolyUI.roundedFill(g, x + 2, y + 2, fillW, Math.max(4, h - 4), Math.max(2, r - 1),
                    PolyUI.withAlpha(hov ? PolyUI.ACCENT_HOVER : PolyUI.ACCENT, 0x99));
        }
        int kx = Math.max(x + 2, Math.min(x + w - 8, x + 2 + fillW - 3));
        PolyUI.roundedFill(g, kx, y + 2, 6, Math.max(4, h - 4), 3,
                this.active ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_DIM);

        Font font = Minecraft.getInstance().font;
        String label = font.plainSubstrByWidth(this.getMessage().getString(), Math.max(16, w - 12));
        g.centeredText(font, label, x + w / 2, y + (h - 8) / 2,
                this.active ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_DIM);
        ci.cancel();
    }
}
