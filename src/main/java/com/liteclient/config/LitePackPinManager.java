package com.liteclient.config;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

public final class LitePackPinManager {
    private static final long MAX_PACK_BYTES = 24L * 1024L * 1024L;
    private static final long MAX_TOTAL_BYTES = 64L * 1024L * 1024L;
    private static final Map<String, InMemoryZip> BY_ID = new ConcurrentHashMap<>();
    private static final Map<String, InMemoryZip> BY_PATH = new ConcurrentHashMap<>();
    private static final Map<String, String> ID_TO_PATH = new ConcurrentHashMap<>();
    private static volatile long totalBytes = 0L;

    private LitePackPinManager() {}

    public static boolean isPinned(String packId) {
        List<String> list = LiteConfig.get().pinnedPacks;
        return list != null && list.contains(packId);
    }

    public static int getPinnedCount() {
        List<String> list = LiteConfig.get().pinnedPacks;
        return list == null ? 0 : list.size();
    }

    public static String getUsageLabel() {
        long b = totalBytes;
        return b < 1024L * 1024L ? (b / 1024L) + " KB" : String.format(Locale.ROOT, "%.1f MB", b / (1024.0 * 1024.0));
    }

    public static InMemoryZip getInMemoryZip(File file) {
        if (file == null) return null;
        String key = norm(file.toPath());
        InMemoryZip cached = BY_PATH.get(key);
        if (cached != null) return cached;
        // If pinned across restart and not preloaded yet, load synchronously on first read
        String guessId = "file/" + file.getName();
        if (isPinned(guessId)) return loadSync(guessId, file.toPath());
        return null;
    }

    public static boolean togglePin(String packId, Path path) {
        LiteConfig cfg = LiteConfig.get();
        if (cfg.pinnedPacks.contains(packId)) {
            cfg.pinnedPacks.remove(packId);
            evict(packId);
            LiteConfig.save();
            return false;
        }
        cfg.pinnedPacks.add(packId);
        LiteConfig.save();
        if (path != null) preloadOneAsync(packId, path);
        return true;
    }

    public static void preloadOneAsync(String packId, Path path) {
        if (path == null || BY_ID.containsKey(packId)) return;
        CompletableFuture.runAsync(() -> loadSync(packId, path));
    }

    public static void pruneUnpinned() {
        List<String> pinned = LiteConfig.get().pinnedPacks;
        for (String id : List.copyOf(BY_ID.keySet())) {
            if (pinned == null || !pinned.contains(id)) evict(id);
        }
    }

    private static synchronized InMemoryZip loadSync(String packId, Path path) {
        InMemoryZip existing = BY_ID.get(packId);
        if (existing != null) return existing;
        try {
            if (!Files.isRegularFile(path)) return null;
            String pStr = path.getFileName().toString().toLowerCase(Locale.ROOT);
            if (!pStr.endsWith(".zip")) return null;
            long sz = Files.size(path);
            if (sz <= 22 || sz > MAX_PACK_BYTES || totalBytes + sz > MAX_TOTAL_BYTES) return null;
            byte[] raw = Files.readAllBytes(path);
            InMemoryZip zip = InMemoryZip.parse(raw);
            if (zip == null) return null;
            String normKey = norm(path);
            BY_ID.put(packId, zip);
            BY_PATH.put(normKey, zip);
            ID_TO_PATH.put(packId, normKey);
            totalBytes += raw.length;
            return zip;
        } catch (Throwable ignored) { return null; }
    }

    private static synchronized void evict(String packId) {
        InMemoryZip rem = BY_ID.remove(packId);
        String pk = ID_TO_PATH.remove(packId);
        if (pk != null) BY_PATH.remove(pk);
        if (rem != null) totalBytes = Math.max(0L, totalBytes - rem.raw.length);
    }

    private static String norm(Path p) {
        try { return p.toAbsolutePath().normalize().toRealPath().toString(); }
        catch (Throwable t) { return p.toAbsolutePath().normalize().toString(); }
    }

    public static final class InMemoryZip {
        private record Entry(int method, int dataOffset, int compSize) {}
        final byte[] raw;
        private final Map<String, Entry> entries;
        private final Set<String> entryNames;

        private InMemoryZip(byte[] raw, Map<String, Entry> entries) {
            this.raw = raw; this.entries = entries;
            this.entryNames = Collections.unmodifiableSet(entries.keySet());
        }

        public boolean has(String name) { return this.entries.containsKey(name); }
        public Set<String> getEntryNames() { return this.entryNames; }

        public InputStream open(String name) throws IOException {
            Entry e = this.entries.get(name);
            if (e == null) throw new IOException("Missing entry: " + name);
            ByteArrayInputStream slice = new ByteArrayInputStream(this.raw, e.dataOffset, e.compSize);
            if (e.method == 0) return slice;
            Inflater inf = new Inflater(true);
            return new InflaterInputStream(slice, inf) {
                private boolean closed = false;
                @Override public void close() throws IOException {
                    if (this.closed) return;
                    this.closed = true;
                    try { super.close(); } finally { inf.end(); }
                }
            };
        }

        static InMemoryZip parse(byte[] raw) {
            int len = raw.length;
            if (len < 22) return null;
            ByteBuffer bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            int eocd = -1, minPos = Math.max(0, len - 65557);
            for (int i = len - 22; i >= minPos; i--) {
                if (bb.getInt(i) == 0x06054b50) { eocd = i; break; }
            }
            if (eocd < 0) return null;
            int count = bb.getShort(eocd + 10) & 0xFFFF;
            long cdOffL = bb.getInt(eocd + 16) & 0xFFFFFFFFL;
            if (count == 0xFFFF || cdOffL >= len) return null;

            Map<String, Entry> map = new HashMap<>(count * 2);
            int pos = (int) cdOffL;
            for (int i = 0; i < count; i++) {
                if (pos + 46 > len || bb.getInt(pos) != 0x02014b50) return null;
                int method = bb.getShort(pos + 10) & 0xFFFF;
                long compL = bb.getInt(pos + 20) & 0xFFFFFFFFL;
                int nameLen = bb.getShort(pos + 28) & 0xFFFF;
                int extraLen = bb.getShort(pos + 30) & 0xFFFF;
                int commLen = bb.getShort(pos + 32) & 0xFFFF;
                long lhOffL = bb.getInt(pos + 42) & 0xFFFFFFFFL;
                if (pos + 46 + nameLen > len || lhOffL + 30 > len) return null;
                String name = new String(raw, pos + 46, nameLen, StandardCharsets.UTF_8);
                pos += 46 + nameLen + extraLen + commLen;
                if (name.endsWith("/")) continue;
                if (method != 0 && method != 8) return null;
                int lh = (int) lhOffL;
                if (bb.getInt(lh) != 0x04034b50) return null;
                int dataOff = lh + 30 + (bb.getShort(lh + 26) & 0xFFFF) + (bb.getShort(lh + 28) & 0xFFFF);
                if (dataOff < 0 || dataOff + compL > len) return null;
                map.put(name, new Entry(method, dataOff, (int) compL));
            }
            return new InMemoryZip(raw, map);
        }
    }
}
