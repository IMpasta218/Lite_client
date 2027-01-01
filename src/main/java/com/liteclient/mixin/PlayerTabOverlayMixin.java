package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.PolyUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
    private void liteclient$numericPing(GuiGraphicsExtractor g, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
        if (!LiteConfig.get().tabNumericPing || info == null) return;
        int ping = info.getLatency();
        String txt = ping < 0 ? "?" : (ping + "ms");
        int col = ping < 0 ? PolyUI.TEXT_DIM
                : (ping < 80 ? PolyUI.GREEN : (ping < 160 ? PolyUI.AMBER : (ping < 260 ? 0xFFF97316 : PolyUI.DANGER)));
        Font font = Minecraft.getInstance().font;
        float sc = 0.72f;
        int right = x + width - 1;
        int drawY = y + 1;
        int tx = right - Math.round(font.width(txt) * sc);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float) tx, (float) drawY);
            g.pose().scale(sc, sc);
            g.text(font, txt, 0, 0, col, true);
        } finally {
            g.pose().popMatrix();
        }
        ci.cancel();
    }
}
