package com.liteclient.hud;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

import java.util.Locale;

public final class LiteChatHelper {
    public interface ChatAccess {
        void liteclient$copyAt(double mx, double my);
        void liteclient$deleteAt(double mx, double my);
    }

    public static volatile boolean allowNextClear = false;
    public static volatile boolean peekHeld = false;
    public static String searchQuery = "";
    public static String toast = "";
    public static long toastUntilNs = 0L;

    private LiteChatHelper() {}

    public static void showToast(String msg) {
        toast = msg == null ? "" : msg;
        toastUntilNs = System.nanoTime() + 1_600_000_000L;
    }

    public static String activeToast() {
        return (!toast.isEmpty() && System.nanoTime() < toastUntilNs) ? toast : "";
    }

    public static void applySearch(ChatComponent chat, String raw) {
        String q = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        searchQuery = q;
        if (chat == null) return;
        if (q.isEmpty()) {
            chat.setVisibleMessageFilter(msg -> true);
        } else {
            chat.setVisibleMessageFilter((GuiMessage msg) ->
                    msg != null && msg.content().getString().toLowerCase(Locale.ROOT).contains(q));
        }
    }

    public static void copyLineAt(ChatComponent chat, double mx, double my) {
        if (chat instanceof ChatAccess acc) acc.liteclient$copyAt(mx, my);
    }

    public static void deleteLineAt(ChatComponent chat, double mx, double my) {
        if (chat instanceof ChatAccess acc) acc.liteclient$deleteAt(mx, my);
    }
}
