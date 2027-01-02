package com.liteclient.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.liteclient.config.LiteConfig;
import com.liteclient.mixin.MinecraftUserAccessor;
import com.liteclient.skin.ElyBySkinManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.core.UUIDUtil;
import java.io.IOException;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Pattern;

public class AccountManager {
    public enum AccountType { OFFICIAL, OFFLINE, ELYBY }
    public record SavedAccount(String username, UUID uuid, String accessToken, AccountType type) {}

    private static final Pattern VALID_USERNAME = Pattern.compile("^[a-zA-Z0-9_]{3,16}$");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path ACCOUNTS_PATH = FabricLoader.getInstance().getConfigDir().resolve("liteclient-accounts.json");
    private static final List<SavedAccount> ACCOUNTS = new CopyOnWriteArrayList<>();
    private static volatile HttpClient HTTP = null;
    private static HttpClient http() {
        HttpClient c = HTTP;
        if (c == null) {
            synchronized (AccountManager.class) {
                c = HTTP;
                if (c == null) HTTP = c = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            }
        }
        return c;
    }
    private static volatile AccountType currentType = null;

    public static List<SavedAccount> getAccounts() { return ACCOUNTS; }
    public static boolean isValidUsername(String name) { return name != null && VALID_USERNAME.matcher(name).matches(); }

    public static void load() {
        if (!Files.exists(ACCOUNTS_PATH)) return;
        try {
            Type listType = new TypeToken<List<SavedAccount>>() {}.getType();
            List<SavedAccount> loaded = GSON.fromJson(Files.readString(ACCOUNTS_PATH), listType);
            if (loaded != null) {
                ACCOUNTS.clear();
                for (SavedAccount acc : loaded) {
                    if (acc != null && acc.username() != null && acc.uuid() != null && acc.type() != null) ACCOUNTS.add(acc);
                }
            }
        } catch (Exception ignored) {}
    }

    public static void save() {
        try { Files.createDirectories(ACCOUNTS_PATH.getParent()); Files.writeString(ACCOUNTS_PATH, GSON.toJson(ACCOUNTS)); }
        catch (Exception ignored) {}
    }

    public static void remove(SavedAccount account) { ACCOUNTS.remove(account); save(); }

    public static void switchTo(SavedAccount account) {
        User newUser = new User(account.username(), account.uuid(), account.accessToken() != null ? account.accessToken() : "", Optional.empty(), Optional.empty());
        ((MinecraftUserAccessor) Minecraft.getInstance()).liteclient$setUser(newUser);
        currentType = account.type();
        if (account.type() == AccountType.ELYBY) ElyBySkinManager.prefetch(account.username());
    }

    public static SavedAccount addAndUseOffline(String username) {
        SavedAccount acc = new SavedAccount(username, UUIDUtil.createOfflinePlayerUUID(username), "", AccountType.OFFLINE);
        ACCOUNTS.removeIf(a -> a.type() == AccountType.OFFLINE && a.username().equalsIgnoreCase(username));
        ACCOUNTS.add(acc); save(); switchTo(acc);
        return acc;
    }

