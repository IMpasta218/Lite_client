package com.liteclient.config;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class ModConfigFiles {
    public enum ValueKind { BOOLEAN, NUMBER, STRING }
    public static final class ConfigEntry {
        public final String key; public final ValueKind kind; public String value;
        public ConfigEntry(String key, ValueKind kind, String value) { this.key = key; this.kind = kind; this.value = value; }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern KV = Pattern.compile("^(\\s*)([A-Za-z0-9_.-]+)(\\s*[=:]\\s*)(.+?)(\\s*(#.*)?)$");
    private ModConfigFiles() {}

    public static List<Path> findForMod(String modId) {
        Path dir = FabricLoader.getInstance().getConfigDir();
        if (!Files.isDirectory(dir)) return List.of();
        String n = modId.toLowerCase(Locale.ROOT), alt = n.replace('-', '_');
        List<Path> out = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(dir, 2)) {
            walk.filter(Files::isRegularFile).forEach(p -> {
                String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                String par = p.getParent() != null ? p.getParent().getFileName().toString().toLowerCase(Locale.ROOT) : "";
                if (!(name.endsWith(".json") || name.endsWith(".properties") || name.endsWith(".toml") || name.endsWith(".cfg"))) return;
                if (name.startsWith(n) || name.startsWith(alt) || par.equals(n) || par.equals(alt)) out.add(p);
            });
        } catch (Exception ignored) {}
        out.sort(Comparator.comparing(p -> p.getFileName().toString()));
        return out;
    }

    public static List<ConfigEntry> readEntries(Path file) {
        List<ConfigEntry> list = new ArrayList<>();
        try {
            String raw = Files.readString(file), name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            if (name.endsWith(".json")) {
                JsonElement root = JsonParser.parseString(raw);
                if (root.isJsonObject()) flatten("", root.getAsJsonObject(), list);
            } else {
                for (String line : raw.split("\\R")) {
                    String t = line.trim();
                    if (t.isEmpty() || t.startsWith("#") || t.startsWith(";") || t.startsWith("[")) continue;
                    Matcher m = KV.matcher(line);
                    if (m.matches()) {
                        String val = stripQuotes(m.group(4).trim());
                        list.add(new ConfigEntry(m.group(2), detect(val), val));
                    }
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    public static boolean writeEntries(Path file, List<ConfigEntry> entries) {
        try {
            String raw = Files.readString(file), name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            if (name.endsWith(".json")) {
                JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
                for (ConfigEntry e : entries) applyJson(root, e.key, e.kind, e.value);
                Files.writeString(file, GSON.toJson(root));
                return true;
            }
            String[] lines = raw.split("\\R", -1);
            for (int i = 0; i < lines.length; i++) {
                Matcher m = KV.matcher(lines[i]);
                if (!m.matches()) continue;
                for (ConfigEntry e : entries) {
                    if (e.key.equals(m.group(2))) {
                        String orig = m.group(4).trim();
                        String fmt = (orig.startsWith("\"") && orig.endsWith("\"")) ? "\"" + e.value.replace("\"", "\\\"") + "\"" : e.value;
                        lines[i] = m.group(1) + e.key + m.group(3) + fmt + m.group(5);
                        break;
                    }
                }
            }
            Files.writeString(file, String.join("\n", lines));
            return true;
        } catch (Exception ignored) { return false; }
    }

    private static void flatten(String pfx, JsonObject obj, List<ConfigEntry> out) {
        for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
            String path = pfx.isEmpty() ? e.getKey() : pfx + "." + e.getKey();
            JsonElement el = e.getValue();
            if (el.isJsonPrimitive()) {
                JsonPrimitive p = el.getAsJsonPrimitive();
                if (p.isBoolean()) out.add(new ConfigEntry(path, ValueKind.BOOLEAN, Boolean.toString(p.getAsBoolean())));
                else if (p.isNumber()) out.add(new ConfigEntry(path, ValueKind.NUMBER, p.getAsNumber().toString()));
                else out.add(new ConfigEntry(path, ValueKind.STRING, p.getAsString()));
            } else if (el.isJsonObject()) flatten(path, el.getAsJsonObject(), out);
        }
    }

    private static void applyJson(JsonObject root, String dotPath, ValueKind kind, String rawVal) {
        String[] parts = dotPath.split("\\.");
        JsonObject cur = root;
        for (int i = 0; i < parts.length - 1; i++) {
            JsonElement next = cur.get(parts[i]);
            if (next != null && next.isJsonObject()) cur = next.getAsJsonObject(); else return;
        }
        String leaf = parts[parts.length - 1];
        switch (kind) {
            case BOOLEAN -> cur.addProperty(leaf, Boolean.parseBoolean(rawVal));
            case NUMBER -> { try { if (rawVal.contains(".")) cur.addProperty(leaf, Double.parseDouble(rawVal)); else cur.addProperty(leaf, Long.parseLong(rawVal)); } catch (NumberFormatException ignored) {} }
            case STRING -> cur.addProperty(leaf, rawVal);
        }
    }

    private static ValueKind detect(String v) {
        if ("true".equalsIgnoreCase(v) || "false".equalsIgnoreCase(v)) return ValueKind.BOOLEAN;
        try { Double.parseDouble(v); return ValueKind.NUMBER; } catch (NumberFormatException ignored) { return ValueKind.STRING; }
    }
    private static String stripQuotes(String s) {
        return (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) ? s.substring(1, s.length() - 1) : s;
    }
}
