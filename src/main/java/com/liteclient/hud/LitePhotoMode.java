package com.liteclient.hud;

import com.liteclient.config.LiteConfig;
import com.liteclient.gui.PolyUI;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;

public final class LitePhotoMode {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");
    private static final String[] RES_NAMES = {"Native", "2K", "4K", "8K"};
    private static volatile boolean capturing = false;
    private static volatile String toastTitle = "", toastSub = "";
    private static volatile long toastUntilMs = 0L;

    private LitePhotoMode() {}

    public static boolean isCapturing() { return capturing; }
    public static String resName(int mode) { return RES_NAMES[Math.max(0, Math.min(3, mode))]; }

    public static void capture(Minecraft mc) {
        if (mc == null || capturing) return;
        LiteConfig cfg = LiteConfig.get();
        Window win = mc.getWindow();
        int oldW = win.getWidth(), oldH = win.getHeight();
        int[] target = targetDims(cfg.photoResMode, oldW, oldH);
        int gpuW = Math.min(target[0], 3840), gpuH = Math.min(target[1], 2160);
        boolean resized = false;
        capturing = true;

        try {
            if (gpuW > oldW || gpuH > oldH) {
                try {
                    win.setWidth(gpuW);
                    win.setHeight(gpuH);
                    mc.resizeGui();
                    resized = true;
                } catch (Throwable t) {
                    win.setWidth(oldW); win.setHeight(oldH);
                    try { mc.resizeGui(); } catch (Throwable ignored) {}
                    resized = false;
                }
            }
            if (resized || cfg.photoHideHud) {
                mc.gameRenderer.render(mc.getDeltaTracker(), true);
            }
            final boolean wasResized = resized;
            final int outW = target[0], outH = target[1];
            final boolean fx = cfg.photoFxEnabled;
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), img -> {
                if (wasResized) {
                    win.setWidth(oldW); win.setHeight(oldH);
                    mc.resizeGui();
                }
                capturing = false;
                CompletableFuture.runAsync(() -> processAndSave(mc, img, outW, outH, fx));
            });
        } catch (Throwable t) {
            if (resized) { win.setWidth(oldW); win.setHeight(oldH); try { mc.resizeGui(); } catch (Throwable ignored) {} }
            capturing = false;
            showToast("Photo Failed", t.getClass().getSimpleName());
        }
    }

    private static int[] targetDims(int mode, int nw, int nh) {
        return switch (mode) {
            case 1 -> new int[]{2560, 1440};
            case 2 -> new int[]{3840, 2160};
            case 3 -> new int[]{7680, 4320};
            default -> new int[]{Math.max(1, nw), Math.max(1, nh)};
        };
    }

    private static void showToast(String title, String sub) {
        toastTitle = title; toastSub = sub;
        toastUntilMs = System.currentTimeMillis() + 3600L;
    }

    public static void renderToast(GuiGraphicsExtractor g, Minecraft mc) {
        long rem = toastUntilMs - System.currentTimeMillis();
        if (rem <= 0L || toastTitle.isEmpty()) return;
        float alphaF = Math.min(1.0f, Math.min(rem / 450.0f, (3600L - rem) / 220.0f));
        int a = Math.max(15, Math.min(245, Math.round(alphaF * 235.0f)));
        int tw = Math.max(mc.font.width(toastTitle), mc.font.width(toastSub)) + 26;
        int x = mc.getWindow().getGuiScaledWidth() - tw - 10;
        int y = 10 + Math.round((1.0f - alphaF) * -12.0f);
        PolyUI.drawCard(g, x, y, tw, 32, 6, PolyUI.withAlpha(PolyUI.BG_BASE, a), PolyUI.withAlpha(PolyUI.ACCENT, a), PolyUI.SHEEN, false);
        PolyUI.drawGlowDot(g, x + 8, y + 8, PolyUI.GREEN);
        g.text(mc.font, toastTitle, x + 17, y + 6, PolyUI.withAlpha(PolyUI.TEXT_PRIMARY, a), true);
        g.text(mc.font, toastSub, x + 17, y + 18, PolyUI.withAlpha(PolyUI.ACCENT_HOVER, a), false);
    }

    private static void processAndSave(Minecraft mc, NativeImage raw, int targetW, int targetH, boolean applyFx) {
        NativeImage img = raw;
        try {
            if (img.getWidth() < targetW && img.getHeight() < targetH) {
                NativeImage up = upscaleBicubic(img, targetW, targetH);
                img.close();
                img = up;
            }
            if (applyFx) {
                applyPhotoFx(img);
            }
            Path dir = mc.gameDirectory.toPath().resolve("screenshots");
            Files.createDirectories(dir);
            String fileName = "lite_" + LocalDateTime.now().format(FMT) + ".png";
            Path out = dir.resolve(fileName);
            int suffix = 1;
            while (Files.exists(out)) out = dir.resolve("lite_" + LocalDateTime.now().format(FMT) + "_" + (suffix++) + ".png");
            img.writeToFile(out);

            String dims = img.getWidth() + "x" + img.getHeight() + (applyFx ? " • Photo FX" : "");
            final String savedName = out.getFileName().toString();
            showToast("Photo Saved", dims);
            mc.execute(() -> {
                if (mc.gui != null && mc.gui.hud != null) {
                    mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[LiteClient] Saved " + savedName + " (" + dims + ")").withStyle(ChatFormatting.AQUA));
                }
            });
        } catch (Throwable t) {
            showToast("Photo Save Failed", String.valueOf(t.getMessage()));
        } finally {
            try { img.close(); } catch (Throwable ignored) {}
        }
    }

    private static NativeImage upscaleBicubic(NativeImage src, int dstW, int dstH) {
        int sw = src.getWidth(), sh = src.getHeight();
        NativeImage dst = new NativeImage(dstW, dstH, false);
        float rx = (float) (sw - 1) / Math.max(1, dstW - 1);
        float ry = (float) (sh - 1) / Math.max(1, dstH - 1);
        for (int y = 0; y < dstH; y++) {
            float fy = y * ry; int y0 = (int) fy; float ty = fy - y0;
            int y1 = Math.min(sh - 1, y0 + 1);
            for (int x = 0; x < dstW; x++) {
                float fx = x * rx; int x0 = (int) fx; float tx = fx - x0;
                int x1 = Math.min(sw - 1, x0 + 1);
                int p00 = src.getPixel(x0, y0), p10 = src.getPixel(x1, y0);
                int p01 = src.getPixel(x0, y1), p11 = src.getPixel(x1, y1);
                dst.setPixel(x, y, bilerp(p00, p10, p01, p11, tx, ty));
            }
        }
        return dst;
    }

    private static int bilerp(int a, int b, int c, int d, float tx, float ty) {
        float ux = tx * tx * (3.0f - 2.0f * tx), uy = ty * ty * (3.0f - 2.0f * ty);
        int r = mix4((a >>> 16) & 255, (b >>> 16) & 255, (c >>> 16) & 255, (d >>> 16) & 255, ux, uy);
        int g = mix4((a >>> 8) & 255, (b >>> 8) & 255, (c >>> 8) & 255, (d >>> 8) & 255, ux, uy);
        int bl = mix4(a & 255, b & 255, c & 255, d & 255, ux, uy);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int mix4(int p00, int p10, int p01, int p11, float ux, float uy) {
        float t = p00 + (p10 - p00) * ux, bt = p01 + (p11 - p01) * ux;
        return Math.max(0, Math.min(255, Math.round(t + (bt - t) * uy)));
    }

    private static void applyPhotoFx(NativeImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int bw = Math.max(16, w / 4), bh = Math.max(16, h / 4);
        float[] br = new float[bw * bh], bg = new float[bw * bh], bb = new float[bw * bh];

        // 1. Extract bright highlights into 1/4-res bloom buffer
        for (int y = 0; y < bh; y++) {
            int sy = Math.min(h - 1, y * 4);
            for (int x = 0; x < bw; x++) {
                int p = img.getPixel(Math.min(w - 1, x * 4), sy);
                float r = ((p >>> 16) & 255) / 255.0f, g = ((p >>> 8) & 255) / 255.0f, b = (p & 255) / 255.0f;
                float lum = 0.2126f * r + 0.7152f * g + 0.0722f * b;
                if (lum > 0.68f) {
                    float boost = (lum - 0.68f) * 2.2f;
                    int idx = y * bw + x;
                    br[idx] = r * boost; bg[idx] = g * boost; bb[idx] = b * boost;
                }
            }
        }
        boxBlur(br, bw, bh, 5); boxBlur(bg, bw, bh, 5); boxBlur(bb, bw, bh, 5);

        // 2. Apply Bloom + Filmic Contrast + Vibrance + Warm Highlights + Vignette
        float invW = 1.0f / Math.max(1, w), invH = 1.0f / Math.max(1, h);
        for (int y = 0; y < h; y++) {
            float ny = (y * invH) * 2.0f - 1.0f;
            int by = Math.min(bh - 1, y / 4);
            for (int x = 0; x < w; x++) {
                float nx = (x * invW) * 2.0f - 1.0f;
                int p = img.getPixel(x, y);
                float r = ((p >>> 16) & 255) / 255.0f, g = ((p >>> 8) & 255) / 255.0f, b = (p & 255) / 255.0f;

                int bi = by * bw + Math.min(bw - 1, x / 4);
                r += br[bi] * 0.42f; g += bg[bi] * 0.40f; b += bb[bi] * 0.36f;

                // Vibrance (boost muted colors without clipping neon)
                float maxC = Math.max(r, Math.max(g, b)), avg = (r + g + b) * 0.3333f;
                float sat = maxC - Math.min(r, Math.min(g, b));
                float vib = (1.0f - Math.min(1.0f, sat)) * 0.28f;
                r += (r - avg) * vib; g += (g - avg) * vib; b += (b - avg) * vib;

                // Warm sunlight / cool shadow tint + subtle filmic S-curve
                float lum = Math.max(0.0f, Math.min(1.0f, 0.299f * r + 0.587f * g + 0.114f * b));
                r += 0.03f * lum; b += 0.02f * (1.0f - lum);
                r = sCurve(r); g = sCurve(g); b = sCurve(b);

                // Gentle vignette
                float vig = 1.0f - Math.min(0.22f, (nx * nx + ny * ny) * 0.11f);
                int ir = clamp255(r * vig * 255.0f), ig = clamp255(g * vig * 255.0f), ib = clamp255(b * vig * 255.0f);
                img.setPixel(x, y, 0xFF000000 | (ir << 16) | (ig << 8) | ib);
            }
        }
    }

    private static float sCurve(float v) {
        float c = Math.max(0.0f, Math.min(1.0f, v));
        float s = c * c * (3.0f - 2.0f * c);
        return c * 0.72f + s * 0.28f;
    }

    private static int clamp255(float v) { return Math.max(0, Math.min(255, Math.round(v))); }

    private static void boxBlur(float[] buf, int w, int h, int rad) {
        float[] tmp = new float[w * h];
        float inv = 1.0f / (rad * 2 + 1);
        for (int y = 0; y < h; y++) {
            int row = y * w; float sum = 0.0f;
            for (int k = -rad; k <= rad; k++) sum += buf[row + Math.max(0, Math.min(w - 1, k))];
            for (int x = 0; x < w; x++) {
                tmp[row + x] = sum * inv;
                sum += buf[row + Math.min(w - 1, x + rad + 1)] - buf[row + Math.max(0, x - rad)];
            }
        }
        for (int x = 0; x < w; x++) {
            float sum = 0.0f;
            for (int k = -rad; k <= rad; k++) sum += tmp[Math.max(0, Math.min(h - 1, k)) * w + x];
            for (int y = 0; y < h; y++) {
                buf[y * w + x] = sum * inv;
                sum += tmp[Math.min(h - 1, y + rad + 1) * w + x] - tmp[Math.max(0, y - rad) * w + x];
            }
        }
    }
}
