package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.PolyUI;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
public abstract class EditBoxMixin extends AbstractWidget {
    @Shadow private boolean bordered;
    @Unique private boolean liteclient$wasBordered = false;

    protected EditBoxMixin(int x, int y, int w, int h, Component msg) { super(x, y, w, h, msg); }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void liteclient$polyEditHead(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        this.liteclient$wasBordered = false;
        if (!LiteConfig.get().globalPolyUi || !this.bordered || !this.visible) return;
        this.liteclient$wasBordered = true;
        this.bordered = false;
        int x = this.getX(), y = this.getY(), w = this.getWidth(), h = this.getHeight();
        int r = Math.min(6, h / 2);
        PolyUI.drawCard(g, x, y, w, h, r, PolyUI.withAlpha(PolyUI.INPUT_BG, 0xEE),
                this.isFocused() ? PolyUI.ACCENT : (this.isHovered() ? PolyUI.BORDER_HOVER : PolyUI.BORDER), 0, false);
        g.pose().pushMatrix();
        g.pose().translate(4.0f, Math.max(0.0f, (h - 8) * 0.5f));
    }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void liteclient$polyEditReturn(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (!this.liteclient$wasBordered) return;
        g.pose().popMatrix();
        this.bordered = true;
        this.liteclient$wasBordered = false;
    }
}
