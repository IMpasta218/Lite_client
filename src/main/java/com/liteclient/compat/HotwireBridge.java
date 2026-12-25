package com.liteclient.compat;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public final class HotwireBridge {
    private static boolean promptShown = false;

    private HotwireBridge() {}

    public static boolean isAvailable() {
        return FabricLoader.getInstance().isModLoaded("hotwire");
    }

    public static boolean isLiveSwitchable(String modId) {
        if (!isAvailable() || modId == null) return false;
        try {
            Object api = getApi();
            if (api == null) return false;
            Object mods = api.getClass().getMethod("getMods").invoke(api);
            if (mods instanceof Iterable<?> it) {
                for (Object m : it) {
                    String id = String.valueOf(m.getClass().getMethod("id").invoke(m));
                    if (modId.equals(id)) {
                        Object sw = m.getClass().getMethod("switchable").invoke(m);
                        return Boolean.TRUE.equals(sw);
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static void toggleLive(String modId, boolean turnOn, Consumer<String> onResult) {
        try {
            Object api = getApi();
            if (api == null) { onResult.accept("Hotwire unavailable"); return; }
            if (!promptShown) {
                promptShown = true;
                api.getClass().getMethod("showPrompt").invoke(api);
            }
            Method m = api.getClass().getMethod(turnOn ? "turnOn" : "turnOff", List.class);
            Object fut = m.invoke(api, List.of(modId));
            if (fut instanceof CompletableFuture<?> cf) {
                cf.thenAccept(res -> {
                    try {
                        Object msg = res != null ? res.getClass().getMethod("message").invoke(res) : null;
                        onResult.accept(msg != null ? String.valueOf(msg) : (turnOn ? "Enabled live" : "Disabled live"));
                    } catch (Throwable t) {
                        onResult.accept("Switched");
                    }
                });
            } else {
                onResult.accept("Switched");
            }
        } catch (Throwable t) {
            onResult.accept("Hotwire failed: " + t.getClass().getSimpleName());
        }
    }

    private static Object getApi() throws Exception {
        Class<?> cls = Class.forName("dev.moon.hotwire.api.HotwireApi");
        return cls.getMethod("getInstance").invoke(null);
    }
}
