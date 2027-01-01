package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LiteCombatFlush;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Inventory.class)
public class InventoryMixin {
    @Inject(method = "setSelectedSlot", at = @At("RETURN"))
    private void liteclient$syncSelectedSlot(int slot, CallbackInfo ci) {
        if (!LiteConfig.get().instantCombatFlush) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && (Object) this == mc.player.getInventory() && mc.gameMode instanceof LiteCombatFlush.GameModeAccess gm) {
            gm.liteclient$syncCarriedItem();
            LiteCombatFlush.flushNow(mc);
        }
    }
}
