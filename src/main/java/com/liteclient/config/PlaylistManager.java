package com.liteclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class PlaylistManager {
    public static final String PL_ALL = "All";
    public static final String PL_MC = "MC OST";
    public static final String PL_LOCAL = "My Music";

    public static final Path MUSIC_DIR = FabricLoader.getInstance().getConfigDir().resolve("liteclient_music");
    private static final Path STORE_PATH = FabricLoader.getInstance().getConfigDir().resolve("liteclient_playlists.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> SUPPORTED_EXT = Set.of(
            ".wav", ".aiff", ".au", ".ogg", ".mp3", ".flac", ".m4a", ".opus", ".aac", ".wma"
    );

    public static final class Data {
        public boolean shuffle = false;
        public int repeatMode = 1; // 0=Off, 1=All, 2=One
        public float volume = 0.70f;
        public String lastCustomPlaylist = "";
        public Map<String, List<String>> playlists = new LinkedHashMap<>();
    }

    private static Data data = new Data();
    private static final List<Path> localFiles = new ArrayList<>();
    private static boolean loaded = false;

    private PlaylistManager() {}

    public static synchronized void load() {
        loaded = true;
        try {
            if (!Files.isDirectory(MUSIC_DIR)) {
                Files.createDirectories(MUSIC_DIR);
                Files.writeString(MUSIC_DIR.resolve("README.txt"),
                        "Drop audio files here and hit Refresh inside LiteMenu -> Music!\n"
                        + "Built-in (no tools needed): .wav, .aiff, .au, .ogg\n"
                        + "With ffmpeg installed on Linux: .mp3, .flac, .m4a, .opus, .aac, .wma\n");
            }
            if (Files.exists(STORE_PATH)) {
                Data d = GSON.fromJson(Files.readString(STORE_PATH), Data.class);
                if (d != null) {
                    if (d.playlists == null) d.playlists = new LinkedHashMap<>();
                    if (d.lastCustomPlaylist == null) d.lastCustomPlaylist = "";
                    d.volume = Math.max(0.0f, Math.min(1.0f, d.volume));
                    d.repeatMode = Math.max(0, Math.min(2, d.repeatMode));
                    data = d;
                }
            } else {
                save();
            }
        } catch (Throwable ignored) {}
        scanLocalFiles();
        java.util.concurrent.CompletableFuture.runAsync(PlaylistManager::extractPendingMp4s);
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(STORE_PATH.getParent());
            Files.writeString(STORE_PATH, GSON.toJson(data));
        } catch (Throwable ignored) {}
    }

    private static void ensure() { if (!loaded) load(); }
    public static synchronized Data getData() { ensure(); return data; }

    public static int extractPendingMp4s() {
        if (!Files.isDirectory(MUSIC_DIR)) return 0;
        List<Path> mp4s = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(MUSIC_DIR, "*.mp4")) {
            for (Path p : ds) if (Files.isRegularFile(p)) mp4s.add(p);
        } catch (Throwable ignored) {}
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(MUSIC_DIR, "*.MP4")) {
            for (Path p : ds) if (Files.isRegularFile(p)) mp4s.add(p);
        } catch (Throwable ignored) {}
        int ok = 0;
        for (Path p : mp4s) {
            if (com.liteclient.hud.LiteLocalAudio.extractAudioFromMp4(p, MUSIC_DIR) != null) ok++;
        }
        if (ok > 0) scanLocalFiles();
        return ok;
    }

    public static synchronized void scanLocalFiles() {
        localFiles.clear();
        if (!Files.isDirectory(MUSIC_DIR)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(MUSIC_DIR)) {
            for (Path p : ds) {
                if (!Files.isRegularFile(p)) continue;
                String fn = p.getFileName().toString().toLowerCase(Locale.ROOT);
                int dot = fn.lastIndexOf('.');
                if (dot >= 0 && SUPPORTED_EXT.contains(fn.substring(dot))) localFiles.add(p);
            }
        } catch (Throwable ignored) {}
        localFiles.sort((a, b) -> a.getFileName().toString().compareToIgnoreCase(b.getFileName().toString()));
    }

    public static synchronized List<Path> getLocalFiles() { ensure(); return new ArrayList<>(localFiles); }

    public static synchronized Path resolveFile(String fileName) {
        ensure();
        for (Path p : localFiles) if (p.getFileName().toString().equals(fileName)) return p;
        return null;
    }

    public static synchronized List<String> getAllPlaylistNames() {
        ensure();
        List<String> out = new ArrayList<>();
        out.add(PL_ALL); out.add(PL_MC); out.add(PL_LOCAL);
        out.addAll(data.playlists.keySet());
        return out;
    }

    public static boolean isBuiltin(String name) {
        return PL_ALL.equals(name) || PL_MC.equals(name) || PL_LOCAL.equals(name);
    }

    public static synchronized boolean createPlaylist(String raw) {
        ensure();
        String n = raw == null ? "" : raw.replaceAll("[^a-zA-Z0-9 _-]", "").trim();
        if (n.isEmpty() || isBuiltin(n) || data.playlists.containsKey(n)) return false;
        data.playlists.put(n, new ArrayList<>());
        data.lastCustomPlaylist = n;
        save();
        return true;
    }

    public static synchronized boolean deletePlaylist(String name) {
        ensure();
        if (isBuiltin(name) || data.playlists.remove(name) == null) return false;
        if (name.equals(data.lastCustomPlaylist)) {
            data.lastCustomPlaylist = data.playlists.isEmpty() ? "" : data.playlists.keySet().iterator().next();
        }
        save();
        return true;
    }

    public static synchronized List<String> getTrackKeys(String playlist) {
        ensure();
        List<String> custom = data.playlists.get(playlist);
        return custom != null ? new ArrayList<>(custom) : new ArrayList<>();
    }

    public static synchronized boolean addTrackToPlaylist(String playlist, String key) {
        ensure();
        if (playlist == null || playlist.isEmpty() || isBuiltin(playlist)) return false;
        List<String> list = data.playlists.computeIfAbsent(playlist, k -> new ArrayList<>());
        if (list.contains(key)) return false;
        list.add(key);
        data.lastCustomPlaylist = playlist;
        save();
        return true;
    }

    public static synchronized void removeTrackFromPlaylist(String playlist, String key) {
        ensure();
        List<String> list = data.playlists.get(playlist);
        if (list != null && list.remove(key)) save();
    }
}
