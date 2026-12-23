package com.liteclient.mixin;

import com.liteclient.auth.AccountManager;
import com.liteclient.config.LiteConfig;
import com.liteclient.skin.ElyBySkinManager;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerInfo.class)
public class PlayerInfoMixin {
    @Shadow @Final private GameProfile profile;

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void liteclient$onGetSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        if (!LiteConfig.get().elyBySkinsEnabled) return;
        String name = this.profile.name();
        if (name == null || name.isBlank()) return;
        boolean isSelf = name.equalsIgnoreCase(Minecraft.getInstance().getUser().getName());
        if ((isSelf && AccountManager.isCurrentElyBy()) || LiteConfig.get().elyBySkinsForAll) {
            PlayerSkin ely = ElyBySkinManager.getOrFetch(name);
            if (ely != null) cir.setReturnValue(ely);
        }
    }
}
