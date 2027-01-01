package com.liteclient.config;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class LiteTexturePackStore {
    public static final int[] ALLOWED_SIZES = {8, 16, 32, 64, 128, 256, 512};
    public static final String PACK_NAME = "LiteClient_Textures";
    public static final String PACK_ID = "file/" + PACK_NAME;
    private static final String META_CONTENT =
            "{\"pack\":{\"min_format\":88,\"max_format\":88,\"description\":\"LiteClient: Custom Item Textures\"}}";
    private static final Path VARIANTS_ROOT = FabricLoader.getInstance().getConfigDir().resolve("liteclient_tex_variants");
    private static final long MAX_VARIANT_RAM = 64L * 1024L * 1024L;

    private static final Map<String, CachedVariant> RAM_VARIANTS = new ConcurrentHashMap<>();
    private static volatile long variantRamBytes = 0L;

    public static final class LoadedTex {
        public int size = 16;
        public final List<int[]> frames = new ArrayList<>();
        public int frameTime = 4;
        public boolean interpolate = false;
    }

    public static final class CachedVariant {
        public final String itemKey, name;
        public final byte[] pngBytes;
        public final String mcmeta;
        public CachedVariant(String k, String n, byte[] png, String meta) {
            this.itemKey = k; this.name = n; this.pngBytes = png; this.mcmeta = meta;
        }
    }

    public record PackHit(String label, Path path, boolean isZip, boolean pinned) {}

    private LiteTexturePackStore() {}

    public static Path packDir(Minecraft mc) { return mc.getResourcePackDirectory().resolve(PACK_NAME); }
    public static Path itemPngPath(Minecraft mc, String itemKey) { return packDir(mc).resolve("assets/minecraft/textures/item/" + itemKey + ".png"); }
    public static Path itemMetaPath(Minecraft mc, String itemKey) { return packDir(mc).resolve("assets/minecraft/textures/item/" + itemKey + ".png.mcmeta"); }
    public static boolean hasOverride(Minecraft mc, String itemKey) { return Files.isRegularFile(itemPngPath(mc, itemKey)); }
    public static String getRamUsageLabel() { return variantRamBytes < 1048576L ? (variantRamBytes / 1024L) + " KB" : String.format(Locale.ROOT, "%.1f MB", variantRamBytes / 1048576.0); }

    public static int snapAllowedSize(int raw) {
        int best = 16, bestDiff = Integer.MAX_VALUE;
        for (int s : ALLOWED_SIZES) {
            int d = Math.abs(raw - s);
            if (d < bestDiff || (d == bestDiff && s > best)) { bestDiff = d; best = s; }
        }
        return best;
    }

    public static int[] resample(int[] src, int oldS, int newS) {
        if (oldS == newS) return src.clone();
        int[] dst = new int[newS * newS];
        for (int y = 0; y < newS; y++) {
            int sy = Math.min(oldS - 1, (y * oldS) / newS);
            for (int x = 0; x < newS; x++) dst[y * newS + x] = src[sy * oldS + Math.min(oldS - 1, (x * oldS) / newS)];
        }
        return dst;
    }

    public static LoadedTex decodeStrip(NativeImage img) {
        LoadedTex lt = new LoadedTex();
        int w = img.getWidth(), h = img.getHeight();
        if (w <= 0 || h <= 0) { lt.size = 16; lt.frames.add(new int[256]); return lt; }
        int size = snapAllowedSize(w);
        int count = Math.max(1, h / Math.max(1, w));
        int fh = Math.max(1, h / count);
        lt.size = size;
        for (int f = 0; f < count; f++) {
            int[] px = new int[size * size];
            int y0 = f * fh;
            for (int y = 0; y < size; y++) {
                int sy = Math.min(h - 1, y0 + (y * fh) / size);
                for (int x = 0; x < size; x++) px[y * size + x] = img.getPixel(Math.min(w - 1, (x * w) / size), sy);
            }
            lt.frames.add(px);
        }
        return lt;
    }

    public static LoadedTex decodeBytes(byte[] pngBytes, String mcmeta) {
        try (NativeImage img = NativeImage.read(new ByteArrayInputStream(pngBytes))) {
            LoadedTex lt = decodeStrip(img);
            applyMcmeta(lt, mcmeta);
            return lt;
        } catch (Throwable t) { return null; }
    }

    private static void applyMcmeta(LoadedTex lt, String m) {
        if (m == null || m.isEmpty()) return;
        lt.interpolate = m.replaceAll("\\s+", "").contains("\"interpolate\":true");
        int ft = m.indexOf("\"frametime\"");
        if (ft >= 0) {
            int col = m.indexOf(':', ft);
            if (col > 0) {
                StringBuilder sb = new StringBuilder();
                for (int i = col + 1; i < m.length(); i++) {
                    char c = m.charAt(i);
                    if (c >= '0' && c <= '9') sb.append(c);
                    else if (sb.length() > 0) break;
                }
                if (sb.length() > 0) {
                    try { lt.frameTime = Math.max(1, Math.min(200, Integer.parseInt(sb.toString()))); }
                    catch (NumberFormatException ignored) {}
                }
            }
        }
    }

    public static LoadedTex loadOverride(Minecraft mc, String itemKey) {
        Path png = itemPngPath(mc, itemKey);
        if (!Files.isRegularFile(png)) return null;
        try {
            byte[] b = Files.readAllBytes(png);
            Path meta = itemMetaPath(mc, itemKey);
            return decodeBytes(b, Files.isRegularFile(meta) ? Files.readString(meta) : null);
        } catch (Throwable t) { return null; }
    }

    private static String buildMcmeta(int frameCount, int frameTime, boolean interpolate) {
        return frameCount > 1 ? "{\n  \"animation\": {\n    \"frametime\": " + Math.max(1, frameTime) + ",\n    \"interpolate\": " + interpolate + "\n  }\n}\n" : null;
    }

    private static byte[] encodeStripBytes(int size, List<int[]> frames) throws Exception {
        int n = Math.max(1, frames.size());
        Path tmp = Files.createTempFile("lite_tex_", ".png");
        try (NativeImage out = new NativeImage(size, size * n, false)) {
            for (int f = 0; f < n; f++) {
                int[] px = frames.get(f); int y0 = f * size;
                if (px == null || px.length < size * size) continue;
                for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) out.setPixel(x, y0 + y, px[y * size + x]);
            }
            out.writeToFile(tmp);
            return Files.readAllBytes(tmp);
        } finally { try { Files.deleteIfExists(tmp); } catch (Throwable ignored) {} }
    }

    private static void writeOverrideAndReload(Minecraft mc, String itemKey, byte[] png, String mcmeta) throws Exception {
        Path pDir = packDir(mc); Files.createDirectories(pDir);
        Files.writeString(pDir.resolve("pack.mcmeta"), META_CONTENT);
        Path outPng = itemPngPath(mc, itemKey), outMeta = itemMetaPath(mc, itemKey);
        Files.createDirectories(outPng.getParent());
        Files.write(outPng, png);
        if (mcmeta != null && !mcmeta.isEmpty()) Files.writeString(outMeta, mcmeta);
        else Files.deleteIfExists(outMeta);
        PackRepository repo = mc.getResourcePackRepository(); repo.reload();
        List<String> sel = new ArrayList<>(repo.getSelectedIds());
        if (!sel.contains(PACK_ID)) sel.add(PACK_ID);
        repo.setSelected(sel); mc.options.updateResourcePacks(repo); mc.options.save();
        mc.reloadResourcePacks();
    }

    public static boolean saveAndApply(Minecraft mc, String itemKey, int size, List<int[]> frames, int frameTime, boolean interpolate) {
        if (frames.isEmpty()) return false;
        try {
            writeOverrideAndReload(mc, itemKey, encodeStripBytes(size, frames), buildMcmeta(frames.size(), frameTime, interpolate));
            return true;
        } catch (Throwable t) { return false; }
    }

    public static boolean revertItem(Minecraft mc, String itemKey) {
        try {
            boolean existed = Files.deleteIfExists(itemPngPath(mc, itemKey));
            Files.deleteIfExists(itemMetaPath(mc, itemKey));
            if (existed) mc.reloadResourcePacks();
            return existed;
        } catch (Throwable t) { return false; }
    }

    // --- Preloaded Multi-Variant Library ---
    private static String vKey(String itemKey, String name) { return itemKey + "/" + name; }
    public static String cleanVarName(String raw) { return raw == null ? "" : raw.replaceAll("[^a-zA-Z0-9 _-]", "").trim(); }

    public static boolean saveVariant(String itemKey, String rawName, int size, List<int[]> frames, int frameTime, boolean interpolate) {
        String name = cleanVarName(rawName);
        if (name.isEmpty() || frames.isEmpty()) return false;
        try {
            byte[] png = encodeStripBytes(size, frames);
            String meta = buildMcmeta(frames.size(), frameTime, interpolate);
            Path dir = VARIANTS_ROOT.resolve(itemKey); Files.createDirectories(dir);
            Files.write(dir.resolve(name + ".png"), png);
            if (meta != null) Files.writeString(dir.resolve(name + ".png.mcmeta"), meta);
            else Files.deleteIfExists(dir.resolve(name + ".png.mcmeta"));
            putRam(new CachedVariant(itemKey, name, png, meta));
            return true;
        } catch (Throwable t) { return false; }
    }

    private static synchronized void putRam(CachedVariant cv) {
        if (cv == null || cv.pngBytes == null) return;
        String k = vKey(cv.itemKey, cv.name);
        CachedVariant old = RAM_VARIANTS.remove(k);
        if (old != null) variantRamBytes = Math.max(0L, variantRamBytes - old.pngBytes.length);
        if (cv.pngBytes.length > MAX_VARIANT_RAM) return;
        var it = RAM_VARIANTS.entrySet().iterator();
        while (variantRamBytes + cv.pngBytes.length > MAX_VARIANT_RAM && it.hasNext()) {
            var e = it.next();
            variantRamBytes = Math.max(0L, variantRamBytes - e.getValue().pngBytes.length);
            it.remove();
        }
        RAM_VARIANTS.put(k, cv);
        variantRamBytes += cv.pngBytes.length;
    }

    public static List<String> listVariants(String itemKey) {
        List<String> out = new ArrayList<>();
        Path dir = VARIANTS_ROOT.resolve(itemKey);
        if (!Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.png")) {
            for (Path p : ds) {
                String fn = p.getFileName().toString();
                out.add(fn.substring(0, fn.length() - 4));
            }
        } catch (Throwable ignored) {}
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static void preloadVariantsAsync(String itemKey) {
        CompletableFuture.runAsync(() -> {
            for (String n : listVariants(itemKey)) getVariant(itemKey, n);
        });
    }

    public static CachedVariant getVariant(String itemKey, String name) {
        String k = vKey(itemKey, name);
        CachedVariant hit = RAM_VARIANTS.get(k);
        if (hit != null) return hit;
        try {
            Path png = VARIANTS_ROOT.resolve(itemKey).resolve(name + ".png");
            if (!Files.isRegularFile(png)) return null;
            byte[] b = Files.readAllBytes(png);
            Path meta = VARIANTS_ROOT.resolve(itemKey).resolve(name + ".png.mcmeta");
            CachedVariant cv = new CachedVariant(itemKey, name, b, Files.isRegularFile(meta) ? Files.readString(meta) : null);
            putRam(cv);
            return cv;
        } catch (Throwable t) { return null; }
    }

    public static boolean applyVariantInstant(Minecraft mc, String itemKey, String name) {
        CachedVariant cv = getVariant(itemKey, name);
        if (cv == null) return false;
        try { writeOverrideAndReload(mc, itemKey, cv.pngBytes, cv.mcmeta); return true; }
        catch (Throwable t) { return false; }
    }

    public static synchronized void deleteVariant(String itemKey, String name) {
        CachedVariant old = RAM_VARIANTS.remove(vKey(itemKey, name));
        if (old != null) variantRamBytes = Math.max(0L, variantRamBytes - old.pngBytes.length);
        try {
            Files.deleteIfExists(VARIANTS_ROOT.resolve(itemKey).resolve(name + ".png"));
            Files.deleteIfExists(VARIANTS_ROOT.resolve(itemKey).resolve(name + ".png.mcmeta"));
        } catch (Throwable ignored) {}
    }

    // --- Resource Pack Importer ---
    public static List<PackHit> findItemInPacks(Minecraft mc, String itemKey) {
        List<PackHit> out = new ArrayList<>();
        String entry = "assets/minecraft/textures/item/" + itemKey + ".png";
        scanPacksForItem(mc.getResourcePackDirectory(), "", entry, out, 0);
        out.sort(Comparator.comparing((PackHit h) -> !h.pinned()).thenComparing(PackHit::label, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    private static void scanPacksForItem(Path dir, String rel, String entry, List<PackHit> out, int depth) {
        if (depth > 3 || dir == null || !Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                String fn = p.getFileName() == null ? "" : p.getFileName().toString();
                if (fn.isEmpty() || fn.startsWith(".") || fn.equals(PACK_NAME)) continue;
                if (Files.isDirectory(p) && !Files.isSymbolicLink(p)) {
                    if (Files.exists(p.resolve("pack.mcmeta"))) {
                        if (Files.isRegularFile(p.resolve(entry))) out.add(new PackHit((rel.isEmpty() ? "" : rel + "/") + fn, p, false, false));
                    } else scanPacksForItem(p, rel.isEmpty() ? fn : rel + "/" + fn, entry, out, depth + 1);
                } else if (fn.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    LitePackPinManager.InMemoryZip mem = LitePackPinManager.getInMemoryZip(p.toFile());
                    if (mem != null) {
                        if (mem.has(entry)) out.add(new PackHit((rel.isEmpty() ? "" : rel + "/") + fn.substring(0, fn.length() - 4), p, true, true));
                    } else {
                        try (ZipFile zf = new ZipFile(p.toFile())) {
                            if (zf.getEntry(entry) != null) out.add(new PackHit((rel.isEmpty() ? "" : rel + "/") + fn.substring(0, fn.length() - 4), p, true, false));
                        } catch (Throwable ignored) {}
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    public static LoadedTex readFromPackHit(PackHit hit, String itemKey) {
        String entry = "assets/minecraft/textures/item/" + itemKey + ".png";
        String metaEntry = entry + ".mcmeta";
        try {
            if (!hit.isZip()) {
                byte[] b = Files.readAllBytes(hit.path().resolve(entry));
                Path mp = hit.path().resolve(metaEntry);
                return decodeBytes(b, Files.isRegularFile(mp) ? Files.readString(mp) : null);
            }
            LitePackPinManager.InMemoryZip mem = LitePackPinManager.getInMemoryZip(hit.path().toFile());
            if (mem != null) {
                try (InputStream in = mem.open(entry)) {
                    if (in == null) return null;
                    byte[] b = in.readAllBytes();
                    String m = null;
                    if (mem.has(metaEntry)) try (InputStream mi = mem.open(metaEntry)) { if (mi != null) m = new String(mi.readAllBytes(), StandardCharsets.UTF_8); }
                    return decodeBytes(b, m);
                }
            }
            try (ZipFile zf = new ZipFile(hit.path().toFile())) {
                ZipEntry ze = zf.getEntry(entry); if (ze == null) return null;
                byte[] b; try (InputStream in = zf.getInputStream(ze)) { b = in.readAllBytes(); }
                String m = null; ZipEntry me = zf.getEntry(metaEntry);
                if (me != null) try (InputStream mi = zf.getInputStream(me)) { m = new String(mi.readAllBytes(), StandardCharsets.UTF_8); }
                return decodeBytes(b, m);
            }
        } catch (Throwable t) { return null; }
    }
}
