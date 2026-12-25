package com.liteclient.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ModToggleManager {
    public record DisabledMod(String id, String name, String version, Path jarPath) {}

    private static final Set<String> PROTECTED = Set.of(
            "liteclient", "fabric-api", "fabricloader", "minecraft", "java", "mixinextras", "hotwire"
    );
    private static final Path MODS_DIR = FabricLoader.getInstance().getGameDir().resolve("mods");
    private static final Map<String, Boolean> PENDING_STATES = new ConcurrentHashMap<>();
    private static final Map<Path, Path> EXIT_MOVES = new ConcurrentHashMap<>();
    private static boolean hookRegistered = false;

    private ModToggleManager() {}

    public static Path getModsDir() { return MODS_DIR; }
    public static boolean isProtected(String id) { return id == null || PROTECTED.contains(id) || id.startsWith("fabric-"); }
    public static boolean hasPendingChange(String id) { return PENDING_STATES.containsKey(id); }

    public static boolean isEnabledEffective(String id, boolean loadedNow) {
        Boolean p = PENDING_STATES.get(id);
        return p != null ? p : loadedNow;
    }

    public static Path findActiveJar(String id) {
        return FabricLoader.getInstance().getModContainer(id).map(c -> {
            try {
                ModOrigin origin = c.getOrigin();
                if (origin.getKind() == ModOrigin.Kind.PATH) {
                    for (Path p : origin.getPaths()) {
                        if (p != null && Files.isRegularFile(p) && p.getParent() != null && p.getParent().equals(MODS_DIR)) {
                            return p;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            return null;
        }).orElse(null);
    }

    public static List<DisabledMod> listDisabledMods() {
        List<DisabledMod> out = new ArrayList<>();
        if (!Files.isDirectory(MODS_DIR)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(MODS_DIR, "*.jar.disabled")) {
            for (Path p : ds) {
                try (ZipFile zf = new ZipFile(p.toFile())) {
                    ZipEntry ze = zf.getEntry("fabric.mod.json");
                    if (ze == null) continue;
                    try (InputStreamReader r = new InputStreamReader(zf.getInputStream(ze), StandardCharsets.UTF_8)) {
                        JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
                        String id = o.has("id") ? o.get("id").getAsString() : "";
                        if (id.isEmpty() || FabricLoader.getInstance().isModLoaded(id)) continue;
                        String name = o.has("name") ? o.get("name").getAsString() : id;
                        String ver = o.has("version") ? o.get("version").getAsString() : "?";
                        out.add(new DisabledMod(id, name, ver, p));
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static synchronized boolean setStagedEnabled(String id, Path knownJar, boolean enable) {
        if (isProtected(id)) return false;
        Path src = knownJar != null ? knownJar : findActiveJar(id);
        if (src == null || !Files.isRegularFile(src)) return false;

        String fn = src.getFileName().toString();
        Path dst;
        if (enable && fn.endsWith(".jar.disabled")) {
            dst = src.resolveSibling(fn.substring(0, fn.length() - ".disabled".length()));
        } else if (!enable && fn.endsWith(".jar")) {
            dst = src.resolveSibling(fn + ".disabled");
        } else {
            return false;
        }

        PENDING_STATES.put(id, enable);
        try {
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
            EXIT_MOVES.remove(src);
        } catch (Throwable locked) {
            // On Windows, open mod JARs are locked until JVM shutdown — queue exit-time rename
            EXIT_MOVES.put(src, dst);
            ensureHook();
        }
        return true;
    }

    private static synchronized void ensureHook() {
        if (hookRegistered) return;
        hookRegistered = true;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            for (Map.Entry<Path, Path> e : EXIT_MOVES.entrySet()) {
                try {
                    if (Files.exists(e.getKey())) Files.move(e.getKey(), e.getValue(), StandardCopyOption.REPLACE_EXISTING);
                } catch (Throwable ignored) {}
            }
        }, "LiteClient-ModToggleHook"));
    }
}
