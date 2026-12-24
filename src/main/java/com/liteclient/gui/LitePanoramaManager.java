package com.liteclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;

import java.util.concurrent.ThreadLocalRandom;

public final class LitePanoramaManager {
    public static final String[] NAMES = {"Classic", "Nebula", "Sunset", "Aurora", "Synthwave"};
    private static int sessionIndex = ThreadLocalRandom.current().nextInt(NAMES.length);

    private LitePanoramaManager() {}

    public static int getIndex() { return sessionIndex; }
    public static String getCurrentName() { return NAMES[sessionIndex]; }
    public static boolean isCustomActive() { return sessionIndex != 0; }
    public static void cycle() { sessionIndex = (sessionIndex + 1) % NAMES.length; }

    public static TextureContents buildContents() {
        final int S = 256;
        NativeImage img = new NativeImage(S, S * 6, false);
        int style = sessionIndex;
        for (int face = 0; face < 6; face++) {
            int yOff = face * S;
            for (int py = 0; py < S; py++) {
                double t = ((py + 0.5) / S) * 2.0 - 1.0;
                for (int px = 0; px < S; px++) {
                    double u = ((px + 0.5) / S) * 2.0 - 1.0;
                    double dx, dy, dz;
                    switch (face) {
                        case 0 -> { dx = 1.0; dy = t; dz = -u; }    // _1 (+X)
                        case 1 -> { dx = -1.0; dy = t; dz = u; }    // _3 (-X)
                        case 2 -> { dx = u; dy = -1.0; dz = t; }    // _5 (-Y ground)
                        case 3 -> { dx = u; dy = 1.0; dz = -t; }    // _4 (+Y sky)
                        case 4 -> { dx = u; dy = t; dz = 1.0; }     // _0 (+Z)
                        default -> { dx = -u; dy = t; dz = -1.0; }  // _2 (-Z)
                    }
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= len; dy /= len; dz /= len;
                    img.setPixel(px, yOff + py, sampleSky(style, dx, dy, dz));
                }
            }
        }
        return new TextureContents(img, new TextureMetadataSection(true, false, MipmapStrategy.MEAN, 0.0f));
    }

    private static int sampleSky(int style, double x, double y, double z) {
        double az = Math.atan2(z, x);
        double h = Math.exp(-Math.abs(y) * 5.2);
        double stars = star3D(x, y, z, 28.0) + 0.65 * star3D(x + 0.37, y - 0.19, z + 0.51, 52.0);

        return switch (style) {
            case 1 -> { // Cosmic Nebula (true 3D seamless fBM clouds + pinpoint stars)
                double n1 = fbm3D(x * 2.4 + 1.3, y * 2.4 - 0.7, z * 2.4 + 2.1);
                double n2 = fbm3D(x * 4.8 - 2.1, y * 4.8 + 1.5, z * 4.8 - 0.8);
                double ridge = Math.pow(Math.max(0.0, 1.0 - Math.abs(n1 - 0.5) * 3.8), 2.0);
                double cloud = Math.pow(Math.max(0.0, n2 - 0.25) / 0.75, 1.6);
                double r = 7 + 95 * ridge + 40 * cloud + 20 * h + stars * 235;
                double g = 10 + 38 * ridge + 65 * cloud + 38 * h + stars * 240;
                double b = 22 + 165 * ridge + 125 * cloud + 75 * h + stars * 255;
                yield rgb(r, g, b);
            }
            case 2 -> { // Sunset Peaks
                double ridge = -0.03 + 0.065 * Math.sin(az * 3.0) + 0.035 * Math.sin(az * 7.0 + 1.2) + 0.015 * Math.cos(az * 13.0);
                double sunDot = Math.max(0.0, x * 0.73 + y * 0.14 + z * 0.67);
                double sunCore = Math.pow(sunDot, 160.0), sunHalo = Math.pow(sunDot, 8.0);
                if (y < ridge && y > -0.16) yield rgb(16, 14, 24);
                if (y <= -0.16) {
                    double w = 0.88 + 0.12 * Math.sin(x * 55.0 + z * 55.0 + y * 90.0);
                    yield rgb((20 + 150 * sunHalo) * w, (22 + 65 * sunHalo) * w, (42 + 40 * h) * w);
                }
                double t = Math.max(0.0, Math.min(1.0, y * 1.15));
                double cl = fbm3D(x * 3.5, y * 6.0, z * 3.5) * (1.0 - t * 0.7);
                double st = t > 0.22 ? stars * (t - 0.22) : 0.0;
                double r = lerp(220, 14, t) + 120 * sunHalo + 255 * sunCore + 35 * cl + st * 220;
                double g = lerp(88, 20, t) + 65 * sunHalo + 230 * sunCore + 18 * cl + st * 225;
                double b = lerp(104, 48, t) + 20 * sunHalo + 180 * sunCore + 25 * cl + st * 255;
                yield rgb(r, g, b);
            }
            case 3 -> { // Northern Aurora
                double ridge = -0.05 + 0.07 * Math.sin(az * 4.0 + 0.5) + 0.025 * Math.cos(az * 9.0);
                if (y < ridge) yield rgb(8, 13, 19);
                double band = fbm3D(x * 3.2 + 0.5, y * 1.4, z * 3.2 - 0.9);
                double cur = Math.pow(Math.max(0.0, 1.0 - Math.abs(band - 0.52) * 5.0), 2.2) * Math.max(0.0, Math.sin(Math.min(Math.PI, Math.max(0.0, y * 3.4))));
                double r = 7 + 25 * cur + 10 * h + stars * 200;
                double g = 12 + 195 * cur + 28 * h + stars * 235;
                double b = 22 + 145 * cur + 44 * h + stars * 255;
                yield rgb(r, g, b);
            }
            default -> { // Synthwave Grid
                if (y < -0.015) {
                    double gx = Math.abs((x / -y) % 0.65), gz = Math.abs((z / -y) % 0.65);
                    if (gx > 0.325) gx = 0.65 - gx;
                    if (gz > 0.325) gz = 0.65 - gz;
                    double d = Math.min(gx, gz);
                    double line = Math.max(0.0, 1.0 - d / 0.032);
                    double fade = Math.max(0.0, 1.0 - (-y) * 1.5);
                    yield rgb(10 + (22 + 205 * line) * fade, 8 + (10 + 70 * line) * fade, 22 + (32 + 215 * line) * fade);
                }
                double sunDot = x * 0.72 + y * 0.14 + z * 0.68;
                double sun = Math.max(0.0, Math.min(1.0, (sunDot - 0.965) / 0.008));
                double stripe = (y < 0.16 && ((int) Math.floor(y * 55.0) & 1) == 0) ? 0.15 : 1.0;
                sun *= stripe;
                double r = 14 + 110 * h + sun * 235 + stars * 185;
                double g = 9 + 30 * h + sun * 105 + stars * 175;
                double b = 32 + 95 * h + sun * 85 + stars * 245;
                yield rgb(r, g, b);
            }
        };
    }

