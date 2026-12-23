package com.liteclient.friends;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class FriendsManager {
    public enum FriendType { OFFLINE, ELYBY, OFFICIAL }

    public record FriendEntry(String username, String serverIp, FriendType type) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FRIENDS_PATH = FabricLoader.getInstance().getConfigDir().resolve("liteclient-friends.json");
    private static final List<FriendEntry> FRIENDS = new CopyOnWriteArrayList<>();

    public static List<FriendEntry> getFriends() { return FRIENDS; }

    public static void load() {
        if (!Files.exists(FRIENDS_PATH)) return;
        try {
            Type listType = new TypeToken<List<FriendEntry>>() {}.getType();
            List<FriendEntry> loaded = GSON.fromJson(Files.readString(FRIENDS_PATH), listType);
            if (loaded != null) {
                FRIENDS.clear();
                for (FriendEntry f : loaded) {
                    if (f != null && f.username() != null && !f.username().isBlank()) {
                        FRIENDS.add(new FriendEntry(
                                f.username(),
                                f.serverIp() == null ? "" : f.serverIp(),
                                f.type() == null ? FriendType.OFFLINE : f.type()
                        ));
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    public static void save() {
        try {
            Files.createDirectories(FRIENDS_PATH.getParent());
            Files.writeString(FRIENDS_PATH, GSON.toJson(FRIENDS));
        } catch (Exception ignored) {}
    }

    public static void addOrUpdate(String username, String serverIp, FriendType type) {
        String cleanUser = username.trim();
        String cleanIp = serverIp == null ? "" : serverIp.trim();
        FriendType cleanType = type == null ? FriendType.OFFLINE : type;
        FRIENDS.removeIf(f -> f.username().equalsIgnoreCase(cleanUser));
        FRIENDS.add(new FriendEntry(cleanUser, cleanIp, cleanType));
        save();
    }

    public static void remove(FriendEntry entry) {
        FRIENDS.remove(entry);
        save();
    }
}
