package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.HudTracker;
import com.liteclient.hud.LiteCombatFlush;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin implements LiteCombatFlush.GameModeAccess {
    @Shadow private void ensureHasSentCarriedItem() { throw new AssertionError(); }

    @Unique private BlockPos liteclient$lastAnchorPos = null;
    @Unique private long liteclient$lastAnchorNs = 0L;
    @Unique private BlockPos liteclient$lastPlacedAnchorPos = null;
    @Unique private long liteclient$lastPlacedAnchorNs = 0L;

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
        if (cfg.instantCombatFlush || cfg.crystalOptimizer) this.ensureHasSentCarriedItem();
        if (cfg.opEnabled && mc.player == player) {
            int mult = Math.max(1, Math.min(4, cfg.opMultiplier));
            if (cfg.opAlwaysCrit) for (int i = 0; i < mult; i++) mc.player.crit(target);
            if (cfg.opAlwaysSharp) for (int i = 0; i < mult; i++) mc.player.magicCrit(target);
        }
    }

    @Inject(method = "attack", at = @At("RETURN"))
    private void liteclient$onAttackReturn(Player player, Entity target, CallbackInfo ci) {
        LiteConfig cfg = LiteConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (cfg.instantCombatFlush || cfg.crystalOptimizer) LiteCombatFlush.flushNow(mc);
        if (cfg.crystalOptimizer && target instanceof EndCrystal && mc.player == player) {
            if (!player.hasEffect(MobEffects.WEAKNESS) || !player.getMainHandItem().isEmpty()) {
                target.discard();
            }
        }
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

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void liteclient$onUseOnHead(LocalPlayer p, InteractionHand h, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        LiteConfig cfg = LiteConfig.get();
        if (cfg.anchorOptimizer && p != null && hit != null) {
            BlockPos pos = hit.getBlockPos();
            BlockState st = p.level().getBlockState(pos);
            var held = p.getItemInHand(h).getItem();
            long nowNs = System.nanoTime();
            if (held == Items.RESPAWN_ANCHOR) {
                if (st.getBlock() instanceof RespawnAnchorBlock && pos.equals(this.liteclient$lastPlacedAnchorPos) && (nowNs - this.liteclient$lastPlacedAnchorNs) < 180_000_000L) {
                    cir.setReturnValue(InteractionResult.FAIL);
                    return;
                }
                this.liteclient$lastPlacedAnchorPos = pos.relative(hit.getDirection()).immutable();
                this.liteclient$lastPlacedAnchorNs = nowNs;
            }
            boolean holdingGlow = held == Items.GLOWSTONE;
            if (holdingGlow) {
                long now = System.nanoTime();
                if (st.getBlock() instanceof RespawnAnchorBlock) {
                    if (st.getValue(RespawnAnchorBlock.CHARGE) >= 1
                            || (pos.equals(this.liteclient$lastAnchorPos) && (now - this.liteclient$lastAnchorNs) < 250_000_000L)) {
                        cir.setReturnValue(InteractionResult.FAIL);
                        return;
                    }
                    this.liteclient$lastAnchorPos = pos.immutable();
                    this.liteclient$lastAnchorNs = now;
                } else if ((now - this.liteclient$lastAnchorNs) < 160_000_000L) {
                    cir.setReturnValue(InteractionResult.FAIL);
                    return;
                }
            } else if (st.getBlock() instanceof RespawnAnchorBlock) {
                this.liteclient$lastAnchorPos = null;
                this.liteclient$lastAnchorNs = 0L;
            }
        }
        if (cfg.instantCombatFlush || cfg.crystalOptimizer || cfg.anchorOptimizer) this.ensureHasSentCarriedItem();
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void liteclient$onUseOnReturn(LocalPlayer p, InteractionHand h, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        LiteConfig cfg = LiteConfig.get();
        if (cfg.instantCombatFlush || cfg.crystalOptimizer || cfg.anchorOptimizer) LiteCombatFlush.flushNow(Minecraft.getInstance());
    }

    @Inject(method = "releaseUsingItem", at = @At("RETURN"))
    private void liteclient$onReleaseReturn(Player p, CallbackInfo ci) {
        if (LiteConfig.get().instantCombatFlush) LiteCombatFlush.flushNow(Minecraft.getInstance());
    }
}
