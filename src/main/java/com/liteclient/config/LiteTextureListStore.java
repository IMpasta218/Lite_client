package com.liteclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class LiteTextureListStore {
    public static final class CustomList {
        public String name = "";
        public String parentCat = ""; // "" = top-level, or category/list name
        public List<String> items = new ArrayList<>();
        public CustomList() {}
        public CustomList(String name, String parentCat) { this.name = name; this.parentCat = parentCat; }
    }

    private static final class Store { public List<CustomList> lists = new ArrayList<>(); }
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("liteclient_tex_lists.json");
    private static Store store = new Store();
    private static boolean loaded = false;

    private LiteTextureListStore() {}

    private static void ensure() { if (!loaded) load(); }

    public static synchronized void load() {
        loaded = true;
        try {
            if (Files.exists(PATH)) {
                Store s = GSON.fromJson(Files.readString(PATH), Store.class);
                if (s != null && s.lists != null) {
                    s.lists.removeIf(l -> l == null);
                    for (CustomList l : s.lists) {
                        if (l.name == null) l.name = "";
                        if (l.parentCat == null) l.parentCat = "";
                        if (l.items == null) l.items = new ArrayList<>();
                        else l.items.removeIf(it -> it == null || it.isEmpty());
                    }
                    store = s;
                }
            }
        } catch (Throwable ignored) {}
    }

    public static synchronized void save() {
        try { Files.createDirectories(PATH.getParent()); Files.writeString(PATH, GSON.toJson(store)); }
        catch (Throwable ignored) {}
    }

    public static synchronized List<CustomList> all() { ensure(); return new ArrayList<>(store.lists); }

    public static synchronized List<CustomList> topLevel() {
        ensure(); List<CustomList> out = new ArrayList<>();
        for (CustomList l : store.lists) if (l.parentCat.isEmpty()) out.add(l);
        return out;
    }

    public static synchronized List<CustomList> childrenOf(String parent) {
        ensure(); List<CustomList> out = new ArrayList<>();
        for (CustomList l : store.lists) if (!l.parentCat.isEmpty() && l.parentCat.equalsIgnoreCase(parent)) out.add(l);
        return out;
    }

    public static synchronized boolean create(String rawName, String parentCat) {
        ensure();
        String n = rawName == null ? "" : rawName.trim();
        String p = parentCat == null ? "" : parentCat.trim();
        if (n.isEmpty() || (!p.isEmpty() && p.equalsIgnoreCase(n))) return false;
        for (CustomList l : store.lists) if (l.name.equalsIgnoreCase(n) && l.parentCat.equalsIgnoreCase(p)) return false;
        store.lists.add(new CustomList(n, p));
        save();
        return true;
    }

    public static synchronized void delete(CustomList target) {
        ensure();
        if (target == null) return;
        java.util.Set<CustomList> toRemove = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        java.util.ArrayDeque<CustomList> q = new java.util.ArrayDeque<>();
        toRemove.add(target); q.add(target);
        while (!q.isEmpty()) {
            CustomList cur = q.poll();
            for (CustomList l : store.lists) {
                if (!toRemove.contains(l) && !l.parentCat.isEmpty() && l.parentCat.equalsIgnoreCase(cur.name)) {
                    boolean dupSibling = false;
                    for (CustomList other : store.lists) {
                        if (!toRemove.contains(other) && other.name.equalsIgnoreCase(cur.name)) { dupSibling = true; break; }
                    }
                    if (!dupSibling) { toRemove.add(l); q.add(l); }
                }
            }
        }
        store.lists.removeIf(toRemove::contains);
        save();
    }

    public static synchronized boolean toggleItem(CustomList l, String itemKey) {
        ensure();
        if (l == null || itemKey == null || itemKey.isEmpty()) return false;
        boolean added;
        if (l.items.contains(itemKey)) { l.items.remove(itemKey); added = false; }
        else { l.items.add(itemKey); added = true; }
        save();
        return added;
    }
}
