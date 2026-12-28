package com.liteclient.hud;

import com.liteclient.config.PlaylistManager;
import com.liteclient.gui.PolyUI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public final class LiteMediaController {
    private record McTrack(String name, String sub, SoundEvent sound) {}

    private static final BlockingQueue<String> CMD_QUEUE = new LinkedBlockingQueue<>(16);
    private static volatile boolean started = false, osHasMedia = false, osPlaying = false;
    private static volatile String osTitle = "", osArtist = "", activeBus = "";
    private static volatile Process winProc = null;
    private static volatile int hasPlayerctl = -1; // -1 unknown, 0 no, 1 yes

    // Built-in Minecraft Soundtrack Player state (lazy init to avoid <clinit> issues)
    private static McTrack[] mcTracks = null;
    private static int mcIdx = 0;
    private static boolean mcActive = false, mcPlaying = false, localActive = false;
    private static String localTitle = "", localSub = "", activePlaylist = PlaylistManager.PL_ALL;
    private static String currentTrackKey = "";
    private static SoundInstance mcSound = null;
    private static long popupUntilMs = 0L;

    private static final String PS_SCRIPT =
            "$ErrorActionPreference='SilentlyContinue'\n" +
            "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8\n" +
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime\n" +
            "$null=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]\n" +
            "$null=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]\n" +
            "$null=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionPlaybackStatus,Windows.Media.Control,ContentType=WindowsRuntime]\n" +
            "$asTask=([System.WindowsRuntimeSystemExtensions].GetMethods()|Where-Object{$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0]\n" +
            "function Aw($op,$t){$tk=$asTask.MakeGenericMethod($t).Invoke($null,@($op));$tk.Wait(-1)|Out-Null;$tk.Result}\n" +
            "$mgr=Aw ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])\n" +
            "function Pick($m){$all=$m.GetSessions();foreach($x in $all){$pb=$x.GetPlaybackInfo();if($pb -and $pb.PlaybackStatus -eq 'Playing'){return $x}};if($all.Count -gt 0){return $all[0]};return $m.GetCurrentSession()}\n" +
            "while(($ln=[Console]::In.ReadLine()) -ne $null){\n" +
            "  $s=Pick $mgr\n" +
            "  if($ln -eq 'CMD|pp' -and $s){$null=Aw ($s.TryTogglePlayPauseAsync()) ([bool])}\n" +
            "  elseif($ln -eq 'CMD|nx' -and $s){$null=Aw ($s.TrySkipNextAsync()) ([bool])}\n" +
            "  elseif($ln -eq 'CMD|pv' -and $s){$null=Aw ($s.TrySkipPreviousAsync()) ([bool])}\n" +
            "  $s=Pick $mgr\n" +
            "  if(-not $s){[Console]::Out.WriteLine('NONE');[Console]::Out.Flush();continue}\n" +
            "  $pb=$s.GetPlaybackInfo();$st=if($pb -and $pb.PlaybackStatus -eq 'Playing'){'1'}else{'0'}\n" +
            "  $pr=Aw ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])\n" +
            "  $ti=if($pr -and $pr.Title){$pr.Title -replace '[\\r\\n\\|]',' '}else{''}\n" +
            "  $ar=if($pr -and $pr.Artist){$pr.Artist -replace '[\\r\\n\\|]',' '}else{''}\n" +
            "  if([string]::IsNullOrWhiteSpace($ti) -and [string]::IsNullOrWhiteSpace($ar)){[Console]::Out.WriteLine('NONE')}\n" +
            "  else{[Console]::Out.WriteLine(\"MEDIA|$st|$ti|$ar\")};[Console]::Out.Flush()\n" +
            "}\n";

    private LiteMediaController() {}

    private static McTrack[] tracks() {
        if (mcTracks != null) return mcTracks;
        mcTracks = new McTrack[]{
                new McTrack("Pigstep", "Lena Raine", SoundEvents.MUSIC_DISC_PIGSTEP.value()),
                new McTrack("Otherside", "Lena Raine", SoundEvents.MUSIC_DISC_OTHERSIDE.value()),
                new McTrack("Creator", "Lena Raine", SoundEvents.MUSIC_DISC_CREATOR.value()),
                new McTrack("Creator (Box)", "Lena Raine", SoundEvents.MUSIC_DISC_CREATOR_MUSIC_BOX.value()),
                new McTrack("Precipice", "Aaron Cherof", SoundEvents.MUSIC_DISC_PRECIPICE.value()),
                new McTrack("Relic", "Aaron Cherof", SoundEvents.MUSIC_DISC_RELIC.value()),
                new McTrack("Tears", "Amos Roddy", SoundEvents.MUSIC_DISC_TEARS.value()),
                new McTrack("Lava Chicken", "MC Disc", SoundEvents.MUSIC_DISC_LAVA_CHICKEN.value()),
                new McTrack("Bounce", "MC Disc", SoundEvents.MUSIC_DISC_BOUNCE.value()),
                new McTrack("Cat", "C418", SoundEvents.MUSIC_DISC_CAT.value()),
                new McTrack("Wait", "C418", SoundEvents.MUSIC_DISC_WAIT.value()),
                new McTrack("Stal", "C418", SoundEvents.MUSIC_DISC_STAL.value()),
                new McTrack("Chirp", "C418", SoundEvents.MUSIC_DISC_CHIRP.value()),
                new McTrack("Blocks", "C418", SoundEvents.MUSIC_DISC_BLOCKS.value()),
                new McTrack("Mall", "C418", SoundEvents.MUSIC_DISC_MALL.value()),
                new McTrack("Mellohi", "C418", SoundEvents.MUSIC_DISC_MELLOHI.value()),
                new McTrack("Strad", "C418", SoundEvents.MUSIC_DISC_STRAD.value()),
                new McTrack("Far", "C418", SoundEvents.MUSIC_DISC_FAR.value()),
                new McTrack("Ward", "C418", SoundEvents.MUSIC_DISC_WARD.value()),
                new McTrack("13", "C418", SoundEvents.MUSIC_DISC_13.value()),
                new McTrack("11", "C418", SoundEvents.MUSIC_DISC_11.value()),
                new McTrack("5", "Samuel Åberg", SoundEvents.MUSIC_DISC_5.value()),
                new McTrack("Overworld", "MC OST", SoundEvents.MUSIC_GAME.value()),
                new McTrack("Creative", "MC OST", SoundEvents.MUSIC_CREATIVE.value()),
                new McTrack("Menu", "MC OST", SoundEvents.MUSIC_MENU.value()),
                new McTrack("Underwater", "MC OST", SoundEvents.MUSIC_UNDER_WATER.value()),
                new McTrack("The End", "MC OST", SoundEvents.MUSIC_END.value()),
                new McTrack("Dragon Fight", "MC OST", SoundEvents.MUSIC_DRAGON.value()),
                new McTrack("Credits", "C418 • Alpha", SoundEvents.MUSIC_CREDITS.value()),
                new McTrack("Badlands", "MC Biome OST", SoundEvents.MUSIC_BIOME_BADLANDS.value()),
                new McTrack("Bamboo Jungle", "MC Biome OST", SoundEvents.MUSIC_BIOME_BAMBOO_JUNGLE.value()),
                new McTrack("Basalt Deltas", "MC Biome OST", SoundEvents.MUSIC_BIOME_BASALT_DELTAS.value()),
                new McTrack("Cherry Grove", "MC Biome OST", SoundEvents.MUSIC_BIOME_CHERRY_GROVE.value()),
                new McTrack("Crimson Forest", "MC Biome OST", SoundEvents.MUSIC_BIOME_CRIMSON_FOREST.value()),
                new McTrack("Deep Dark", "MC Biome OST", SoundEvents.MUSIC_BIOME_DEEP_DARK.value()),
                new McTrack("Desert", "MC Biome OST", SoundEvents.MUSIC_BIOME_DESERT.value()),
                new McTrack("Dripstone Caves", "MC Biome OST", SoundEvents.MUSIC_BIOME_DRIPSTONE_CAVES.value()),
                new McTrack("Flower Forest", "MC Biome OST", SoundEvents.MUSIC_BIOME_FLOWER_FOREST.value()),
                new McTrack("Forest", "MC Biome OST", SoundEvents.MUSIC_BIOME_FOREST.value()),
                new McTrack("Frozen Peaks", "MC Biome OST", SoundEvents.MUSIC_BIOME_FROZEN_PEAKS.value()),
                new McTrack("Grove", "MC Biome OST", SoundEvents.MUSIC_BIOME_GROVE.value()),
                new McTrack("Jagged Peaks", "MC Biome OST", SoundEvents.MUSIC_BIOME_JAGGED_PEAKS.value()),
                new McTrack("Jungle", "MC Biome OST", SoundEvents.MUSIC_BIOME_JUNGLE.value()),
                new McTrack("Lush Caves", "MC Biome OST", SoundEvents.MUSIC_BIOME_LUSH_CAVES.value()),
                new McTrack("Meadow", "MC Biome OST", SoundEvents.MUSIC_BIOME_MEADOW.value()),
                new McTrack("Nether Wastes", "MC Biome OST", SoundEvents.MUSIC_BIOME_NETHER_WASTES.value()),
                new McTrack("Old Growth Taiga", "MC Biome OST", SoundEvents.MUSIC_BIOME_OLD_GROWTH_TAIGA.value()),
                new McTrack("Snowy Slopes", "MC Biome OST", SoundEvents.MUSIC_BIOME_SNOWY_SLOPES.value()),
                new McTrack("Soul Sand Valley", "MC Biome OST", SoundEvents.MUSIC_BIOME_SOUL_SAND_VALLEY.value()),
                new McTrack("Sparse Jungle", "MC Biome OST", SoundEvents.MUSIC_BIOME_SPARSE_JUNGLE.value()),
                new McTrack("Stony Peaks", "MC Biome OST", SoundEvents.MUSIC_BIOME_STONY_PEAKS.value()),
                new McTrack("Sulfur Caves", "MC Biome OST", SoundEvents.MUSIC_BIOME_SULFUR_CAVES.value()),
                new McTrack("Swamp", "MC Biome OST", SoundEvents.MUSIC_BIOME_SWAMP.value()),
                new McTrack("Warped Forest", "MC Biome OST", SoundEvents.MUSIC_BIOME_WARPED_FOREST.value())
        };
        return mcTracks;
    }

    public static boolean hasMedia() { return localActive || mcActive || osHasMedia || System.currentTimeMillis() < popupUntilMs; }
    public static boolean isPlaying() { return localActive ? (LiteLocalAudio.isPlaying() && !LiteLocalAudio.isPaused()) : (mcActive ? mcPlaying : osPlaying); }
    public static String getTitle() { return localActive ? localTitle : (mcActive ? tracks()[mcIdx].name() : osTitle); }
    public static String getArtist() { return localActive ? localSub : (mcActive ? tracks()[mcIdx].sub() : osArtist); }

    public static void toggleOrStartMcMusic(Minecraft mc) {
        if (mc == null) return;
        if (!mcActive || !mcPlaying) playMcTrack(mc, mcIdx);
        else { stopMcMusic(mc); popupUntilMs = System.currentTimeMillis() + 3000L; }
    }

    public static void playMcTrack(Minecraft mc, int index) {
        if (mc == null) return;
        McTrack[] ts = tracks();
        mcIdx = Math.floorMod(index, ts.length);
        stopMcOnly(mc);
        mc.getSoundManager().stop(null, SoundSource.MUSIC);
        mcSound = SimpleSoundInstance.forMusic(ts[mcIdx].sound());
        mc.getSoundManager().play(mcSound);
        LiteLocalAudio.stop(); localActive = false; mcActive = true; mcPlaying = true; currentTrackKey = "mc:" + mcIdx;
        popupUntilMs = System.currentTimeMillis() + 4500L;
    }

    private static void stopMcOnly(Minecraft mc) {
        if (mcSound != null) { mc.getSoundManager().stop(mcSound); mcSound = null; }
    }

    public static void stopMcMusic(Minecraft mc) {
        if (mc != null) stopMcOnly(mc);
        mcPlaying = false; mcActive = false;
    }

    public static void tick(Minecraft mc) {
        if (localActive && LiteLocalAudio.consumeFinished()) { stepPlaylist(mc, 1); return; }
        if (mc == null || !mcActive || !mcPlaying || mcSound == null) return;
        if (!mc.getSoundManager().isActive(mcSound)) stepPlaylist(mc, 1);
    }


    public static int getMcTrackCount() { return tracks().length; }
    public static String getMcTrackName(int i) { return tracks()[Math.floorMod(i, tracks().length)].name(); }
    public static String getMcTrackArtist(int i) { return tracks()[Math.floorMod(i, tracks().length)].sub(); }
    public static String getCurrentKey() { return currentTrackKey; }
    public static String getActivePlaylist() { return activePlaylist; }
    public static void setActivePlaylist(String pl) { activePlaylist = pl; }

    public static List<String> getPlaylistKeys(String pl) {
        List<String> keys = new ArrayList<>();
        if (PlaylistManager.PL_ALL.equals(pl) || PlaylistManager.PL_MC.equals(pl)) {
            for (int i = 0; i < tracks().length; i++) keys.add("mc:" + i);
        }
        if (PlaylistManager.PL_ALL.equals(pl) || PlaylistManager.PL_LOCAL.equals(pl)) {
            for (Path f : PlaylistManager.getLocalFiles()) keys.add("file:" + f.getFileName().toString());
        }
        if (!PlaylistManager.isBuiltin(pl)) keys.addAll(PlaylistManager.getTrackKeys(pl));
        return keys;
    }

    public static void playKey(Minecraft mc, String key, String playlist) {
        if (key == null || key.isEmpty()) return;
        activePlaylist = playlist;
        currentTrackKey = key;
        if (key.startsWith("mc:")) {
            LiteLocalAudio.stop(); localActive = false;
            try { playMcTrack(mc, Integer.parseInt(key.substring(3))); } catch (Exception ignored) {}
        } else if (key.startsWith("file:")) {
            String fn = key.substring(5);
            Path f = PlaylistManager.resolveFile(fn);
            if (f == null) return;
            stopMcMusic(mc);
            int dot = fn.lastIndexOf('.');
            localTitle = dot > 0 ? fn.substring(0, dot) : fn;
            localSub = (dot > 0 ? fn.substring(dot + 1).toUpperCase(Locale.ROOT) : "AUDIO") + " • Local";
            localActive = true;
            LiteLocalAudio.playFile(f, PlaylistManager.getData().volume);
            popupUntilMs = System.currentTimeMillis() + 4500L;
        }
    }

    public static void stepPlaylist(Minecraft mc, int delta) {
        List<String> keys = getPlaylistKeys(activePlaylist);
        if (keys.isEmpty()) { playMcTrack(mc, mcIdx + delta); return; }
        PlaylistManager.Data d = PlaylistManager.getData();
        if (d.repeatMode == 2 && delta > 0 && !currentTrackKey.isEmpty() && keys.contains(currentTrackKey)) {
            playKey(mc, currentTrackKey, activePlaylist); return;
        }
        int cur = keys.indexOf(currentTrackKey);
        int next;
        if (d.shuffle && keys.size() > 1) {
            next = ThreadLocalRandom.current().nextInt(keys.size());
            if (next == cur) next = (next + 1) % keys.size();
        } else {
            next = cur < 0 ? 0 : Math.floorMod(cur + delta, keys.size());
            if (d.repeatMode == 0 && cur >= 0 && delta > 0 && cur + 1 >= keys.size()) { stopAll(mc); return; }
        }
        playKey(mc, keys.get(next), activePlaylist);
    }

    public static void stopAll(Minecraft mc) {
        LiteLocalAudio.stop(); localActive = false; stopMcMusic(mc); currentTrackKey = "";
    }

    public static void togglePlayPause() {
        Minecraft mc = Minecraft.getInstance();
        if (localActive) { LiteLocalAudio.togglePause(); popupUntilMs = System.currentTimeMillis() + 3000L; return; }
        if (mcActive || (!osHasMedia && mc != null)) { toggleOrStartMcMusic(mc); return; }
        ensureStarted(); CMD_QUEUE.offer("CMD|pp");
    }

    public static void nextTrack() {
        Minecraft mc = Minecraft.getInstance();
        if (localActive || mcActive || (!osHasMedia && mc != null)) { stepPlaylist(mc, 1); return; }
        ensureStarted(); CMD_QUEUE.offer("CMD|nx");
    }

    public static void prevTrack() {
        Minecraft mc = Minecraft.getInstance();
        if (localActive || mcActive || (!osHasMedia && mc != null)) { stepPlaylist(mc, -1); return; }
        ensureStarted(); CMD_QUEUE.offer("CMD|pv");
    }

    public static synchronized void ensureStarted() {
        if (started) return;
        started = true;
        boolean win = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Thread t = new Thread(win ? LiteMediaController::runWindows : LiteMediaController::runLinux, "LiteClient-MediaBridge");
        t.setDaemon(true); t.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (winProc != null) try { winProc.destroyForcibly(); } catch (Throwable ignored) {}
        }, "LiteClient-MediaCleanup"));
    }

    private static void runWindows() {
        try {
            String enc = Base64.getEncoder().encodeToString(PS_SCRIPT.getBytes(StandardCharsets.UTF_16LE));
            Process p = new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-EncodedCommand", enc).start();
            winProc = p;
            try (BufferedWriter out = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
                 BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                while (p.isAlive()) {
                    String cmd = CMD_QUEUE.poll(1200, TimeUnit.MILLISECONDS);
                    out.write(cmd != null ? cmd : "POLL"); out.newLine(); out.flush();
                    parseLine(in.readLine());
                }
            }
        } catch (Throwable ignored) { osHasMedia = false; }
    }

    private static void runLinux() {
        while (true) {
            try {
                String cmd = CMD_QUEUE.poll(1200, TimeUnit.MILLISECONDS);
                if (hasPlayerctl == -1) {
                    try { hasPlayerctl = new ProcessBuilder("which", "playerctl").start().waitFor() == 0 ? 1 : 0; }
                    catch (Throwable t) { hasPlayerctl = 0; }
                }
                if (hasPlayerctl == 1) pollPlayerctl(cmd);
                else pollGdbus(cmd);
            } catch (Throwable ignored) { osHasMedia = false; }
        }
    }

    private static void pollPlayerctl(String cmd) throws Exception {
        if (cmd != null) {
            String act = "CMD|pp".equals(cmd) ? "play-pause" : ("CMD|nx".equals(cmd) ? "next" : "previous");
            new ProcessBuilder("playerctl", "-a", act).start().waitFor(1, TimeUnit.SECONDS);
        }
        String all = execRead("playerctl", "-a", "metadata", "--format", "{{status}}|{{title}}|{{artist}}");
        if (all.isEmpty()) { osHasMedia = false; return; }
        String pick = null;
        for (String line : all.split("\n")) {
            if (line.trim().isEmpty() || line.indexOf('|') < 0) continue;
            if (pick == null) pick = line.trim();
            if (line.startsWith("Playing|")) { pick = line.trim(); break; }
        }
        if (pick == null) { osHasMedia = false; return; }
        parseLine("MEDIA|" + (pick.startsWith("Playing|") ? "1" : "0") + pick.substring(pick.indexOf('|')));
    }

    private static void pollGdbus(String cmd) throws Exception {
        if (cmd != null && !activeBus.isEmpty()) {
            String m = "CMD|pp".equals(cmd) ? "PlayPause" : ("CMD|nx".equals(cmd) ? "Next" : "Previous");
            new ProcessBuilder("gdbus", "call", "--session", "--dest", activeBus, "--object-path", "/org/mpris/MediaPlayer2", "--method", "org.mpris.MediaPlayer2.Player." + m).start().waitFor(1, TimeUnit.SECONDS);
        }
        String names = execRead("gdbus", "call", "--session", "--dest", "org.freedesktop.DBus", "--object-path", "/org/freedesktop/DBus", "--method", "org.freedesktop.DBus.ListNames");
        String bestBus = "", bestSt = "0", bestTitle = "", bestArtist = "";
        int pos = 0;
        while ((pos = names.indexOf("org.mpris.MediaPlayer2.", pos)) >= 0) {
            int end = pos;
            while (end < names.length() && names.charAt(end) != '\'' && names.charAt(end) != '"' && names.charAt(end) != ',') end++;
            String bus = names.substring(pos, end); pos = end;
            String stOut = execRead("gdbus", "call", "--session", "--dest", bus, "--object-path", "/org/mpris/MediaPlayer2", "--method", "org.freedesktop.DBus.Properties.Get", "org.mpris.MediaPlayer2.Player", "PlaybackStatus");
            String st = stOut.contains("Playing") ? "1" : "0";
            String md = execRead("gdbus", "call", "--session", "--dest", bus, "--object-path", "/org/mpris/MediaPlayer2", "--method", "org.freedesktop.DBus.Properties.Get", "org.mpris.MediaPlayer2.Player", "Metadata");
            String ti = grabGdbus(md, "'xesam:title': <");
            String ar = grabGdbus(md, "'xesam:artist': <[");
            if (ti.isEmpty() && ar.isEmpty()) continue;
            if (bestBus.isEmpty() || "1".equals(st)) {
                bestBus = bus; bestSt = st; bestTitle = ti; bestArtist = ar;
                if ("1".equals(st)) break;
            }
        }
        activeBus = bestBus;
        if (bestBus.isEmpty()) osHasMedia = false;
        else parseLine("MEDIA|" + bestSt + "|" + bestTitle + "|" + bestArtist);
    }

    private static String grabGdbus(String s, String key) {
        int i = s.indexOf(key); if (i < 0) return "";
        i += key.length(); if (i >= s.length()) return "";
        char q = s.charAt(i); if (q != '\'' && q != '"') return "";
        int e = s.indexOf(q, i + 1);
        return e > i ? s.substring(i + 1, e).replace('\n', ' ').replace('|', ' ') : "";
    }

    private static String execRead(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String l; while ((l = r.readLine()) != null) { if (sb.length() > 0) sb.append('\n'); sb.append(l); }
            }
            p.waitFor(1, TimeUnit.SECONDS);
            return sb.toString();
        } catch (Throwable ignored) { return ""; }
    }

    private static void parseLine(String line) {
        if (line == null || !line.startsWith("MEDIA|")) { osHasMedia = false; return; }
        String[] parts = line.split("\\|", 4);
        if (parts.length < 4) { osHasMedia = false; return; }
        osPlaying = "1".equals(parts[1]); osTitle = parts[2].trim(); osArtist = parts[3].trim();
        osHasMedia = !osTitle.isEmpty() || !osArtist.isEmpty();
    }

    public static LiteHudRenderer.BoxBounds renderWidget(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int alpha, boolean preview, boolean interactive, int mx, int my, float scale) {
        boolean show = preview || hasMedia();
        if (!show) return new LiteHudRenderer.BoxBounds(x, y, 0, 0);
        boolean play = preview ? true : isPlaying();
        String tStr = preview ? "Pigstep" : (getTitle().isEmpty() ? "Minecraft OST" : getTitle());
        String aStr = preview ? "Lena Raine • F10" : (getArtist().isEmpty() ? (play ? "Playing" : "Paused") : getArtist());
        int w = 176, h = 40;
        boolean scaled = Math.abs(scale - 1.0f) > 0.01f;
        if (scaled) { g.pose().pushMatrix(); g.pose().translate((float) x, (float) y); g.pose().scale(scale, scale); g.pose().translate((float) -x, (float) -y); }
        try {
            int a = Math.max(preview || interactive ? 195 : 0, Math.min(255, alpha));
            int accent = mcActive ? PolyUI.SKY : (play ? PolyUI.GREEN : PolyUI.AMBER);
            PolyUI.drawCard(g, x, y, w, h, 6, PolyUI.withAlpha(PolyUI.BG_BASE, a), interactive ? PolyUI.ACCENT : PolyUI.withAlpha(accent, 0x85), PolyUI.SHEEN, false);
            PolyUI.drawCard(g, x + 6, y + 6, 28, 28, 6, PolyUI.withAlpha(accent, 0x26), PolyUI.withAlpha(accent, 0x80), 0, false);
            drawNote(g, x + 16, y + 15, accent);
            PolyUI.drawGlowDot(g, x + 28, y + 8, accent);
            int tx = x + 40, textMax = interactive ? 74 : (w - 48);
            g.text(mc.font, mc.font.plainSubstrByWidth(tStr, textMax), tx, y + 9, PolyUI.TEXT_PRIMARY, true);
            g.text(mc.font, mc.font.plainSubstrByWidth(aStr, textMax), tx, y + 22, PolyUI.TEXT_MUTED, false);
            int bx = x + w - 58, by = y + 11;
            int lmx = scaled ? (int) (x + (mx - x) / scale) : mx, lmy = scaled ? (int) (y + (my - y) / scale) : my;
            drawCtrl(g, bx, by, 16, 18, 0, false, interactive && hit(lmx, lmy, bx, by, 16, 18), interactive);
            drawCtrl(g, bx + 18, by, 18, 18, play ? 2 : 1, true, interactive && hit(lmx, lmy, bx + 18, by, 18, 18), interactive);
            drawCtrl(g, bx + 38, by, 16, 18, 3, false, interactive && hit(lmx, lmy, bx + 38, by, 16, 18), interactive);
        } finally { if (scaled) g.pose().popMatrix(); }
        return new LiteHudRenderer.BoxBounds(x, y, w, h);
    }

    public static boolean handleWidgetClick(double mx, double my, int x, int y, float scale) {
        if (!hasMedia()) return false;
        float sc = scale <= 0.1f ? 1.0f : scale;
        double lx = x + (mx - x) / sc, ly = y + (my - y) / sc;
        int bx = x + 176 - 58, by = y + 11;
        if (hit(lx, ly, bx, by, 16, 18)) { prevTrack(); return true; }
        if (hit(lx, ly, bx + 18, by, 18, 18)) { togglePlayPause(); return true; }
        if (hit(lx, ly, bx + 38, by, 16, 18)) { nextTrack(); return true; }
        return false;
    }

    private static void drawCtrl(GuiGraphicsExtractor g, int x, int y, int w, int h, int kind, boolean main, boolean hov, boolean active) {
        PolyUI.drawCard(g, x, y, w, h, 4, hov ? PolyUI.ACCENT : (main ? PolyUI.ACCENT_SOFT : PolyUI.withAlpha(PolyUI.CARD_BG, active ? 0xEE : 0x88)), hov ? PolyUI.ACCENT_HOVER : (main ? PolyUI.withAlpha(PolyUI.ACCENT, 0x80) : PolyUI.withAlpha(PolyUI.BORDER_HOVER, active ? 0xC0 : 0x55)), 0, false);
        int col = hov || active ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, cx = x + w / 2, cy = y + h / 2;
        if (kind == 0) { g.fill(cx - 4, cy - 3, cx - 3, cy + 4, col); drawTriLeft(g, cx, cy, col); }
        else if (kind == 1) drawTriRight(g, cx - 1, cy, col);
        else if (kind == 2) { g.fill(cx - 3, cy - 3, cx - 1, cy + 4, col); g.fill(cx + 1, cy - 3, cx + 3, cy + 4, col); }
        else { drawTriRight(g, cx - 3, cy, col); g.fill(cx + 3, cy - 3, cx + 4, cy + 4, col); }
    }
    private static void drawTriRight(GuiGraphicsExtractor g, int x, int y, int c) { g.fill(x - 1, y - 3, x, y + 4, c); g.fill(x, y - 2, x + 1, y + 3, c); g.fill(x + 1, y - 1, x + 2, y + 2, c); g.fill(x + 2, y, x + 3, y + 1, c); }
    private static void drawTriLeft(GuiGraphicsExtractor g, int x, int y, int c) { g.fill(x + 2, y - 3, x + 3, y + 4, c); g.fill(x + 1, y - 2, x + 2, y + 3, c); g.fill(x, y - 1, x + 1, y + 2, c); g.fill(x - 1, y, x, y + 1, c); }
    private static void drawNote(GuiGraphicsExtractor g, int x, int y, int c) { g.fill(x + 3, y, x + 8, y + 2, c); g.fill(x + 3, y + 2, x + 4, y + 8, c); g.fill(x + 7, y + 2, x + 8, y + 7, c); PolyUI.roundedFill(g, x, y + 6, 4, 3, 1, c); PolyUI.roundedFill(g, x + 5, y + 5, 3, 3, 1, c); }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
}
