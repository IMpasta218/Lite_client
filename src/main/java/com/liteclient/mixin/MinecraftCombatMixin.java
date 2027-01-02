package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LiteCombatFlush;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftCombatMixin implements LiteCombatFlush.McAccess {
    @Override public void liteclient$resetRightClickDelay() { this.rightClickDelay = 0; }
    @Shadow public int missTime;
    @Shadow private int rightClickDelay;
    @Shadow public LocalPlayer player;
    @Shadow public HitResult hitResult;

    @Inject(method = "startAttack", at = @At("HEAD"), require = 0)
    private void liteclient$clearMissTime(CallbackInfoReturnable<Boolean> cir) {
        if (LiteConfig.get().noMissDelay) {
            this.missTime = 0;
        }
    }

    @Inject(method = "startUseItem", at = @At("RETURN"), require = 0)
    private void liteclient$uncappedCrystalAnchorDelay(CallbackInfo ci) {
        if (this.player == null) return;
        LiteConfig cfg = LiteConfig.get();
        Item main = this.player.getMainHandItem().getItem();
        Item off = this.player.getOffhandItem().getItem();
        if (cfg.crystalOptimizer) {
            if (main == Items.END_CRYSTAL || off == Items.END_CRYSTAL) {
                this.rightClickDelay = 0;
                return;
            }
            if (main == Items.OBSIDIAN || off == Items.OBSIDIAN) {
                this.rightClickDelay = 2;
                return;
            }
        }
        if (cfg.anchorOptimizer) {
            if (main == Items.RESPAWN_ANCHOR || off == Items.RESPAWN_ANCHOR
                    || main == Items.GLOWSTONE || off == Items.GLOWSTONE) {
                this.rightClickDelay = 2;
                return;
            }
            if (this.hitResult instanceof BlockHitResult bhr
                    && this.player.level().getBlockState(bhr.getBlockPos()).getBlock() instanceof RespawnAnchorBlock) {
                this.rightClickDelay = 0;
            }
        }
    }
}
