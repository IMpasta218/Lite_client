package com.liteclient.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class ModMenuBridge {
    private static final Map<String, Function<Screen, Screen>> FACTORIES = new ConcurrentHashMap<>();
    private static volatile boolean discovered = false;

    private ModMenuBridge() {}

    public static synchronized void discover() {
        discovered = true;
        FACTORIES.clear();
        if (!FabricLoader.getInstance().isModLoaded("modmenu")) return;
        try {
            for (EntrypointContainer<Object> c : FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class)) {
                String modId = c.getProvider().getMetadata().getId();
                try {
                    Object api = c.getEntrypoint();
                    if (api == null) continue;

                    Method getFactory = findMethod(api.getClass(), "getModConfigScreenFactory");
                    if (getFactory != null) {
                        Object f = getFactory.invoke(api);
                        if (f != null) {
                            Function<Screen, Screen> wrapped = wrap(modId, f);
                            if (wrapped != null) FACTORIES.put(modId, wrapped);
                        }
                    }

                    Method getProvided = findMethod(api.getClass(), "getProvidedConfigScreenFactories");
                    if (getProvided != null) {
                        Object m = getProvided.invoke(api);
                        if (m instanceof Map<?, ?> map) {
                            for (Map.Entry<?, ?> e : map.entrySet()) {
                                if (e.getKey() instanceof String id && e.getValue() != null) {
                                    Function<Screen, Screen> wrapped = wrap(id, e.getValue());
                                    if (wrapped != null) FACTORIES.putIfAbsent(id, wrapped);
                                }
                            }
                        }
                    }
                } catch (Throwable t) {
                    System.err.println("[LiteClient] ModMenu entrypoint failed for " + modId + ": " + t);
                }
            }
        } catch (Throwable t) {
            System.err.println("[LiteClient] ModMenu discovery failed: " + t);
        }
    }

    private static void ensureDiscovered() {
        if (!discovered) discover();
    }

    private static Function<Screen, Screen> wrap(String modId, Object factory) {
        Method create = findMethod(factory.getClass(), "create", Screen.class);
        if (create == null) return null;
        return parent -> {
            try {
                Object out = create.invoke(factory, parent);
                return out instanceof Screen s ? s : null;
            } catch (Throwable t) {
                System.err.println("[LiteClient] Config screen failed for " + modId + ": " + t);
                return null;
            }
        };
    }

    private static Method findMethod(Class<?> start, String name, Class<?>... params) {
        // 1. Prefer public interface method so Java lambdas never hit IllegalAccessException
        for (Class<?> cur = start; cur != null; cur = cur.getSuperclass()) {
            Method m = findInterfaceMethod(cur, name, params);
            if (m != null) return m;
        }
        // 2. Fall back to declaring class method
        for (Class<?> cur = start; cur != null; cur = cur.getSuperclass()) {
            try {
                Method m = cur.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {}
        }
        return null;
    }

    private static Method findInterfaceMethod(Class<?> type, String name, Class<?>... params) {
        for (Class<?> iface : type.getInterfaces()) {
            try {
                Method m = iface.getMethod(name, params);
                if (Modifier.isPublic(iface.getModifiers()) && Modifier.isPublic(m.getModifiers())) {
                    return m;
                }
            } catch (NoSuchMethodException ignored) {}
            Method nested = findInterfaceMethod(iface, name, params);
            if (nested != null) return nested;
        }
        return null;
    }

    public static boolean hasNativeScreen(String modId) {
        ensureDiscovered();
        return FACTORIES.containsKey(modId);
    }

    public static Screen createNativeScreen(String modId, Screen parent) {
        ensureDiscovered();
        Function<Screen, Screen> fn = FACTORIES.get(modId);
        return fn != null ? fn.apply(parent) : null;
    }
}
