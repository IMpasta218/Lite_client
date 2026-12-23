package com.liteclient.config;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class PackManager {
    private static volatile boolean fullbrightActive = false;

    private PackManager() {}

    public static boolean isFullbrightActive() {
        return LiteConfig.get().fullbright || fullbrightActive;
    }

    public static void sync(Minecraft mc) {
        boolean cfgFb = LiteConfig.get().fullbright;
        if (mc == null || mc.getResourcePackRepository() == null) {
            fullbrightActive = cfgFb;
            return;
        }
        fullbrightActive = cfgFb || isPackEnabled(mc.getResourcePackRepository(), "fullbright");
    }

    public static boolean isPackEnabled(String shortName) {
        if ("fullbright".equals(shortName) && LiteConfig.get().fullbright) return true;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getResourcePackRepository() == null) return false;
        return isPackEnabled(mc.getResourcePackRepository(), shortName);
    }

    private static boolean isPackEnabled(PackRepository repo, String shortName) {
        String id = findPackId(repo, shortName);
        return id != null && repo.getSelectedIds().contains(id);
    }

    public static void togglePack(String shortName, boolean reloadTextures) {
        boolean isFb = "fullbright".equals(shortName);
        if (isFb) {
            LiteConfig cfg = LiteConfig.get();
            cfg.fullbright = !cfg.fullbright;
            fullbrightActive = cfg.fullbright;
            LiteConfig.save();
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getResourcePackRepository() == null) return;
        PackRepository repo = mc.getResourcePackRepository();
        repo.reload();

        String id = findPackId(repo, shortName);
        if (id == null) {
            System.out.println("[LiteClient] Built-in pack not found for '" + shortName + "'. Available: " + repo.getAvailableIds());
            return;
        }

        List<String> selected = new ArrayList<>(repo.getSelectedIds());
        boolean enable = isFb ? LiteConfig.get().fullbright : !selected.contains(id);
        if (enable) {
            if (!selected.contains(id)) selected.add(id);
        } else {
            selected.remove(id);
        }

        repo.setSelected(selected);
        mc.options.updateResourcePacks(repo);
        if (!isFb && reloadTextures) {
            mc.reloadResourcePacks();
        }
    }

    private static String findPackId(PackRepository repo, String shortName) {
        String lower = shortName.toLowerCase(Locale.ROOT);
        for (String id : repo.getAvailableIds()) {
            String lid = id.toLowerCase(Locale.ROOT);
            if (lid.equals("liteclient:" + lower) || (lid.contains("liteclient") && lid.contains(lower))) {
                return id;
            }
        }
        return null;
    }
}