    public static CompletableFuture<SavedAccount> loginElyByAsync(String login, String password) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String cleanLogin = login.trim();
                SavedAccount account;
                if (password != null && !password.isEmpty()) {
                    JsonObject req = new JsonObject();
                    req.addProperty("username", cleanLogin); req.addProperty("password", password);
                    req.addProperty("clientToken", UUID.randomUUID().toString()); req.addProperty("requestUser", true);
                    JsonObject res = postJson("https://authserver.ely.by/auth/authenticate", req);
                    if (res.has("errorMessage")) throw new IllegalStateException(res.get("errorMessage").getAsString());
                    if (!res.has("accessToken") || !res.has("selectedProfile")) throw new IllegalStateException("Ely.by auth failed.");
                    JsonObject prof = res.getAsJsonObject("selectedProfile");
                    account = new SavedAccount(prof.get("name").getAsString(), parseUuid(prof.get("id").getAsString()), res.get("accessToken").getAsString(), AccountType.ELYBY);
                } else {
                    if (!isValidUsername(cleanLogin)) throw new IllegalStateException("Skin-only Ely.by needs 3-16 chars.");
                    String name = cleanLogin; UUID uuid = UUIDUtil.createOfflinePlayerUUID(cleanLogin);
                    try {
                        HttpRequest pr = HttpRequest.newBuilder().uri(URI.create("https://authserver.ely.by/api/users/profiles/minecraft/" + enc(cleanLogin)))
                                .timeout(Duration.ofSeconds(8)).GET().build();
                        HttpResponse<String> resp = http().send(pr, HttpResponse.BodyHandlers.ofString());
                        if (resp.statusCode() == 200 && resp.body() != null && !resp.body().isBlank()) {
                            JsonObject pj = JsonParser.parseString(resp.body()).getAsJsonObject();
                            if (pj.has("id") && pj.has("name")) { uuid = parseUuid(pj.get("id").getAsString()); name = pj.get("name").getAsString(); }
                        }
                    } catch (Exception ignored) {}
                    account = new SavedAccount(name, uuid, "", AccountType.ELYBY);
                }
                SavedAccount finalAcc = account;
                Minecraft.getInstance().execute(() -> {
                    ACCOUNTS.removeIf(a -> a.type() == AccountType.ELYBY && a.username().equalsIgnoreCase(finalAcc.username()));
                    ACCOUNTS.add(finalAcc); save(); switchTo(finalAcc);
                });
                return finalAcc;
            } catch (RuntimeException re) { throw re; }
            catch (Exception e) { throw new IllegalStateException(e.getMessage() != null ? e.getMessage() : "Ely.by login error."); }
        });
    }

    public static UUID getCurrentUuid() {
        User u = Minecraft.getInstance().getUser();
        return u.getProfileId() != null ? u.getProfileId() : UUIDUtil.createOfflinePlayerUUID(u.getName());
    }

    public static AccountType getCurrentType() {
        if (currentType != null) return currentType;
        User u = Minecraft.getInstance().getUser();
        for (SavedAccount a : ACCOUNTS) if (a.username().equalsIgnoreCase(u.getName()) && a.uuid().equals(getCurrentUuid())) return a.type();
        String t = u.getAccessToken();
        return (t == null || t.isBlank() || t.equals("0")) ? AccountType.OFFLINE : AccountType.OFFICIAL;
    }

    public static boolean isCurrentOffline() { return getCurrentType() == AccountType.OFFLINE; }
    public static boolean isCurrentElyBy() { return getCurrentType() == AccountType.ELYBY; }
    public static String getCurrentModeLabel() {
        return switch (getCurrentType()) { case OFFICIAL -> "Official"; case ELYBY -> "Ely.by"; case OFFLINE -> "Offline"; };
    }

    public static CompletableFuture<SavedAccount> loginMicrosoftAsync(Consumer<String> status) {
        return CompletableFuture.supplyAsync(() -> {
            String clientId = LiteConfig.get().microsoftClientId;
            if (clientId == null || clientId.isBlank()) throw new IllegalStateException("Set Microsoft Client ID in Right Shift -> Client & UI.");
            try {
                JsonObject dc = postForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode",
                        "client_id=" + enc(clientId.trim()) + "&scope=" + enc("XboxLive.signin offline_access"));
                if (!dc.has("device_code") || !dc.has("user_code")) throw new IllegalStateException("Invalid Client ID.");
                String devCode = dc.get("device_code").getAsString(), userCode = dc.get("user_code").getAsString();
                int interval = dc.has("interval") ? Math.max(2, dc.get("interval").getAsInt()) : 5;
                status.accept("Open " + dc.get("verification_uri").getAsString() + " -> Code: " + userCode);

                String msTok = null;
                for (int i = 0; i < 60; i++) {
                    Thread.sleep(interval * 1000L);
                    JsonObject tj = postForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/token",
                            "grant_type=urn:ietf:params:oauth:grant-type:device_code&client_id=" + enc(clientId.trim()) + "&device_code=" + enc(devCode));
                    if (tj.has("access_token")) { msTok = tj.get("access_token").getAsString(); break; }
                    String err = tj.has("error") ? tj.get("error").getAsString() : "";
                    if (!"authorization_pending".equals(err) && !"slow_down".equals(err)) throw new IllegalStateException("MS login error: " + err);
                }
                if (msTok == null) throw new IllegalStateException("Microsoft login timed out.");

                status.accept("Authenticating with Xbox Live...");
                JsonObject xp = new JsonObject(); xp.addProperty("AuthMethod", "RPS"); xp.addProperty("SiteName", "user.auth.xboxlive.com"); xp.addProperty("RpsTicket", "d=" + msTok);
                JsonObject xr = new JsonObject(); xr.add("Properties", xp); xr.addProperty("RelyingParty", "http://auth.xboxlive.com"); xr.addProperty("TokenType", "JWT");
                JsonObject xbl = postJson("https://user.auth.xboxlive.com/user/authenticate", xr);
                String uhs = xbl.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();

                JsonArray ut = new JsonArray(); ut.add(xbl.get("Token").getAsString());
                JsonObject sp = new JsonObject(); sp.addProperty("SandboxId", "RETAIL"); sp.add("UserTokens", ut);
                JsonObject sr = new JsonObject(); sr.add("Properties", sp); sr.addProperty("RelyingParty", "rp://api.minecraftservices.com/"); sr.addProperty("TokenType", "JWT");
                JsonObject xsts = postJson("https://xsts.auth.xboxlive.com/xsts/authorize", sr);
                if (xsts.has("XErr")) throw new IllegalStateException("Xbox/XSTS error: " + xsts.get("XErr").getAsLong());

                status.accept("Fetching Minecraft profile...");
                JsonObject mr = new JsonObject(); mr.addProperty("identityToken", "XBL3.0 x=" + uhs + ";" + xsts.get("Token").getAsString());
                String mcTok = postJson("https://api.minecraftservices.com/authentication/login_with_xbox", mr).get("access_token").getAsString();

                HttpResponse<String> pr = http().send(HttpRequest.newBuilder().uri(URI.create("https://api.minecraftservices.com/minecraft/profile"))
                        .header("Authorization", "Bearer " + mcTok).GET().build(), HttpResponse.BodyHandlers.ofString());
                JsonObject pj = JsonParser.parseString(pr.body()).getAsJsonObject();
                if (!pj.has("id") || !pj.has("name")) throw new IllegalStateException("No Minecraft Java license on this account.");

                SavedAccount acc = new SavedAccount(pj.get("name").getAsString(), parseUuid(pj.get("id").getAsString()), mcTok, AccountType.OFFICIAL);
                Minecraft.getInstance().execute(() -> {
                    ACCOUNTS.removeIf(a -> a.type() == AccountType.OFFICIAL && a.uuid().equals(acc.uuid()));
                    ACCOUNTS.add(acc); save(); switchTo(acc);
                });
                return acc;
            } catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw new IllegalStateException("Login interrupted."); }
            catch (RuntimeException re) { throw re; }
            catch (Exception e) { throw new IllegalStateException(e.getMessage() != null ? e.getMessage() : "Login network error."); }
        });
    }

    private static UUID parseUuid(String raw) {
        return raw.contains("-") ? UUID.fromString(raw) : UUID.fromString(raw.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"));
    }
    private static JsonObject postForm(String url, String body) throws IOException, InterruptedException {
        return JsonParser.parseString(http().send(HttpRequest.newBuilder().uri(URI.create(url)).header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString()).body()).getAsJsonObject();
    }
    private static JsonObject postJson(String url, JsonObject body) throws IOException, InterruptedException {
        return JsonParser.parseString(http().send(HttpRequest.newBuilder().uri(URI.create(url)).header("Content-Type", "application/json").header("Accept", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString()).body()).getAsJsonObject();
    }
    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
