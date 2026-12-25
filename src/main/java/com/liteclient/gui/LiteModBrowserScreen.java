package com.liteclient.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.liteclient.config.LiteConfig;
import com.liteclient.config.ModToggleManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public class LiteModBrowserScreen extends Screen {
    private static final int HEADER_H = 38, BAR_H = 26, ROW_H = 44, GAP = 5, STEP = ROW_H + GAP;
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private final Screen parent;
    private final List<RemoteMod> results = new ArrayList<>();
    private boolean useCurseForge = false, only262 = true, loading = false, fetchedOnce = false;
    private String query = "", status = "Trending Fabric 26.2 mods";
    private int statusCol = PolyUI.TEXT_MUTED;
    private double scroll = 0.0, maxScroll = 0.0;
    private long lastFrameNs = 0L;

    private EditBox searchBox, cfKeyBox;
    private int panelX, panelW, headerY, tabY, searchY, keyY, listTop, listBot;
    private int tabMRX, tabCFX, tabW, searchX, searchW, keyX, keyW;

    private final PolyUI.Btn btnBack = new PolyUI.Btn("Back", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnVer = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnSearch = new PolyUI.Btn("Search", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnSaveKey = new PolyUI.Btn("Save Key", PolyUI.Btn.PRIMARY);

    public LiteModBrowserScreen(Screen parent) {
        super(Component.literal("Get Fabric Mods"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int padX = Math.max(12, Math.min(28, this.width / 26));
        this.panelW = Math.min(580, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.tabY = this.headerY + HEADER_H + 6;
        this.searchY = this.tabY + BAR_H + 6;
        this.keyY = this.searchY + 28;
        this.listTop = this.useCurseForge ? (this.keyY + 28) : (this.searchY + 28);
        this.listBot = this.height - 10;

        setRect(this.btnBack, this.panelX + this.panelW - 60, this.headerY + 8, 50, 22);
        this.tabW = 132; this.tabMRX = this.panelX; this.tabCFX = this.panelX + this.tabW + 6;
        setRect(this.btnVer, this.panelX + this.panelW - 96, this.tabY + 2, 96, 22);

        int sw = 62; this.searchX = this.panelX; this.searchW = this.panelW - sw - 6;
        setRect(this.btnSearch, this.searchX + this.searchW + 6, this.searchY, sw, 22);

        String prevQ = this.searchBox != null ? this.searchBox.getValue() : this.query;
        this.searchBox = makeInput(this.searchX + 20, this.searchY + 7, this.searchW - 28, 64, "Search Fabric mods...", prevQ);
        this.searchBox.setResponder(v -> this.query = v == null ? "" : v);
        this.addRenderableWidget(this.searchBox);

        int skw = 68; this.keyX = this.panelX; this.keyW = this.panelW - skw - 6;
        setRect(this.btnSaveKey, this.keyX + this.keyW + 6, this.keyY, skw, 22);
        this.cfKeyBox = makeInput(this.keyX + 8, this.keyY + 7, this.keyW - 14, 128, "Paste CurseForge x-api-key here...", LiteConfig.get().curseForgeApiKey);
        this.cfKeyBox.setVisible(this.useCurseForge);
        this.addRenderableWidget(this.cfKeyBox);

        recalcScroll();
        if (!this.fetchedOnce) { this.fetchedOnce = true; runSearch(); }
    }

    private EditBox makeInput(int x, int y, int w, int max, String hint, String val) {
        EditBox b = new EditBox(this.font, x, y, Math.max(24, w), 12, Component.literal(hint));
        b.setBordered(false); b.setMaxLength(max); b.setTextColor(PolyUI.TEXT_PRIMARY);
        b.setHint(Component.literal(hint)); b.setValue(val == null ? "" : val);
        return b;
    }

    private void recalcScroll() {
        int vh = Math.max(0, this.listBot - this.listTop), ch = this.results.isEmpty() ? 0 : this.results.size() * STEP - GAP;
        this.maxScroll = Math.max(0.0, ch - vh);
        this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll));
    }

    private void runSearch() {
        if (this.loading) return;
        final String q = (this.searchBox != null ? this.searchBox.getValue() : this.query).trim();
        final boolean cf = this.useCurseForge, v262 = this.only262;
        final String cfKey = LiteConfig.get().curseForgeApiKey == null ? "" : LiteConfig.get().curseForgeApiKey.trim();
        if (cf && cfKey.isEmpty()) { this.results.clear(); recalcScroll(); this.status = "Enter CurseForge API Key above (or use Modrinth)"; this.statusCol = PolyUI.AMBER; return; }
        this.loading = true; this.status = "Searching " + (cf ? "CurseForge..." : "Modrinth..."); this.statusCol = PolyUI.SKY;

        CompletableFuture.runAsync(() -> {
            try {
                List<RemoteMod> found = cf ? searchCF(q, cfKey) : searchMR(q, v262);
                if (this.minecraft != null) this.minecraft.execute(() -> {
                    this.loading = false; this.results.clear(); this.results.addAll(found);
                    this.scroll = 0.0; recalcScroll();
                    this.status = found.isEmpty() ? "No Fabric mods found" : ("Found " + found.size() + " mods");
                    this.statusCol = found.isEmpty() ? PolyUI.AMBER : PolyUI.GREEN;
                });
            } catch (Throwable t) {
                if (this.minecraft != null) this.minecraft.execute(() -> { this.loading = false; this.status = "Search failed: " + t.getMessage(); this.statusCol = PolyUI.DANGER; });
            }
        });
    }

    private static List<RemoteMod> searchMR(String q, boolean v262) throws Exception {
        String facets = v262 ? "[[\"project_type:mod\"],[\"categories:fabric\"],[\"versions:26.2\"]]" : "[[\"project_type:mod\"],[\"categories:fabric\"]]";
        String body = httpGet("https://api.modrinth.com/v2/search?query=" + enc(q) + "&facets=" + enc(facets) + "&limit=24", null);
        JsonArray hits = JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("hits");
        List<RemoteMod> out = new ArrayList<>();
        if (hits == null) return out;
        for (JsonElement el : hits) {
            JsonObject o = el.getAsJsonObject();
            String id = str(o, "project_id"), slug = str(o, "slug"), title = str(o, "title"), author = str(o, "author");
            String desc = str(o, "description").replace('\n', ' ').replace('\r', ' ');
            long dl = o.has("downloads") ? o.get("downloads").getAsLong() : 0L;
            RemoteMod m = new RemoteMod(false, id, title, author, desc, fmtDl(dl), String.valueOf(Character.toUpperCase(title.isEmpty() ? '?' : title.charAt(0))));
            if (FabricLoader.getInstance().isModLoaded(slug)) m.state = 2;
            out.add(m);
        }
        return out;
    }

    private static List<RemoteMod> searchCF(String q, String key) throws Exception {
        String body = httpGet("https://api.curseforge.com/v1/mods/search?gameId=432&classId=6&modLoaderType=4&searchFilter=" + enc(q) + "&pageSize=24&sortField=2&sortOrder=desc", key);
        JsonArray data = JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("data");
        List<RemoteMod> out = new ArrayList<>();
        if (data == null) return out;
        for (JsonElement el : data) {
            JsonObject o = el.getAsJsonObject();
            String id = String.valueOf(o.get("id").getAsLong()), title = str(o, "name"), desc = str(o, "summary").replace('\n', ' ').replace('\r', ' ');
            String author = (o.has("authors") && o.getAsJsonArray("authors").size() > 0) ? str(o.getAsJsonArray("authors").get(0).getAsJsonObject(), "name") : "";
            long dl = o.has("downloadCount") ? o.get("downloadCount").getAsLong() : 0L;
            out.add(new RemoteMod(true, id, title, author, desc, fmtDl(dl), String.valueOf(Character.toUpperCase(title.isEmpty() ? '?' : title.charAt(0)))));
        }
        return out;
    }

    private void installMod(RemoteMod m) {
        if (m.state != 0) return;
        m.state = 1; this.status = "Downloading " + m.title + "..."; this.statusCol = PolyUI.SKY;
        final String cfKey = LiteConfig.get().curseForgeApiKey == null ? "" : LiteConfig.get().curseForgeApiKey.trim();

        CompletableFuture.runAsync(() -> {
            try {
                Path modsDir = ModToggleManager.getModsDir();
                Files.createDirectories(modsDir);
                int extraDeps = 0;
                if (m.curseForge) {
                    String[] info = resolveCF(m.id, cfKey);
                    if (info == null) throw new IllegalStateException("No downloadable jar found");
                    downloadJar(info[0], info[1], cfKey, modsDir);
                } else {
                    JsonObject ver = pickModrinthVersion(m.id, this.only262);
                    if (ver == null) throw new IllegalStateException("No Fabric version found");
                    String[] info = extractMrFile(ver);
                    if (info == null) throw new IllegalStateException("No primary jar found");
                    downloadJar(info[0], info[1], null, modsDir);
                    JsonArray deps = ver.getAsJsonArray("dependencies");
                    if (deps != null) {
                        for (JsonElement de : deps) {
                            JsonObject dep = de.getAsJsonObject();
                            if ("required".equals(str(dep, "dependency_type")) && !str(dep, "project_id").isEmpty()) {
                                String depId = str(dep, "project_id");
                                if ("P7dR8mSH".equals(depId) && FabricLoader.getInstance().isModLoaded("fabric-api")) continue;
                                JsonObject dv = pickModrinthVersion(depId, this.only262);
                                String[] di = dv != null ? extractMrFile(dv) : null;
                                if (di != null && !Files.exists(modsDir.resolve(safeJarName(di[1])))) { downloadJar(di[0], di[1], null, modsDir); extraDeps++; }
                            }
                        }
                    }
                }
                final int depsCnt = extraDeps;
                if (this.minecraft != null) this.minecraft.execute(() -> {
                    m.state = 2;
                    this.status = "Installed " + m.title + (depsCnt > 0 ? " (+" + depsCnt + " dep)" : "") + " — Restart to load";
                    this.statusCol = PolyUI.GREEN;
                });
            } catch (Throwable t) {
                if (this.minecraft != null) this.minecraft.execute(() -> { m.state = 0; this.status = "Failed: " + t.getMessage(); this.statusCol = PolyUI.DANGER; });
            }
        });
    }

    private static JsonObject pickModrinthVersion(String projectId, boolean v262) throws Exception {
        JsonArray vers = JsonParser.parseString(httpGet("https://api.modrinth.com/v2/project/" + enc(projectId) + "/version?loaders=" + enc("[\"fabric\"]"), null)).getAsJsonArray();
        if (vers.isEmpty()) return null;
        if (v262) for (JsonElement el : vers) {
            JsonArray gvs = el.getAsJsonObject().getAsJsonArray("game_versions");
            if (gvs != null) for (JsonElement gv : gvs) if ("26.2".equals(gv.getAsString())) return el.getAsJsonObject();
        }
        return vers.get(0).getAsJsonObject();
    }

    private static String[] extractMrFile(JsonObject ver) {
        JsonArray files = ver.getAsJsonArray("files");
        if (files == null || files.isEmpty()) return null;
        JsonObject f = files.get(0).getAsJsonObject();
        for (JsonElement el : files) if (el.getAsJsonObject().has("primary") && el.getAsJsonObject().get("primary").getAsBoolean()) { f = el.getAsJsonObject(); break; }
        return new String[]{str(f, "url"), str(f, "filename")};
    }

    private static String[] resolveCF(String modId, String key) throws Exception {
        JsonArray files = JsonParser.parseString(httpGet("https://api.curseforge.com/v1/mods/" + enc(modId) + "/files?pageSize=10", key)).getAsJsonObject().getAsJsonArray("data");
        if (files == null || files.isEmpty()) return null;
        JsonObject f = files.get(0).getAsJsonObject();
        String url = str(f, "downloadUrl"), fn = str(f, "fileName");
        if (url.isEmpty()) {
            String ub = httpGet("https://api.curseforge.com/v1/mods/" + enc(modId) + "/files/" + f.get("id").getAsLong() + "/download-url", key);
            url = str(JsonParser.parseString(ub).getAsJsonObject(), "data");
        }
        return url.isEmpty() ? null : new String[]{url, fn};
    }

    private static String safeJarName(String raw) { String n = raw.replaceAll("[\\\\/:*?\"<>|]", "_"); return n.toLowerCase(Locale.ROOT).endsWith(".jar") ? n : n + ".jar"; }
    private static void downloadJar(String url, String rawFn, String cfKey, Path dir) throws Exception {
        String fn = safeJarName(rawFn); Path tmp = dir.resolve(fn + ".part"), dst = dir.resolve(fn);
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "LiteClient/1.0.0").timeout(Duration.ofSeconds(30)).GET();
        if (cfKey != null && !cfKey.isEmpty()) rb.header("x-api-key", cfKey);
        HttpResponse<InputStream> res = HTTP.send(rb.build(), HttpResponse.BodyHandlers.ofInputStream());
        if (res.statusCode() >= 400) throw new IllegalStateException("HTTP " + res.statusCode());
        try (InputStream in = res.body()) { Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING); }
        Files.move(tmp, dst, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String httpGet(String url, String cfKey) throws Exception {
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "LiteClient/1.0.0").header("Accept", "application/json").timeout(Duration.ofSeconds(10)).GET();
        if (cfKey != null && !cfKey.isEmpty()) rb.header("x-api-key", cfKey);
        HttpResponse<String> res = HTTP.send(rb.build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() >= 400) throw new IllegalStateException("HTTP " + res.statusCode());
        return res.body();
    }
    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static String str(JsonObject o, String k) { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : ""; }
    private static String fmtDl(long n) { return n >= 1_000_000 ? String.format(Locale.ROOT, "%.1fM", n / 1e6) : (n >= 1000 ? (n / 1000) + "K" : String.valueOf(n)); }

    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float d) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1e9f);
        this.lastFrameNs = now;
        LiteConfig cfg = LiteConfig.get();
        if (cfg.lowSpecMode) g.fill(0, 0, this.width, this.height, PolyUI.BG_BASE);
        else PolyUI.drawBackdrop(g, this.width, this.height);

        PolyUI.drawCard(g, this.panelX, this.headerY, this.panelW, HEADER_H, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, this.useCurseForge ? PolyUI.AMBER : PolyUI.GREEN);
        g.text(this.font, "Get Mods", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        int stX = this.panelX + 22 + this.font.width("Get Mods") + 8;
        g.text(this.font, this.font.plainSubstrByWidth(this.status, Math.max(40, this.btnBack.x - stX - 10)), stX, this.headerY + 15, this.statusCol, false);
        this.btnBack.draw(g, this.font, mx, my, true, dt);

        drawTab(g, this.tabMRX, this.tabY, this.tabW, 24, "Modrinth (No Key)", !this.useCurseForge, PolyUI.GREEN, mx, my);
        drawTab(g, this.tabCFX, this.tabY, this.tabW, 24, "CurseForge (Key)", this.useCurseForge, PolyUI.AMBER, mx, my);
        this.btnVer.draw(g, this.font, mx, my, true, dt);
        g.centeredText(this.font, this.only262 ? "MC 26.2 Only" : "All Versions", this.btnVer.x + this.btnVer.w / 2, this.btnVer.y + 7, this.only262 ? PolyUI.SKY : PolyUI.TEXT_MUTED);

        boolean sf = this.searchBox != null && this.searchBox.isFocused();
        PolyUI.drawCard(g, this.searchX, this.searchY, this.searchW, 22, 6, PolyUI.INPUT_BG, sf ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.searchX + 7, this.searchY + 7, sf ? PolyUI.ACCENT_HOVER : PolyUI.TEXT_DIM);
        this.btnSearch.draw(g, this.font, mx, my, true, dt);

        if (this.useCurseForge) {
            boolean kf = this.cfKeyBox != null && this.cfKeyBox.isFocused();
            PolyUI.drawCard(g, this.keyX, this.keyY, this.keyW, 22, 6, PolyUI.INPUT_BG, kf ? PolyUI.AMBER : PolyUI.BORDER, 0, false);
            this.btnSaveKey.draw(g, this.font, mx, my, true, dt);
        }

        int rPad = this.maxScroll > 0 ? 8 : 0, cw = this.panelW - rPad;
        g.enableScissor(this.panelX - 2, this.listTop - 2, this.panelX + this.panelW + 2, this.listBot + 2);
        if (this.results.isEmpty()) {
            g.centeredText(this.font, this.loading ? "Searching..." : this.status, this.width / 2, this.listTop + Math.max(10, (this.listBot - this.listTop) / 2 - 4), this.statusCol);
        } else {
            int first = Math.max(0, (int) (this.scroll / STEP));
            for (int i = first; i < this.results.size(); i++) {
                int ry = this.listTop + i * STEP - (int) this.scroll;
                if (ry > this.listBot) break;
                if (ry + ROW_H < this.listTop) continue;
                RemoteMod rm = this.results.get(i);
                boolean hov = my >= this.listTop && my < this.listBot && hit(mx, my, this.panelX, ry, cw, ROW_H);
                int acc = rm.curseForge ? PolyUI.AMBER : PolyUI.GREEN;
                PolyUI.drawCard(g, this.panelX, ry, cw, ROW_H, 6, hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG, rm.state == 2 ? PolyUI.GREEN : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), PolyUI.SHEEN, false);
                PolyUI.drawCard(g, this.panelX + 8, ry + 8, 28, 28, 6, PolyUI.withAlpha(acc, 0x24), PolyUI.withAlpha(acc, 0x76), 0, false);
                g.centeredText(this.font, rm.glyph, this.panelX + 22, ry + 18, acc);

                String bTxt = rm.state == 2 ? "Installed" : (rm.state == 1 ? "Saving..." : "Install");
                rm.btn = new PolyUI.Btn(bTxt, rm.state == 2 ? PolyUI.Btn.GHOST : PolyUI.Btn.PRIMARY);
                rm.btn.enabled = rm.state == 0; setRect(rm.btn, this.panelX + cw - 72, ry + 11, 64, 22);
                rm.btn.draw(g, this.font, mx, my, my >= this.listTop && my < this.listBot, dt);

                int dw = this.font.width(rm.downloads) + 12, dx = rm.btn.x - dw - 6;
                PolyUI.drawPill(g, this.font, dx, ry + 8, 14, rm.downloads, PolyUI.SKY, PolyUI.withAlpha(PolyUI.SKY, 0x20), PolyUI.withAlpha(PolyUI.SKY, 0x60));
                int tx = this.panelX + 44, maxTitleW = Math.max(30, dx - tx - 8);
                String tDraw = this.font.plainSubstrByWidth(rm.title, maxTitleW);
                g.text(this.font, tDraw, tx, ry + 8, PolyUI.TEXT_PRIMARY, true);
                if (!rm.author.isEmpty() && this.font.width(tDraw) + 40 < maxTitleW) g.text(this.font, "by " + rm.author, tx + this.font.width(tDraw) + 6, ry + 8, PolyUI.TEXT_DIM, false);
                g.text(this.font, this.font.plainSubstrByWidth(rm.desc, Math.max(40, rm.btn.x - tx - 10)), tx, ry + 24, PolyUI.TEXT_MUTED, false);
            }
        }
        g.disableScissor();
        PolyUI.drawScrollbar(g, this.panelX + this.panelW - 4, this.listTop, this.listBot, this.scroll, this.maxScroll, this.results.size() * STEP);
        super.extractRenderState(g, mx, my, d);
    }

    private void drawTab(GuiGraphicsExtractor g, int x, int y, int w, int h, String lbl, boolean act, int col, int mx, int my) {
        boolean hov = hit(mx, my, x, y, w, h);
        PolyUI.drawCard(g, x, y, w, h, 6, act ? PolyUI.withAlpha(col, 0x26) : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), act ? col : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), PolyUI.SHEEN, false);
        PolyUI.drawGlowDot(g, x + 8, y + 9, act ? col : PolyUI.TEXT_DIM);
        g.text(this.font, lbl, x + 18, y + 8, act ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, act);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, dbl)) return true;
        if (this.searchBox != null && !hit(mx, my, this.searchX, this.searchY, this.searchW, 22)) this.searchBox.setFocused(false);
        if (this.cfKeyBox != null && !hit(mx, my, this.keyX, this.keyY, this.keyW, 22)) this.cfKeyBox.setFocused(false);
        if (e.button() != 0) return false;
        if (this.btnBack.hit(mx, my)) { onClose(); return true; }
        if (hit(mx, my, this.tabMRX, this.tabY, this.tabW, 24) && this.useCurseForge) { this.useCurseForge = false; this.rebuildWidgets(); runSearch(); return true; }
        if (hit(mx, my, this.tabCFX, this.tabY, this.tabW, 24) && !this.useCurseForge) { this.useCurseForge = true; this.rebuildWidgets(); runSearch(); return true; }
        if (this.btnVer.hit(mx, my)) { this.only262 = !this.only262; runSearch(); return true; }
        if (this.btnSearch.hit(mx, my)) { runSearch(); return true; }
        if (this.useCurseForge && this.btnSaveKey.hit(mx, my)) { LiteConfig.get().curseForgeApiKey = this.cfKeyBox != null ? this.cfKeyBox.getValue().trim() : ""; LiteConfig.save(); runSearch(); return true; }
        int rPad = this.maxScroll > 0 ? 8 : 0, cw = this.panelW - rPad;
        if (my >= this.listTop && my < this.listBot && mx >= this.panelX && mx < this.panelX + cw) {
            int idx = (int) ((my - this.listTop + this.scroll) / STEP), ly = (int) ((my - this.listTop + this.scroll) % STEP);
            if (idx >= 0 && idx < this.results.size() && ly <= ROW_H) {
                RemoteMod rm = this.results.get(idx);
                if (rm.btn != null && rm.btn.enabled && rm.btn.hit(mx, my)) { installMod(rm); return true; }
            }
        }
        return false;
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (this.maxScroll > 0.0 && my >= this.listTop && my < this.listBot) { this.scroll = Math.max(0.0, Math.min(this.maxScroll, this.scroll - sy * 24.0)); return true; }
        return super.mouseScrolled(mx, my, sx, sy);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if ((e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) && this.searchBox != null && this.searchBox.isFocused()) { runSearch(); return true; }
        return super.keyPressed(e);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { this.minecraft.gui.setScreen(this.parent); }

    private static final class RemoteMod {
        final boolean curseForge; final String id, title, author, desc, downloads, glyph;
        int state = 0; PolyUI.Btn btn;
        RemoteMod(boolean cf, String id, String t, String a, String d, String dl, String g) { this.curseForge = cf; this.id = id; this.title = t; this.author = a; this.desc = d; this.downloads = dl; this.glyph = g; }
    }
}
