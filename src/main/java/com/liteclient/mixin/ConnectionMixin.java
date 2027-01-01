package com.liteclient.mixin;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LiteCombatFlush;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Shadow public abstract void flushChannel();

    @Inject(method = "sendPacket", at = @At("RETURN"), require = 0)
    private void liteclient$flushCombatPacket(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        if (LiteConfig.get().instantCombatFlush && LiteCombatFlush.isCombatPacket(packet)) {
            this.flushChannel();
        }
    }
}
