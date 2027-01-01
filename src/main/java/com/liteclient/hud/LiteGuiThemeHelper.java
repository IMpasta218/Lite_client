package com.liteclient.hud;

import com.liteclient.config.LiteConfig;
import net.minecraft.resources.Identifier;

public final class LiteGuiThemeHelper {
    private static final String[] NAMES = {"Vanilla", "Dark", "Light", "Glass Dark", "Glass Light"};
    public static boolean inContainerLabels = false;

    private LiteGuiThemeHelper() {}

    public static String modeName(int mode) {
        return NAMES[Math.floorMod(mode, NAMES.length)];
    }

    public static boolean isDarkMode() {
        int m = LiteConfig.get().guiThemeMode;
        return m == 1 || m == 3;
    }

    public static boolean isGlassMode() {
        int m = LiteConfig.get().guiThemeMode;
        return m == 3 || m == 4;
    }

    public static boolean isContainerTexture(Identifier id) {
        if (id == null) return false;
        String path = id.getPath();
        return path.startsWith("textures/gui/container/")
                || path.startsWith("textures/gui/sprites/container/");
    }

    public static int tintColor(Identifier id, int original) {
        int m = LiteConfig.get().guiThemeMode;
        if (m == 0 || !isContainerTexture(id)) return original;
        if (original != -1 && original != 0xFFFFFFFF) return original;
        return switch (m) {
            case 1 -> 0xFF424A5C; // Dark slate
            case 2 -> 0xFFF4F8FF; // Crisp light
            case 3 -> 0x8E384052; // See-through dark glass
            case 4 -> 0x8EF2F7FF; // See-through light frosted glass
            default -> original;
        };
    }

    public static int adjustLabelColor(int color) {
        if (!inContainerLabels || !isDarkMode()) return color;
        int r = (color >>> 16) & 255;
        int g = (color >>> 8) & 255;
        int b = color & 255;
        int a = color & 0xFF000000;
        int luma = (r * 299 + g * 587 + b * 114) / 1000;
        if (luma < 110) return (a == 0 ? 0xFF000000 : a) | 0x00E8EEF8;
        return color;
    }
}
