package com.liteclient.gui;

import com.liteclient.config.PlaylistManager;
import com.liteclient.hud.LiteLocalAudio;
import com.liteclient.hud.LiteMediaController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class LiteMusicTab {
    private static final int ROW_H = 23, GAP = 4, STEP = ROW_H + GAP;
    private static final String[] REPEAT_TXT = {"Rpt: Off", "Rpt: All", "Rpt: One"};
    private static final Set<String> AUDIO_EXT = Set.of(".wav", ".aiff", ".au", ".ogg", ".mp3", ".flac", ".m4a", ".opus", ".aac", ".wma", ".mp4");

    private String playlist = PlaylistManager.PL_ALL, search = "", newListDraft = "", status = "";
    private int page = 0;
    private boolean draggingVol = false, showPlaylists = false;
    private volatile boolean pickingFile = false;
    private final List<TrackRow> filtered = new ArrayList<>();
    private final List<TrackRow> visible = new ArrayList<>();
    private final List<String> allPlaylists = new ArrayList<>();

    private int x, y, w, bottom, npY, plY, srcY, volX, volW, volY, listTop;
    public EditBox searchBox, newListBox;

    private final PolyUI.Btn btnPrev = new PolyUI.Btn("|<", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnPP = new PolyUI.Btn("", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnNext = new PolyUI.Btn(">|", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnShuf = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnRpt = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnAllView = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnPlCycle = new PolyUI.Btn("", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnAddFile = new PolyUI.Btn("", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnPlDel = new PolyUI.Btn("Del", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnRefresh = new PolyUI.Btn("↻", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnPlAdd = new PolyUI.Btn("+ List", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnPagePrev = new PolyUI.Btn("< Prev", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnPageNext = new PolyUI.Btn("Next >", PolyUI.Btn.GHOST);

    private record TrackRow(String key, String title, String sub, String hay, boolean isLocal) {}

    public void init(OneMenuScreen screen, Font font, int cx, int cy, int cw, int contentBottom) {
        PlaylistManager.getData();
        this.x = cx; this.y = cy; this.w = cw; this.bottom = contentBottom;
        this.npY = cy; this.plY = cy + 46; this.srcY = this.plY + 24; this.listTop = this.srcY + 24;

        int bx = cx + cw - 98;
        setRect(this.btnPrev, bx, this.npY + 6, 22, 18);
        setRect(this.btnPP, bx + 25, this.npY + 6, 44, 18);
        setRect(this.btnNext, bx + 72, this.npY + 6, 22, 18);

        int third = 58;
        setRect(this.btnShuf, cx + 6, this.npY + 26, third, 14);
        setRect(this.btnRpt, cx + 6 + third + 4, this.npY + 26, third, 14);
        this.volX = cx + 6 + (third + 4) * 2 + 4; this.volY = this.npY + 28;
        this.volW = Math.max(40, cx + cw - 8 - this.volX);

        // Playlist / View / Add File toolbar
        int allW = 64, addFW = 64, delW = 30, refW = 22, gap = 3;
        int cycW = Math.max(60, cw - allW - addFW - delW - refW - gap * 4);
        setRect(this.btnAllView, cx, this.plY, allW, 20);
        setRect(this.btnPlCycle, cx + allW + gap, this.plY, cycW, 20);
        setRect(this.btnAddFile, this.btnPlCycle.x + cycW + gap, this.plY, addFW, 20);
        setRect(this.btnPlDel, this.btnAddFile.x + addFW + gap, this.plY, delW, 20);
        setRect(this.btnRefresh, this.btnPlDel.x + delW + gap, this.plY, refW, 20);

        int addW = 48, nlW = Math.min(114, cw / 3), sW = Math.max(60, cw - nlW - addW - 10);
        this.searchBox = makeBox(font, cx + 18, this.srcY + 6, sW - 22, 32, "Search tracks...", this.search);
        this.searchBox.setResponder(v -> { this.search = v == null ? "" : v; this.page = 0; rebuildList(); });
        screen.addInput(this.searchBox);
        this.newListBox = makeBox(font, cx + sW + 10, this.srcY + 6, nlW - 10, 24, "New playlist", this.newListDraft);
        this.newListBox.setResponder(v -> this.newListDraft = v == null ? "" : v);
        screen.addInput(this.newListBox);
        setRect(this.btnPlAdd, cx + cw - addW, this.srcY, addW, 20);

        int fy = contentBottom - 20;
        setRect(this.btnPagePrev, cx, fy, 62, 20); setRect(this.btnPageNext, cx + cw - 62, fy, 62, 20);
        rebuildList();
    }

    private EditBox makeBox(Font f, int x, int y, int w, int max, String hint, String val) {
        EditBox b = new EditBox(f, x, y, Math.max(20, w), 12, Component.literal(hint));
        b.setBordered(false); b.setMaxLength(max); b.setTextColor(PolyUI.TEXT_PRIMARY);
        b.setHint(Component.literal(hint)); b.setValue(val == null ? "" : val); return b;
    }

    private void rebuildList() {
        this.allPlaylists.clear();
        this.allPlaylists.addAll(PlaylistManager.getAllPlaylistNames());
        this.filtered.clear();
        String q = this.search.trim().toLowerCase(Locale.ROOT);
        for (String key : LiteMediaController.getPlaylistKeys(this.playlist)) {
            TrackRow r = resolveRow(key);
            if (r != null && (q.isEmpty() || r.hay().contains(q))) this.filtered.add(r);
        }
        int per = perPage();
        int totalItems = this.showPlaylists ? this.allPlaylists.size() : this.filtered.size();
        int pages = Math.max(1, (int) Math.ceil(totalItems / (double) per));
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        this.visible.clear();
        if (!this.showPlaylists) {
            int s = this.page * per, e = Math.min(this.filtered.size(), s + per);
            for (int i = s; i < e; i++) this.visible.add(this.filtered.get(i));
        }
        this.btnPagePrev.enabled = pages > 1 && this.page > 0;
        this.btnPageNext.enabled = pages > 1 && this.page < pages - 1;
        this.btnPlDel.enabled = !PlaylistManager.isBuiltin(this.playlist);
    }

    private void openFilePicker(Minecraft mc) {
        if (this.pickingFile) return;
        this.pickingFile = true; this.status = "Opening file picker...";
        final String targetPl = this.playlist;
        CompletableFuture.runAsync(() -> {
            List<Path> picked = new ArrayList<>();
            boolean openedFallback = false;
            try {
                String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
                if (os.contains("win")) {
                    String ps = "Add-Type -AssemblyName System.Windows.Forms; $d=New-Object System.Windows.Forms.OpenFileDialog; $d.Multiselect=$true; $d.Title='Select Audio Files'; $d.Filter='Audio|*.wav;*.ogg;*.mp3;*.flac;*.m4a;*.opus;*.aiff;*.au;*.mp4|MP4 Video|*.mp4|All|*.*'; if($d.ShowDialog() -eq 'OK'){$d.FileNames}";
                    readPaths(picked, "powershell.exe", "-NoProfile", "-STA", "-Command", ps);
                } else if (os.contains("mac")) {
                    readPaths(picked, "osascript", "-e", "set fs to choose file with prompt \"Select Audio Files\" with multiple selections allowed", "-e", "set out to \"\"", "-e", "repeat with f in fs", "-e", "set out to out & POSIX path of f & linefeed", "-e", "end repeat", "-e", "out");
                } else {
                    if (cmdExists("zenity")) {
                        readPaths(picked, "zenity", "--file-selection", "--multiple", "--separator=\n", "--title=Select Audio Files", "--file-filter=Audio files | *.wav *.ogg *.mp3 *.flac *.m4a *.opus *.aiff *.au *.mp4");
                    } else if (cmdExists("kdialog")) {
                        readPaths(picked, "kdialog", "--getopenfilename", "--multiple", "--separate-output", System.getProperty("user.home"), "*.wav *.ogg *.mp3 *.flac *.m4a *.opus *.aiff *.au *.mp4");
                    } else {
                        Files.createDirectories(PlaylistManager.MUSIC_DIR);
                        new ProcessBuilder("xdg-open", PlaylistManager.MUSIC_DIR.toAbsolutePath().toString()).start();
                        openedFallback = true;
                    }
                }
                int added = 0;
                if (!picked.isEmpty()) {
                    Files.createDirectories(PlaylistManager.MUSIC_DIR);
                    for (Path src : picked) {
                        if (!Files.isRegularFile(src)) continue;
                        String fn = src.getFileName().toString(), low = fn.toLowerCase(Locale.ROOT);
                        int dot = low.lastIndexOf('.');
                        if (dot < 0 || !AUDIO_EXT.contains(low.substring(dot))) continue;
                        if (low.endsWith(".mp4")) {
                            mc.execute(() -> this.status = "Extracting audio from " + fn + "...");
                            Path extracted = LiteLocalAudio.extractAudioFromMp4(src, PlaylistManager.MUSIC_DIR);
                            if (extracted != null) {
                                if (!PlaylistManager.isBuiltin(targetPl)) PlaylistManager.addTrackToPlaylist(targetPl, "file:" + extracted.getFileName().toString());
                                added++;
                            } else {
                                mc.execute(() -> this.status = "FFmpeg failed/missing — kept " + fn);
                            }
                        } else {
                            Path dst = PlaylistManager.MUSIC_DIR.resolve(fn);
                            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
                            if (!PlaylistManager.isBuiltin(targetPl)) PlaylistManager.addTrackToPlaylist(targetPl, "file:" + fn);
                            added++;
                        }
                    }
                }
                final int cnt = added; final boolean fb = openedFallback;
                mc.execute(() -> {
                    this.pickingFile = false;
                    if (cnt > 0) { PlaylistManager.scanLocalFiles(); this.showPlaylists = false; rebuildList(); this.status = "Added " + cnt + " soundtrack(s)!"; }
                    else if (fb) this.status = "Opened music folder — drop files there & hit ↻";
                    else this.status = "No audio files added";
                });
            } catch (Throwable t) {
                mc.execute(() -> { this.pickingFile = false; this.status = "Picker failed — drop files in config/liteclient_music/"; });
            }
        });
    }

    private static boolean cmdExists(String cmd) {
        try { return new ProcessBuilder("which", cmd).start().waitFor() == 0; } catch (Throwable t) { return false; }
    }
    private static void readPaths(List<Path> out, String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).start();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String l; while ((l = r.readLine()) != null) { l = l.trim(); if (!l.isEmpty()) out.add(Path.of(l)); }
        }
        p.waitFor();
    }

    private static TrackRow resolveRow(String key) {
        if (key.startsWith("mc:")) {
            try { int i = Integer.parseInt(key.substring(3)); String t = LiteMediaController.getMcTrackName(i), a = LiteMediaController.getMcTrackArtist(i); return new TrackRow(key, t, a, (t + " " + a + " mc").toLowerCase(Locale.ROOT), false); }
            catch (Exception e) { return null; }
        }
        if (key.startsWith("file:")) {
            String fn = key.substring(5); if (PlaylistManager.resolveFile(fn) == null) return null;
            int dot = fn.lastIndexOf('.'); String t = dot > 0 ? fn.substring(0, dot) : fn;
            String ext = dot > 0 ? fn.substring(dot + 1).toUpperCase(Locale.ROOT) : "AUDIO";
            return new TrackRow(key, t, ext + " • Local", (t + " " + ext + " local").toLowerCase(Locale.ROOT), true);
        }
        return null;
    }

    private int perPage() { return Math.max(2, (this.bottom - 24 - this.listTop) / STEP); }

    public void render(GuiGraphicsExtractor g, Font f, int mx, int my, float dt) {
        PlaylistManager.Data d = PlaylistManager.getData();
        boolean playing = LiteMediaController.isPlaying();
        PolyUI.drawCard(g, this.x, this.npY, this.w, 42, 6, PolyUI.CARD_BG, playing ? PolyUI.GREEN : PolyUI.BORDER, PolyUI.SHEEN, false);
        String nowT = LiteMediaController.hasMedia() ? LiteMediaController.getTitle() : "Nothing playing";
        String nowS = LiteMediaController.hasMedia() ? LiteMediaController.getArtist() : "Click + Add File or pick a track below";
        PolyUI.drawGlowDot(g, this.x + 8, this.npY + 10, playing ? PolyUI.GREEN : PolyUI.TEXT_DIM);
        g.text(f, f.plainSubstrByWidth(nowT + (nowS.isEmpty() ? "" : " — " + nowS), Math.max(40, this.btnPrev.x - this.x - 24)), this.x + 18, this.npY + 9, PolyUI.TEXT_PRIMARY, true);
        this.btnPrev.draw(g, f, mx, my, true, dt);
        this.btnPP.draw(g, f, mx, my, true, dt);
        g.centeredText(f, playing ? "Pause" : "Play", this.btnPP.x + this.btnPP.w / 2, this.btnPP.y + 5, PolyUI.isLightColor(PolyUI.ACCENT) ? 0xFF0A0D14 : PolyUI.TEXT_PRIMARY);
        this.btnNext.draw(g, f, mx, my, true, dt);

        this.btnShuf.draw(g, f, mx, my, true, dt);
        g.centeredText(f, d.shuffle ? "Shuf: ON" : "Shuf: OFF", this.btnShuf.x + this.btnShuf.w / 2, this.btnShuf.y + 3, d.shuffle ? PolyUI.GREEN : PolyUI.TEXT_MUTED);
        this.btnRpt.draw(g, f, mx, my, true, dt);
        g.centeredText(f, REPEAT_TXT[d.repeatMode], this.btnRpt.x + this.btnRpt.w / 2, this.btnRpt.y + 3, d.repeatMode > 0 ? PolyUI.SKY : PolyUI.TEXT_MUTED);
        PolyUI.roundedFill(g, this.volX, this.volY + 3, this.volW, 4, 2, PolyUI.INPUT_BG);
        int vw = Math.max(3, Math.round(this.volW * d.volume));
        PolyUI.roundedFill(g, this.volX, this.volY + 3, vw, 4, 2, PolyUI.ACCENT);
        PolyUI.roundedFill(g, Math.max(this.volX, Math.min(this.volX + this.volW - 6, this.volX + vw - 3)), this.volY + 1, 6, 8, 3, PolyUI.TEXT_PRIMARY);

        // Toolbar
        this.btnAllView.draw(g, f, mx, my, true, dt);
        g.centeredText(f, this.showPlaylists ? "Songs" : "Playlists", this.btnAllView.x + this.btnAllView.w / 2, this.btnAllView.y + 6, this.showPlaylists ? PolyUI.GREEN : PolyUI.SKY);
        this.btnPlCycle.draw(g, f, mx, my, true, dt);
        g.centeredText(f, f.plainSubstrByWidth(this.playlist + " (" + this.filtered.size() + ")", this.btnPlCycle.w - 8), this.btnPlCycle.x + this.btnPlCycle.w / 2, this.btnPlCycle.y + 6, PolyUI.AMBER);
        this.btnAddFile.enabled = !this.pickingFile;
        this.btnAddFile.draw(g, f, mx, my, true, dt);
        g.centeredText(f, this.pickingFile ? "Picking..." : "+ Add File", this.btnAddFile.x + this.btnAddFile.w / 2, this.btnAddFile.y + 6, PolyUI.isLightColor(PolyUI.ACCENT) ? 0xFF0A0D14 : PolyUI.TEXT_PRIMARY);
        this.btnPlDel.draw(g, f, mx, my, true, dt);
        this.btnRefresh.draw(g, f, mx, my, true, dt);

        int nlW = this.newListBox != null ? this.newListBox.getWidth() + 10 : 80, sW = Math.max(60, this.w - nlW - 58);
        PolyUI.drawCard(g, this.x, this.srcY, sW, 20, 5, PolyUI.INPUT_BG, this.searchBox != null && this.searchBox.isFocused() ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        PolyUI.drawSearchIcon(g, this.x + 6, this.srcY + 6, PolyUI.TEXT_DIM);
        PolyUI.drawCard(g, this.x + sW + 5, this.srcY, nlW, 20, 5, PolyUI.INPUT_BG, this.newListBox != null && this.newListBox.isFocused() ? PolyUI.GREEN : PolyUI.BORDER, 0, false);
        this.btnPlAdd.draw(g, f, mx, my, true, dt);

        int per = perPage();
        if (this.showPlaylists) {
            int s = this.page * per, e = Math.min(this.allPlaylists.size(), s + per);
            for (int i = s; i < e; i++) {
                String pn = this.allPlaylists.get(i); int ry = this.listTop + (i - s) * STEP;
                boolean act = pn.equals(this.playlist), built = PlaylistManager.isBuiltin(pn), hov = hit(mx, my, this.x, ry, this.w, ROW_H);
                int cnt = LiteMediaController.getPlaylistKeys(pn).size();
                PolyUI.drawCard(g, this.x, ry, this.w, ROW_H, 5, act ? PolyUI.CARD_SELECTED : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), act ? PolyUI.AMBER : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), 0, false);
                PolyUI.drawGlowDot(g, this.x + 7, ry + 9, built ? PolyUI.SKY : PolyUI.AMBER);
                g.text(f, f.plainSubstrByWidth(pn + (built ? " (Built-in)" : " (Custom)"), this.w - 76), this.x + 17, ry + 7, act ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, act);
                PolyUI.drawPill(g, f, this.x + this.w - f.width(cnt + " songs") - 16, ry + 4, 15, cnt + " songs", PolyUI.SKY, PolyUI.withAlpha(PolyUI.SKY, 0x20), PolyUI.withAlpha(PolyUI.SKY, 0x60));
            }
        } else {
            String curKey = LiteMediaController.getCurrentKey();
            boolean inCustom = !PlaylistManager.isBuiltin(this.playlist), hasCustom = !d.lastCustomPlaylist.isEmpty();
            for (int i = 0; i < this.visible.size(); i++) {
                TrackRow r = this.visible.get(i); int ry = this.listTop + i * STEP;
                boolean act = r.key().equals(curKey), hov = hit(mx, my, this.x, ry, this.w, ROW_H);
                PolyUI.drawCard(g, this.x, ry, this.w, ROW_H, 5, act ? PolyUI.CARD_SELECTED : (hov ? PolyUI.CARD_HOVER : PolyUI.CARD_BG), act ? PolyUI.GREEN : (hov ? PolyUI.BORDER_HOVER : PolyUI.BORDER), 0, false);
                PolyUI.drawGlowDot(g, this.x + 7, ry + 9, act ? PolyUI.GREEN : (r.isLocal() ? PolyUI.SKY : PolyUI.TEXT_DIM));
                int actBtnX = this.x + this.w - 22;
                if (inCustom || hasCustom) {
                    PolyUI.drawCard(g, actBtnX, ry + 3, 18, 17, 4, PolyUI.INPUT_BG, inCustom ? PolyUI.DANGER_BORDER : PolyUI.BORDER_HOVER, 0, false);
                    g.centeredText(f, inCustom ? "×" : "+", actBtnX + 9, ry + 7, inCustom ? PolyUI.DANGER : PolyUI.GREEN);
                }
                g.text(f, f.plainSubstrByWidth(r.title() + " • " + r.sub(), Math.max(40, (inCustom || hasCustom ? actBtnX : this.x + this.w - 6) - (this.x + 22))), this.x + 17, ry + 7, act ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, act);
            }
            if (this.visible.isEmpty()) g.centeredText(f, "No tracks — click + Add File or switch playlist", this.x + this.w / 2, this.listTop + 26, PolyUI.TEXT_DIM);
        }

        int totalItems = this.showPlaylists ? this.allPlaylists.size() : this.filtered.size();
        int pages = Math.max(1, (int) Math.ceil(totalItems / (double) per));
        String foot = !this.status.isEmpty() ? this.status : ((this.showPlaylists ? "Playlists • " : "Page ") + (this.page + 1) + " / " + pages);
        if (pages > 1) { this.btnPagePrev.draw(g, f, mx, my, true, dt); this.btnPageNext.draw(g, f, mx, my, true, dt); }
        g.centeredText(f, f.plainSubstrByWidth(foot, this.w - 134), this.x + this.w / 2, this.bottom - 14, PolyUI.TEXT_MUTED);
    }

    public boolean mouseClicked(Minecraft mc, double mx, double my) {
        PlaylistManager.Data d = PlaylistManager.getData();
        if (this.searchBox != null && !hit(mx, my, this.searchBox.getX() - 18, this.srcY, this.searchBox.getWidth() + 22, 20)) this.searchBox.setFocused(false);
        if (this.newListBox != null && !hit(mx, my, this.newListBox.getX() - 5, this.srcY, this.newListBox.getWidth() + 10, 20)) this.newListBox.setFocused(false);
        if (this.btnPrev.hit(mx, my)) { LiteMediaController.prevTrack(); return true; }
        if (this.btnPP.hit(mx, my)) { LiteMediaController.togglePlayPause(); return true; }
        if (this.btnNext.hit(mx, my)) { LiteMediaController.nextTrack(); return true; }
        if (this.btnShuf.hit(mx, my)) { d.shuffle = !d.shuffle; PlaylistManager.save(); return true; }
        if (this.btnRpt.hit(mx, my)) { d.repeatMode = (d.repeatMode + 1) % 3; PlaylistManager.save(); return true; }
        if (hit(mx, my, this.volX, this.volY, this.volW, 10)) { this.draggingVol = true; setVol(mx); return true; }
        if (this.btnAllView.hit(mx, my) || this.btnPlCycle.hit(mx, my)) { this.showPlaylists = !this.showPlaylists; this.page = 0; rebuildList(); return true; }
        if (this.btnAddFile.enabled && this.btnAddFile.hit(mx, my)) { openFilePicker(mc); return true; }
        if (this.btnPlDel.enabled && this.btnPlDel.hit(mx, my)) { PlaylistManager.deletePlaylist(this.playlist); this.playlist = PlaylistManager.PL_ALL; this.page = 0; this.status = "Playlist deleted"; rebuildList(); return true; }
        if (this.btnRefresh.hit(mx, my)) {
            this.status = "Scanning & converting any MP4s...";
            CompletableFuture.runAsync(() -> {
                int conv = PlaylistManager.extractPendingMp4s();
                PlaylistManager.scanLocalFiles();
                mc.execute(() -> { rebuildList(); this.status = (conv > 0 ? "Converted " + conv + " MP4(s) • " : "") + PlaylistManager.getLocalFiles().size() + " local tracks"; });
            });
            return true;
        }
        if (this.btnPlAdd.hit(mx, my)) {
            String n = this.newListBox != null ? this.newListBox.getValue() : this.newListDraft;
            if (PlaylistManager.createPlaylist(n)) { this.playlist = d.lastCustomPlaylist; this.newListDraft = ""; if (this.newListBox != null) this.newListBox.setValue(""); this.showPlaylists = false; this.status = "Created " + this.playlist; rebuildList(); }
            else this.status = "Enter unique name";
            return true;
        }
        if (this.btnPagePrev.enabled && this.btnPagePrev.hit(mx, my)) { this.page--; rebuildList(); return true; }
        if (this.btnPageNext.enabled && this.btnPageNext.hit(mx, my)) { this.page++; rebuildList(); return true; }

        if (this.showPlaylists) {
            int per = perPage(), s = this.page * per, e = Math.min(this.allPlaylists.size(), s + per);
            for (int i = s; i < e; i++) {
                if (hit(mx, my, this.x, this.listTop + (i - s) * STEP, this.w, ROW_H)) {
                    this.playlist = this.allPlaylists.get(i);
                    if (!PlaylistManager.isBuiltin(this.playlist)) { d.lastCustomPlaylist = this.playlist; PlaylistManager.save(); }
                    this.showPlaylists = false; this.page = 0; rebuildList(); return true;
                }
            }
            return false;
        }

        boolean inCustom = !PlaylistManager.isBuiltin(this.playlist), hasCustom = !d.lastCustomPlaylist.isEmpty();
        for (int i = 0; i < this.visible.size(); i++) {
            int ry = this.listTop + i * STEP;
            if (hit(mx, my, this.x, ry, this.w, ROW_H)) {
                TrackRow r = this.visible.get(i);
                if ((inCustom || hasCustom) && mx >= this.x + this.w - 22) {
                    if (inCustom) { PlaylistManager.removeTrackFromPlaylist(this.playlist, r.key()); rebuildList(); this.status = "Removed"; }
                    else { PlaylistManager.addTrackToPlaylist(d.lastCustomPlaylist, r.key()); this.status = "Added to " + d.lastCustomPlaylist; }
                    return true;
                }
                LiteMediaController.playKey(mc, r.key(), this.playlist); return true;
            }
        }
        return false;
    }

    public boolean mouseDragged(double mx) { if (!this.draggingVol) return false; setVol(mx); return true; }
    public boolean mouseReleased() { if (!this.draggingVol) return false; this.draggingVol = false; PlaylistManager.save(); return true; }
    private void setVol(double mx) { float v = (float) Math.max(0.0, Math.min(1.0, (mx - this.volX) / Math.max(1.0, this.volW))); PlaylistManager.getData().volume = v; LiteLocalAudio.setVolume(v); }
    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) { b.x = x; b.y = y; b.w = w; b.h = h; }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
}
