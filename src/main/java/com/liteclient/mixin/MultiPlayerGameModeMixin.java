package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.HudTracker;
import com.liteclient.hud.LiteCombatFlush;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin implements LiteCombatFlush.GameModeAccess {
    @Shadow private void ensureHasSentCarriedItem() { throw new AssertionError(); }

    @Override
    public void liteclient$syncCarriedItem() {
        this.ensureHasSentCarriedItem();
    }

    @Inject(method = "attack", at = @At("HEAD"))
    private void liteclient$onAttackHead(Player player, Entity target, CallbackInfo ci) {
        if (player == null || target == null) return;
        HudTracker.recordAttack(player, target);
        Minecraft mc = Minecraft.getInstance();
        LiteConfig cfg = LiteConfig.get();
        if (cfg.instantCombatFlush) this.ensureHasSentCarriedItem();
        if (cfg.opEnabled && mc.player == player) {
            int mult = Math.max(1, Math.min(4, cfg.opMultiplier));
            if (cfg.opAlwaysCrit) for (int i = 0; i < mult; i++) mc.player.crit(target);
            if (cfg.opAlwaysSharp) for (int i = 0; i < mult; i++) mc.player.magicCrit(target);
        }
    }

    @Inject(method = "attack", at = @At("RETURN"))
    private void liteclient$onAttackReturn(Player player, Entity target, CallbackInfo ci) {
        if (LiteConfig.get().instantCombatFlush) LiteCombatFlush.flushNow(Minecraft.getInstance());
    }

    @Inject(method = "piercingAttack", at = @At("HEAD"), require = 0)
    private void liteclient$onPierceHead(PiercingWeapon weapon, CallbackInfo ci) {
        if (LiteConfig.get().instantCombatFlush) this.ensureHasSentCarriedItem();
    }

    @Inject(method = "piercingAttack", at = @At("RETURN"), require = 0)
    private void liteclient$onPierceReturn(PiercingWeapon weapon, CallbackInfo ci) {
        if (LiteConfig.get().instantCombatFlush) LiteCombatFlush.flushNow(Minecraft.getInstance());
    }

    @Inject(method = "interact", at = @At("HEAD"))
    private void liteclient$onInteractHead(Player p, Entity e, EntityHitResult hit, InteractionHand h, CallbackInfoReturnable<InteractionResult> cir) {
        if (LiteConfig.get().instantCombatFlush) this.ensureHasSentCarriedItem();
    }

    @Inject(method = "interact", at = @At("RETURN"))
    private void liteclient$onInteractReturn(Player p, Entity e, EntityHitResult hit, InteractionHand h, CallbackInfoReturnable<InteractionResult> cir) {
        if (LiteConfig.get().instantCombatFlush) LiteCombatFlush.flushNow(Minecraft.getInstance());
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void liteclient$onUseHead(Player p, InteractionHand h, CallbackInfoReturnable<InteractionResult> cir) {
        if (LiteConfig.get().instantCombatFlush) this.ensureHasSentCarriedItem();
    }

    @Inject(method = "useItem", at = @At("RETURN"))
    private void liteclient$onUseReturn(Player p, InteractionHand h, CallbackInfoReturnable<InteractionResult> cir) {
        if (LiteConfig.get().instantCombatFlush) LiteCombatFlush.flushNow(Minecraft.getInstance());
    }

    @Inject(method = "releaseUsingItem", at = @At("RETURN"))
    private void liteclient$onReleaseReturn(Player p, CallbackInfo ci) {
        if (LiteConfig.get().instantCombatFlush) LiteCombatFlush.flushNow(Minecraft.getInstance());
    }
}
