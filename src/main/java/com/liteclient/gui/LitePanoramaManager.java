package com.liteclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;

import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class LitePanoramaManager {
    private static final String[] SUFFIXES = {"_1.png", "_3.png", "_5.png", "_4.png", "_0.png", "_2.png"};
    private static final String BG_PREFIX = "assets/minecraft/textures/gui/title/background/";
    private static final Path PANO_DIR = FabricLoader.getInstance().getConfigDir().resolve("liteclient_panoramas");

    private record PanoEntry(String name, Path path, boolean isZip, String prefix, int kind) {}

    private static final List<PanoEntry> ENTRIES = new ArrayList<>();
    private static final Set<String> SEEN_NAMES = new HashSet<>();
    private static boolean scanned = false;
    private static int sessionIndex = 0;

    private LitePanoramaManager() {}

    public static synchronized void discover(boolean pickRandom) {
        scanned = true;
        ENTRIES.clear();
        SEEN_NAMES.clear();
        ENTRIES.add(new PanoEntry("Sulfur Cave", null, false, "", 0));
        ENTRIES.add(new PanoEntry("Nebula", null, false, "", 1));
        ENTRIES.add(new PanoEntry("Aurora", null, false, "", 2));
        SEEN_NAMES.add("sulfur cave"); SEEN_NAMES.add("nebula"); SEEN_NAMES.add("aurora");

        try {
            if (!Files.isDirectory(PANO_DIR)) {
                Files.createDirectories(PANO_DIR);
                Files.writeString(PANO_DIR.resolve("HOW_TO_ADD.txt"),
                        "Drop any panorama folder or .zip containing panorama_0.png .. panorama_5.png here!\n"
                        + "Examples: 1.13_Aquatic, 1.16_Nether, 1.18_Cliffs, 1.20_Cherry, 1.21_Trials\n"
                        + "Panorama resource packs inside resourcepacks/ are also auto-detected.\n");
            }
            scanFolder(PANO_DIR, 0, true);
        } catch (Throwable ignored) {}

        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getResourcePackDirectory() != null) {
                scanFolder(mc.getResourcePackDirectory(), 0, false);
            }
        } catch (Throwable ignored) {}

        if (ENTRIES.size() > 3) {
            ENTRIES.subList(3, ENTRIES.size()).sort(Comparator.comparing(PanoEntry::name, String.CASE_INSENSITIVE_ORDER));
        }
        if (pickRandom) sessionIndex = ThreadLocalRandom.current().nextInt(ENTRIES.size());
        else if (sessionIndex >= ENTRIES.size()) sessionIndex = 0;
    }

    private static void ensureScanned() { if (!scanned) discover(true); }
    public static int getCount() { ensureScanned(); return ENTRIES.size(); }
    public static int getIndex() { ensureScanned(); return sessionIndex; }
    public static String getCurrentName() { ensureScanned(); return ENTRIES.get(sessionIndex).name(); }
    public static boolean isCustomActive() { ensureScanned(); return sessionIndex > 0 && sessionIndex < ENTRIES.size(); }
    public static void cycle() { ensureScanned(); discover(false); sessionIndex = (sessionIndex + 1) % ENTRIES.size(); }

    private static void scanFolder(Path dir, int depth, boolean allowRootFiles) {
        if (depth > 2 || dir == null || !Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                String fn = p.getFileName() == null ? "" : p.getFileName().toString();
                if (fn.isEmpty() || fn.startsWith(".")) continue;
                if (Files.isDirectory(p) && !Files.isSymbolicLink(p)) {
                    if (allowRootFiles && Files.exists(p.resolve("panorama_0.png")) && hasAllDir(p)) {
                        addUnique(cleanName(fn), p, false, "");
                    } else if (Files.exists(p.resolve(BG_PREFIX + "panorama_0.png")) && hasAllDir(p.resolve(BG_PREFIX))) {
                        addUnique(cleanName(fn), p, false, BG_PREFIX);
                    } else {
                        scanFolder(p, depth + 1, allowRootFiles);
                    }
                } else if (fn.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    String prefix = findZipPrefix(p, allowRootFiles);
                    if (prefix != null) addUnique(cleanName(fn.substring(0, fn.length() - 4)), p, true, prefix);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static boolean hasAllDir(Path base) {
        for (String suf : SUFFIXES) if (!Files.isRegularFile(base.resolve("panorama" + suf))) return false;
        return true;
    }

    private static String findZipPrefix(Path zipPath, boolean allowRoot) {
        try (ZipFile zf = new ZipFile(zipPath.toFile())) {
            if (hasAllZip(zf, BG_PREFIX)) return BG_PREFIX;
            if (allowRoot && hasAllZip(zf, "")) return "";
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean hasAllZip(ZipFile zf, String prefix) {
        for (String suf : SUFFIXES) if (zf.getEntry(prefix + "panorama" + suf) == null) return false;
        return true;
    }

    private static void addUnique(String name, Path path, boolean isZip, String prefix) {
        if (name.isEmpty()) return;
        String key = name.toLowerCase(Locale.ROOT);
        if (SEEN_NAMES.add(key)) ENTRIES.add(new PanoEntry(name, path, isZip, prefix, -1));
    }

    private static String cleanName(String raw) {
        return raw.replace('_', ' ').replace('-', ' ').trim();
    }

    public static TextureContents buildContents() {
        if (com.liteclient.config.LiteConfig.get().lowSpecMode) return null;
        ensureScanned();
        if (!isCustomActive()) return null;
        PanoEntry e = ENTRIES.get(sessionIndex);
        try {
            if (e.kind() > 0) return buildProcedural(e.kind());
            return e.isZip() ? loadFromZip(e) : loadFromDir(e);
        } catch (Throwable t) {
            System.err.println("[LiteClient] Failed to load panorama '" + e.name() + "': " + t);
            return null;
        }
    }

    private static TextureContents loadFromDir(PanoEntry e) throws Exception {
        Path base = e.prefix().isEmpty() ? e.path() : e.path().resolve(e.prefix());
        NativeImage out = null;
        int size = 0;
        for (int i = 0; i < 6; i++) {
            try (InputStream in = Files.newInputStream(base.resolve("panorama" + SUFFIXES[i]));
                 NativeImage face = NativeImage.read(in)) {
                if (out == null) { size = Math.min(face.getWidth(), face.getHeight()); out = new NativeImage(size, size * 6, false); }
                copyFaceFlippedY(face, out, i * size, size);
            }
        }
        return wrap(out);
    }

    private static TextureContents loadFromZip(PanoEntry e) throws Exception {
        NativeImage out = null;
        int size = 0;
        try (ZipFile zf = new ZipFile(e.path().toFile())) {
            for (int i = 0; i < 6; i++) {
                ZipEntry ze = zf.getEntry(e.prefix() + "panorama" + SUFFIXES[i]);
                if (ze == null) { if (out != null) out.close(); return null; }
                try (InputStream in = zf.getInputStream(ze); NativeImage face = NativeImage.read(in)) {
                    if (out == null) { size = Math.min(face.getWidth(), face.getHeight()); out = new NativeImage(size, size * 6, false); }
                    copyFaceFlippedY(face, out, i * size, size);
                }
            }
        }
        return wrap(out);
    }

    private static void copyFaceFlippedY(NativeImage src, NativeImage dst, int dstY, int size) {
        int sw = src.getWidth(), sh = src.getHeight();
        for (int py = 0; py < size; py++) {
            int sy = Math.min(sh - 1, Math.max(0, (int) (((long) (size - 1 - py) * sh) / size)));
            for (int px = 0; px < size; px++) {
                int sx = Math.min(sw - 1, Math.max(0, (int) (((long) px * sw) / size)));
                dst.setPixel(px, dstY + py, src.getPixel(sx, sy));
            }
        }
    }

    private static TextureContents wrap(NativeImage out) {
        if (out == null) return null;
        return new TextureContents(out, new TextureMetadataSection(true, false, MipmapStrategy.MEAN, 0.0f));
    }

    private static TextureContents buildProcedural(int kind) {
        Path cache = PANO_DIR.resolve(".cache_v1_pano_" + kind + ".png");
        try {
            if (Files.isRegularFile(cache)) {
                try (InputStream in = Files.newInputStream(cache)) {
                    return wrap(NativeImage.read(in));
                }
            }
        } catch (Throwable ignored) {}
        final int S = 256;
        NativeImage out = new NativeImage(S, S * 6, false);
        for (int face = 0; face < 6; face++) {
            int yOff = face * S;
            for (int py = 0; py < S; py++) {
                double t = ((py + 0.5) / S) * 2.0 - 1.0;
                for (int px = 0; px < S; px++) {
                    double u = ((px + 0.5) / S) * 2.0 - 1.0;
                    double dx, dy, dz;
                    switch (face) {
                        case 0 -> { dx = 1.0; dy = t; dz = -u; }
                        case 1 -> { dx = -1.0; dy = t; dz = u; }
                        case 2 -> { dx = u; dy = -1.0; dz = t; }
                        case 3 -> { dx = u; dy = 1.0; dz = -t; }
                        case 4 -> { dx = u; dy = t; dz = 1.0; }
                        default -> { dx = -u; dy = t; dz = -1.0; }
                    }
                    double inv = 1.0 / Math.sqrt(dx * dx + dy * dy + dz * dz);
                    double x = dx * inv, y = dy * inv, z = dz * inv;
                    double h = Math.exp(-Math.abs(y) * 5.0);
                    int col;
                    if (kind == 1) {
                        double stars = star3D(x, y, z, 34.0) + 0.65 * star3D(x + 0.37, y - 0.19, z + 0.51, 62.0);
                        double n1 = fbm3D(x * 2.4 + 1.3, y * 2.4 - 0.7, z * 2.4 + 2.1);
                        double n2 = fbm3D(x * 4.6 - 2.1, y * 4.6 + 1.5, z * 4.6 - 0.8);
                        double ridge = Math.pow(Math.max(0.0, 1.0 - Math.abs(n1 - 0.5) * 3.6), 2.0);
                        double cloud = Math.pow(Math.max(0.0, n2 - 0.25) / 0.75, 1.6);
                        col = rgb(7 + 95 * ridge + 40 * cloud + 20 * h + stars * 235, 10 + 38 * ridge + 65 * cloud + 38 * h + stars * 240, 22 + 165 * ridge + 125 * cloud + 75 * h + stars * 255);
                    } else {
                        double az = Math.atan2(z, x);
                        double ridge = -0.05 + 0.07 * Math.sin(az * 4.0 + 0.5) + 0.025 * Math.cos(az * 9.0);
                        double band = fbm3D(x * 3.0 + 0.5, y * 1.3, z * 3.0 - 0.9);
                        double cur = Math.pow(Math.max(0.0, 1.0 - Math.abs(band - 0.52) * 4.8), 2.1) * Math.max(0.0, Math.sin(Math.min(Math.PI, Math.max(0.0, y * 3.3))));
                        double st = y > ridge - 0.01 ? (star3D(x, y, z, 34.0) + 0.65 * star3D(x + 0.37, y - 0.19, z + 0.51, 62.0)) : 0.0;
                        double mt = Math.max(0.0, Math.min(1.0, ((ridge + 0.006) - y) / 0.012));
                        double sm = mt * mt * (3.0 - 2.0 * mt);
                        double r = 7 + 25 * cur + 10 * h + st * 200, g = 12 + 195 * cur + 28 * h + st * 235, b = 22 + 145 * cur + 44 * h + st * 255;
                        col = rgb(r + (8 - r) * sm, g + (13 - g) * sm, b + (19 - b) * sm);
                    }
                    out.setPixel(px, yOff + py, col);
                }
            }
        }
        try { Files.createDirectories(PANO_DIR); out.writeToFile(cache); } catch (Throwable ignored) {}
        return wrap(out);
    }

    private static double fbm3D(double x, double y, double z) {
        return 0.65 * noise3D(x, y, z) + 0.35 * noise3D(x * 2.07 + 7.1, y * 2.07 - 3.4, z * 2.07 + 5.2);
    }
    private static double noise3D(double x, double y, double z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double fx = x - ix, fy = y - iy, fz = z - iz;
        double ux = fx * fx * (3 - 2 * fx), uy = fy * fy * (3 - 2 * fy), uz = fz * fz * (3 - 2 * fz);
        double n00 = hash3(ix, iy, iz) + (hash3(ix + 1, iy, iz) - hash3(ix, iy, iz)) * ux;
        double n10 = hash3(ix, iy + 1, iz) + (hash3(ix + 1, iy + 1, iz) - hash3(ix, iy + 1, iz)) * ux;
        double n01 = hash3(ix, iy, iz + 1) + (hash3(ix + 1, iy, iz + 1) - hash3(ix, iy, iz + 1)) * ux;
        double n11 = hash3(ix, iy + 1, iz + 1) + (hash3(ix + 1, iy + 1, iz + 1) - hash3(ix, iy + 1, iz + 1)) * ux;
        double ny0 = n00 + (n10 - n00) * uy, ny1 = n01 + (n11 - n01) * uy;
        return ny0 + (ny1 - ny0) * uz;
    }
    private static double star3D(double x, double y, double z, double sc) {
        double sx = x * sc, sy = y * sc, sz = z * sc;
        int ix = (int) Math.floor(sx), iy = (int) Math.floor(sy), iz = (int) Math.floor(sz);
        if (hash3(ix, iy, iz) < 0.948) return 0.0;
        double dx = sx - (ix + 0.25 + 0.5 * hash3(ix + 13, iy - 7, iz + 29));
        double dy = sy - (iy + 0.25 + 0.5 * hash3(ix - 19, iy + 11, iz - 5));
        double dz = sz - (iz + 0.25 + 0.5 * hash3(ix + 31, iy + 23, iz + 17));
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return d < 0.22 ? Math.pow(1.0 - d / 0.22, 2.3) : 0.0;
    }
    private static double hash3(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1103515245;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / 2147483647.0;
    }
    private static int rgb(double r, double g, double b) {
        return 0xFF000000 | (Math.max(0, Math.min(255, (int) r)) << 16) | (Math.max(0, Math.min(255, (int) g)) << 8) | Math.max(0, Math.min(255, (int) b));
    }
}