    private static double fbm3D(double x, double y, double z) {
        return 0.55 * noise3D(x, y, z) + 0.30 * noise3D(x * 2.03 + 7.1, y * 2.03 - 3.4, z * 2.03 + 5.2)
                + 0.15 * noise3D(x * 4.07 - 4.2, y * 4.07 + 6.3, z * 4.07 - 1.9);
    }

    private static double noise3D(double x, double y, double z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double fx = x - ix, fy = y - iy, fz = z - iz;
        double ux = fx * fx * (3.0 - 2.0 * fx), uy = fy * fy * (3.0 - 2.0 * fy), uz = fz * fz * (3.0 - 2.0 * fz);
        double n000 = hash3(ix, iy, iz), n100 = hash3(ix + 1, iy, iz);
        double n010 = hash3(ix, iy + 1, iz), n110 = hash3(ix + 1, iy + 1, iz);
        double n001 = hash3(ix, iy, iz + 1), n101 = hash3(ix + 1, iy, iz + 1);
        double n011 = hash3(ix, iy + 1, iz + 1), n111 = hash3(ix + 1, iy + 1, iz + 1);
        return lerp(lerp(lerp(n000, n100, ux), lerp(n010, n110, ux), uy), lerp(lerp(n001, n101, ux), lerp(n011, n111, ux), uy), uz);
    }

    private static double star3D(double x, double y, double z, double scale) {
        double sx = x * scale, sy = y * scale, sz = z * scale;
        int ix = (int) Math.floor(sx), iy = (int) Math.floor(sy), iz = (int) Math.floor(sz);
        if (hash3(ix, iy, iz) < 0.945) return 0.0;
        double cx = ix + 0.25 + 0.5 * hash3(ix + 13, iy - 7, iz + 29);
        double cy = iy + 0.25 + 0.5 * hash3(ix - 19, iy + 11, iz - 5);
        double cz = iz + 0.25 + 0.5 * hash3(ix + 31, iy + 23, iz + 17);
        double dx = sx - cx, dy = sy - cy, dz = sz - cz;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return dist < 0.26 ? Math.pow(1.0 - dist / 0.26, 2.2) : 0.0;
    }

    private static double hash3(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1103515245;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / 2147483647.0;
    }

    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static int rgb(double r, double g, double b) {
        return 0xFF000000 | (Math.max(0, Math.min(255, (int) r)) << 16)
                | (Math.max(0, Math.min(255, (int) g)) << 8)
                | Math.max(0, Math.min(255, (int) b));
    }
}
