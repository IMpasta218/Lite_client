package com.liteclient.skin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.liteclient.mixin.SkinManagerAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class ElyBySkinManager {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final Path SKIN_CACHE_DIR = FabricLoader.getInstance().getConfigDir().resolve("liteclient-skins");
    private static final Map<String, PlayerSkin> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final Set<String> NOT_FOUND = ConcurrentHashMap.newKeySet();

    private ElyBySkinManager() {}

    public static void clearCache() { CACHE.clear(); IN_FLIGHT.clear(); NOT_FOUND.clear(); }

    public static PlayerSkin getOrFetch(String username) {
        if (username == null || username.isBlank()) return null;
        String key = username.toLowerCase(Locale.ROOT);
        PlayerSkin cached = CACHE.get(key);
        if (cached != null) return cached;
        if (NOT_FOUND.contains(key) || !IN_FLIGHT.add(key)) return null;
        fetchAsync(username, key);
        return null;
    }

    public static void prefetch(String username) {
        if (username == null || username.isBlank()) return;
        String key = username.toLowerCase(Locale.ROOT);
        CACHE.remove(key);
        NOT_FOUND.remove(key);
        if (IN_FLIGHT.add(key)) fetchAsync(username, key);
    }

    private static void fetchAsync(String username, String key) {
        CompletableFuture.runAsync(() -> {
            try {
                String encoded = URLEncoder.encode(username, StandardCharsets.UTF_8);
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("http://skinsystem.ely.by/textures/" + encoded))
                        .timeout(Duration.ofSeconds(8)).GET().build();
                HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200 || resp.body() == null || resp.body().isBlank()) { NOT_FOUND.add(key); return; }

                JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
                if (!json.has("SKIN") || !json.get("SKIN").isJsonObject()) { NOT_FOUND.add(key); return; }
                JsonObject skinObj = json.getAsJsonObject("SKIN");
                if (!skinObj.has("url")) { NOT_FOUND.add(key); return; }

                String skinUrl = skinObj.get("url").getAsString();
                boolean isSlim = skinObj.has("metadata") && skinObj.get("metadata").isJsonObject()
                        && skinObj.getAsJsonObject("metadata").has("model")
                        && "slim".equalsIgnoreCase(skinObj.getAsJsonObject("metadata").get("model").getAsString());
                String capeUrl = (json.has("CAPE") && json.get("CAPE").isJsonObject() && json.getAsJsonObject("CAPE").has("url"))
                        ? json.getAsJsonObject("CAPE").get("url").getAsString() : null;

                Minecraft mc = Minecraft.getInstance();
                if (mc.getSkinManager() == null) return;
                SkinTextureDownloader dl = ((SkinManagerAccessor) mc.getSkinManager()).liteclient$getSkinTextureDownloader();
                Files.createDirectories(SKIN_CACHE_DIR);

                String safe = key.replaceAll("[^a-z0-9._-]", "_");
                String sh = Integer.toHexString(skinUrl.hashCode());
                ClientAsset.Texture body = dl.downloadAndRegisterSkin(
                        Identifier.fromNamespaceAndPath("liteclient", "elyby/skin/" + safe + "_" + sh),
                        SKIN_CACHE_DIR.resolve(safe + "_" + sh + "_skin.png"), skinUrl, true).join();
                if (body == null) { NOT_FOUND.add(key); return; }

                ClientAsset.Texture cape = null;
                if (capeUrl != null && !capeUrl.isBlank()) {
                    try {
                        String ch = Integer.toHexString(capeUrl.hashCode());
                        cape = dl.downloadAndRegisterSkin(
                                Identifier.fromNamespaceAndPath("liteclient", "elyby/cape/" + safe + "_" + ch),
                                SKIN_CACHE_DIR.resolve(safe + "_" + ch + "_cape.png"), capeUrl, false).join();
                    } catch (Exception ignored) {}
                }
                CACHE.put(key, PlayerSkin.insecure(body, cape, null, isSlim ? PlayerModelType.SLIM : PlayerModelType.WIDE));
            } catch (Exception ignored) {
                NOT_FOUND.add(key);
            } finally {
                IN_FLIGHT.remove(key);
            }
        });
    }
}
