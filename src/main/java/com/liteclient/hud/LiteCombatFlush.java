package com.liteclient.hud;

import com.liteclient.mixin.ClientCommonPacketListenerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;

public final class LiteCombatFlush {
    public interface McAccess {
        void liteclient$resetRightClickDelay();
    }

    public interface GameModeAccess {
        void liteclient$syncCarriedItem();
    }

    private static final ClassValue<Boolean> COMBAT_PACKET_CACHE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            String n = type.getSimpleName();
            return n.contains("Interact")
                    || n.contains("Attack")
                    || n.contains("Pierc")
                    || n.contains("Swing")
                    || n.contains("CarriedItem")
                    || n.contains("UseItem")
                    || n.contains("PlayerAction");
        }
    };

    private LiteCombatFlush() {}

    public static boolean isCombatPacket(Packet<?> packet) {
        return packet != null && COMBAT_PACKET_CACHE.get(packet.getClass());
    }

    public static void flushNow(Minecraft mc) {
        if (mc == null) return;
        ClientPacketListener listener = mc.getConnection();
        if (listener == null) return;
        Connection conn = ((ClientCommonPacketListenerAccessor) listener).liteclient$getConnection();
        if (conn != null) conn.flushChannel();
    }
}
