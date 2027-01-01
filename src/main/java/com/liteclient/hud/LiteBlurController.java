package com.liteclient.hud;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.PolyUI;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;

public final class LiteBlurController {
    private static final String[] STYLE_NAMES = {"Soft Blur", "Turn Vignette", "Speed Focus", "Hybrid"};
    private static float lastYaw = 0f, lastPitch = 0f, smoothYawVel = 0f, smoothPitchVel = 0f, smoothFactor = 0f;
    private static boolean initAng = false;
    private static long lastNs = 0L;

    private LiteBlurController() {}

    public static String styleName(int s) {
        return STYLE_NAMES[Math.floorMod(s, STYLE_NAMES.length)];
    }

    public static boolean shouldRunGpuBlur(Minecraft mc) {
        LiteConfig cfg = LiteConfig.get();
        if (!cfg.blurEnabled || cfg.lowSpecMode || mc.level == null || mc.player == null) return false;
        if (cfg.blurHideInGui && mc.gui.screen() != null) return false;
        if (cfg.blurStyle != 0 && cfg.blurStyle != 3) return false;
        float eff = cfg.blurStrength * (cfg.blurTurnOnly ? smoothFactor : 1.0f);
        return eff >= 0.10f;
    }

    public static void onRenderLevelEnd(GameRenderer renderer) {
        Minecraft mc = Minecraft.getInstance();
        updateVelocity(mc);
        if (shouldRunGpuBlur(mc)) {
            try { renderer.processBlurEffect(); } catch (Throwable ignored) {}
        }
    }

    private static void updateVelocity(Minecraft mc) {
        long now = System.nanoTime();
        float dt = lastNs == 0L ? 0.016f : Math.min(0.05f, (now - lastNs) / 1e9f);
        lastNs = now;
        if (mc == null || mc.player == null || mc.level == null) {
            initAng = false; smoothYawVel = 0f; smoothPitchVel = 0f; smoothFactor = 0f; return;
        }
        float yaw = mc.player.getYRot(), pitch = mc.player.getXRot();
        if (!initAng) { lastYaw = yaw; lastPitch = pitch; initAng = true; return; }
        float dy = yaw - lastYaw;
        while (dy > 180f) dy -= 360f;
        while (dy < -180f) dy += 360f;
        float dp = pitch - lastPitch;
        lastYaw = yaw; lastPitch = pitch;

        float k = Math.min(1.0f, dt * 12.0f);
        smoothYawVel += ((dy / Math.max(0.008f, dt)) - smoothYawVel) * k;
        smoothPitchVel += ((dp / Math.max(0.008f, dt)) - smoothPitchVel) * k;

        LiteConfig cfg = LiteConfig.get();
        float speed = (float) Math.sqrt(smoothYawVel * smoothYawVel + smoothPitchVel * smoothPitchVel);
        float thresh = 40.0f + cfg.blurTurnThreshold * 420.0f;
        float raw = Math.max(0.0f, Math.min(1.0f, (speed - thresh * 0.25f) / Math.max(30.0f, thresh)));
        if (mc.player.isSprinting() && cfg.blurStyle == 2) raw = Math.max(raw, 0.32f);
        smoothFactor += (raw - smoothFactor) * Math.min(1.0f, dt * 10.0f);
    }

    public static void renderOverlay(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LiteConfig cfg = LiteConfig.get();
        if (!cfg.blurEnabled || cfg.lowSpecMode || mc.level == null || mc.player == null) return;
        if (cfg.blurHideInGui && mc.gui.screen() != null) return;
        if (cfg.blurStyle == 0) return; // pure GPU blur handled in GameRendererMixin

        float eff = cfg.blurStrength * (cfg.blurTurnOnly ? smoothFactor : Math.max(0.35f, smoothFactor));
        if (eff < 0.02f) return;

        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        int maxA = Math.min(115, Math.round(eff * 110.0f));
        int baseCol = 0x05070C;
        int bands = 4;

        // Directional velocity edge smear (yaw/pitch weighted)
        float biasX = Math.max(-1f, Math.min(1f, smoothYawVel / 320f));
        float biasY = Math.max(-1f, Math.min(1f, smoothPitchVel / 240f));
        int sideBase = Math.max(12, w / 10);
        int vertBase = Math.max(10, h / 10);

        for (int i = 0; i < bands; i++) {
            float f = 1.0f - (float) i / bands;
            int a = Math.round(maxA * f * f);
            if (a <= 1) continue;
            int c = (a << 24) | baseCol;
            int lw = Math.round(sideBase * (1.0f + Math.max(0f, -biasX) * 0.9f)) / bands;
            int rw = Math.round(sideBase * (1.0f + Math.max(0f, biasX) * 0.9f)) / bands;
            int th = Math.round(vertBase * (1.0f + Math.max(0f, -biasY) * 0.9f)) / bands;
            int bh = Math.round(vertBase * (1.0f + Math.max(0f, biasY) * 0.9f)) / bands;
            g.fill(i * lw, 0, (i + 1) * lw, h, c);
            g.fill(w - (i + 1) * rw, 0, w - i * rw, h, c);
            g.fill(0, i * th, w, (i + 1) * th, c);
            g.fill(0, h - (i + 1) * bh, w, h - i * bh, c);
        }

        if (cfg.blurStyle == 2 && eff > 0.16f) {
            int sa = Math.min(55, Math.round(eff * 60.0f));
            int sc = PolyUI.withAlpha(PolyUI.ACCENT_HOVER, sa);
            int lx = Math.max(14, w / 14), ly = Math.max(12, h / 14);
            g.fill(0, h / 4, lx, h / 4 + 1, sc);
            g.fill(w - lx, h / 4, w, h / 4 + 1, sc);
            g.fill(0, (h * 3) / 4, lx, (h * 3) / 4 + 1, sc);
            g.fill(w - lx, (h * 3) / 4, w, (h * 3) / 4 + 1, sc);
            g.fill(w / 4, 0, w / 4 + 1, ly, sc);
            g.fill((w * 3) / 4, h - ly, (w * 3) / 4 + 1, h, sc);
        }
    }
}
