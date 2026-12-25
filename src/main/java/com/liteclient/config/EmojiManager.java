package com.liteclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class EmojiManager {
    public record EmojiEntry(String code, String glyph, String keywords, boolean custom) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("liteclient_emojis.json");
    private static final Type MAP_TYPE = new TypeToken<LinkedHashMap<String, String>>() {}.getType();

    private static final Map<String, String> CUSTOM = new LinkedHashMap<>();
    private static final Map<String, String> LOOKUP = new LinkedHashMap<>();
    private static final List<EmojiEntry> ALL = new ArrayList<>();
    private static boolean loaded = false;

    private static final String[][] BUILTIN = {
            {"smile", "☺", "happy face"}, {"happy", "☻", "smile face dark"}, {"tsu", "ツ", "shrug smile jp"},
            {"wink", ";)", "wink face"}, {"grin", ":D", "laugh happy"}, {"sad", ":(", "cry frown"},
            {"cry", ";_;", "sad tears"}, {"cool", "B)", "sunglasses"}, {"uwu", "UwU", "cute"},
            {"owo", "OwO", "cute surprised"}, {"cute", "(•‿•)", "smile wholesome"}, {"blush", "(⁄ ⁄•⁄ω⁄•⁄ ⁄)", "shy"},
            {"shrug", "¯\\_(ツ)_/¯", "idk dunno"}, {"flip", "(╯°□°)╯︵ ┻━┻", "table rage angry"}, {"unflip", "┬─┬ ノ( ゜-゜ノ)", "calm table"},
            {"fight", "(ง'̀-'́)ง", "pvp punch"}, {"lenny", "( ͡° ͜ʖ ͡°)", "face smirk"}, {"wave", "o/", "hi hello bye"},
            {"o7", "o7", "salute respect"}, {"heart", "♥", "love red"}, {"redheart", "❤", "love heart"},
            {"love", "<3", "heart"}, {"broken", "</3", "sad heart"}, {"star", "★", "fav"},
            {"star2", "☆", "outline star"}, {"sparkle", "✦", "shine glint"}, {"fire", "🔥", "flame hot lit"},
            {"zap", "⚡", "lightning bolt"}, {"sword", "⚔", "pvp fight blade"}, {"bow", "🏹", "arrow shoot"},
            {"shield", "🛡", "block defend"}, {"pickaxe", "⛏", "mine tool"}, {"gem", "💎", "diamond"},
            {"diamond", "♦", "suit gem"}, {"spade", "♠", "suit card"}, {"club", "♣", "suit card"},
            {"crown", "👑", "king queen win"}, {"skull", "💀", "dead rip ded"}, {"rip", "RIP", "dead skull"},
            {"check", "✔", "yes ok done"}, {"yes", "✔", "check tick"}, {"x", "✘", "no cross fail"},
            {"no", "✘", "x cross"}, {"warn", "⚠", "alert danger"}, {"100", "💯", "perfect true"},
            {"eyes", "👀", "look see watch"}, {"sun", "☀", "day bright"}, {"moon", "☽", "night dark"},
            {"cloud", "☁", "sky weather"}, {"rain", "☂", "umbrella wet"}, {"snow", "☃", "snowman cold"},
            {"music", "♪", "note song"}, {"notes", "♫", "music song"}, {"flower", "✿", "cute blossom"},
            {"clover", "☘", "luck lucky"}, {"peace", "✌", "v sign"}, {"yin", "☯", "balance"},
            {"infinity", "∞", "forever inf"}, {"arrow", "➜", "right next"}, {"up", "▲", "triangle"},
            {"down", "▼", "triangle"}, {"left", "◀", "triangle"}, {"right", "▶", "triangle"},
            {"gg", "gg", "good game"}, {"glhf", "glhf", "good luck have fun"}, {"wp", "wp", "well played"},
            {"ez", "ez", "easy"}, {"w", "W", "win dub"}, {"l", "L", "loss rip"},
            {"coffee", "☕", "tea drink mug"}, {"deg", "°", "degree temp"}, {"tm", "™", "trademark"}
    };

    private EmojiManager() {}

    public static synchronized void load() {
        loaded = true;
        CUSTOM.clear();
        try {
            if (!Files.exists(PATH)) {
                CUSTOM.put("pog", "★ POG ★");
                CUSTOM.put("sus", "ඞ");
                save();
            } else {
                Map<String, String> read = GSON.fromJson(Files.readString(PATH), MAP_TYPE);
                if (read != null) {
                    for (Map.Entry<String, String> e : read.entrySet()) {
                        String code = sanitizeCode(e.getKey());
                        if (!code.isEmpty() && e.getValue() != null && !e.getValue().isEmpty()) {
                            CUSTOM.put(code, e.getValue());
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        rebuild();
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(PATH.getParent());
            Files.writeString(PATH, GSON.toJson(CUSTOM));
        } catch (Throwable ignored) {}
    }

    private static void ensureLoaded() { if (!loaded) load(); }

    private static void rebuild() {
        LOOKUP.clear();
        ALL.clear();
        for (Map.Entry<String, String> e : CUSTOM.entrySet()) {
            LOOKUP.put(e.getKey(), e.getValue());
            ALL.add(new EmojiEntry(e.getKey(), e.getValue(), e.getKey() + " custom", true));
        }
        for (String[] b : BUILTIN) {
            if (!LOOKUP.containsKey(b[0])) {
                LOOKUP.put(b[0], b[1]);
                ALL.add(new EmojiEntry(b[0], b[1], b[0] + " " + b[2], false));
            }
        }
    }

    public static String sanitizeCode(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        while (s.startsWith(":")) s = s.substring(1);
        while (s.endsWith(":")) s = s.substring(0, s.length() - 1);
        StringBuilder out = new StringBuilder(Math.min(24, s.length()));
        for (int i = 0; i < s.length() && out.length() < 24; i++) {
            char c = s.charAt(i);
            if (c == ' ') out.append('_');
            else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '+') out.append(c);
        }
        return out.toString();
    }

    public static synchronized List<EmojiEntry> getAll() { ensureLoaded(); return ALL; }

    public static synchronized boolean addCustom(String rawCode, String rawGlyph) {
        ensureLoaded();
        String code = sanitizeCode(rawCode);
        String glyph = rawGlyph == null ? "" : rawGlyph.trim();
        if (code.isEmpty() || glyph.isEmpty()) return false;
        CUSTOM.put(code, glyph);
        save();
        rebuild();
        return true;
    }

    public static synchronized boolean removeCustom(String code) {
        ensureLoaded();
        if (CUSTOM.remove(code) == null) return false;
        save();
        rebuild();
        return true;
    }

    public static String replaceShortcodes(String text) {
        if (text == null || text.isEmpty() || text.charAt(0) == '/' || text.indexOf(':') < 0) return text;
        ensureLoaded();
        StringBuilder sb = null;
        int len = text.length(), i = 0;
        while (i < len) {
            if (text.charAt(i) == ':') {
                int close = text.indexOf(':', i + 1);
                if (close > i + 1 && close - i <= 26) {
                    String key = text.substring(i + 1, close).toLowerCase(Locale.ROOT);
                    String rep = LOOKUP.get(key);
                    if (rep != null) {
                        if (sb == null) { sb = new StringBuilder(len + 8); sb.append(text, 0, i); }
                        sb.append(rep);
                        i = close + 1;
                        continue;
                    }
                }
            }
            if (sb != null) sb.append(text.charAt(i));
            i++;
        }
        return sb != null ? sb.toString() : text;
    }
}
