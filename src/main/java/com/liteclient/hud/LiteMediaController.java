package com.liteclient.hud;

import com.liteclient.gui.PolyUI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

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
    private static final BlockingQueue<String> CMD_QUEUE = new LinkedBlockingQueue<>(16);
    private static volatile boolean started = false, hasMedia = false, playing = false;
    private static volatile String title = "", artist = "";
    private static volatile Process winProc = null;

    private static final String PS_SCRIPT =
            "$ErrorActionPreference='SilentlyContinue'\n" +
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime\n" +
            "$null=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]\n" +
            "$asTask=([System.WindowsRuntimeSystemExtensions].GetMethods()|Where-Object{$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0]\n" +
            "function Aw($op,$t){$tk=$asTask.MakeGenericMethod($t).Invoke($null,@($op));$tk.Wait(-1)|Out-Null;$tk.Result}\n" +
            "$mgr=Aw ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])\n" +
            "while(($ln=[Console]::In.ReadLine()) -ne $null){\n" +
            "  $s=$mgr.GetCurrentSession()\n" +
            "  if($ln -eq 'CMD|pp' -and $s){$null=Aw ($s.TryTogglePlayPauseAsync()) ([bool])}\n" +
            "  elseif($ln -eq 'CMD|nx' -and $s){$null=Aw ($s.TrySkipNextAsync()) ([bool])}\n" +
            "  elseif($ln -eq 'CMD|pv' -and $s){$null=Aw ($s.TrySkipPreviousAsync()) ([bool])}\n" +
            "  $s=$mgr.GetCurrentSession()\n" +
            "  if(-not $s){[Console]::Out.WriteLine('NONE');[Console]::Out.Flush();continue}\n" +
            "  $pb=$s.GetPlaybackInfo()\n" +
            "  $st=if($pb -and $pb.PlaybackStatus -eq 'Playing'){'1'}else{'0'}\n" +
            "  $pr=Aw ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])\n" +
            "  $ti=if($pr -and $pr.Title){$pr.Title -replace '[\\r\\n\\|]',' '}else{''}\n" +
            "  $ar=if($pr -and $pr.Artist){$pr.Artist -replace '[\\r\\n\\|]',' '}else{''}\n" +
            "  if([string]::IsNullOrWhiteSpace($ti) -and [string]::IsNullOrWhiteSpace($ar)){[Console]::Out.WriteLine('NONE')}\n" +
            "  else{[Console]::Out.WriteLine(\"MEDIA|$st|$ti|$ar\")}\n" +
            "  [Console]::Out.Flush()\n" +
            "}\n";

    private LiteMediaController() {}

    public static boolean hasMedia() { return hasMedia; }
    public static boolean isPlaying() { return playing; }
    public static String getTitle() { return title; }
    public static String getArtist() { return artist; }
    public static void togglePlayPause() { ensureStarted(); CMD_QUEUE.offer("CMD|pp"); }
    public static void nextTrack() { ensureStarted(); CMD_QUEUE.offer("CMD|nx"); }
    public static void prevTrack() { ensureStarted(); CMD_QUEUE.offer("CMD|pv"); }

    public static synchronized void ensureStarted() {
        if (started) return;
        started = true;
        boolean win = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Thread t = new Thread(win ? LiteMediaController::runWindows : LiteMediaController::runLinux, "LiteClient-MediaBridge");
        t.setDaemon(true);
        t.start();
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
                    out.write(cmd != null ? cmd : "POLL");
                    out.newLine();
                    out.flush();
                    parseLine(in.readLine());
                }
            }
        } catch (Throwable ignored) { hasMedia = false; }
    }

    private static void runLinux() {
        while (true) {
            try {
                String cmd = CMD_QUEUE.poll(1200, TimeUnit.MILLISECONDS);
                if (cmd != null) {
                    String act = "CMD|pp".equals(cmd) ? "play-pause" : ("CMD|nx".equals(cmd) ? "next" : "previous");
                    new ProcessBuilder("playerctl", act).start().waitFor(1, TimeUnit.SECONDS);
                }
                Process p = new ProcessBuilder("playerctl", "metadata", "--format", "{{status}}|{{title}}|{{artist}}").start();
                try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line = in.readLine();
                    if (line == null || line.isEmpty()) hasMedia = false;
                    else parseLine("MEDIA|" + (line.startsWith("Playing") ? "1" : "0") + line.substring(line.indexOf('|')));
                }
            } catch (Throwable ignored) { hasMedia = false; }
        }
    }

    private static void parseLine(String line) {
        if (line == null || !line.startsWith("MEDIA|")) { hasMedia = false; return; }
        String[] parts = line.split("\\|", 4);
        if (parts.length < 4) { hasMedia = false; return; }
        playing = "1".equals(parts[1]);
        title = parts[2].trim();
        artist = parts[3].trim();
        hasMedia = !title.isEmpty() || !artist.isEmpty();
    }

    public static LiteHudRenderer.BoxBounds renderWidget(
            GuiGraphicsExtractor g, Minecraft mc, int x, int y, int alpha,
            boolean preview, boolean interactive, int mx, int my, float scale
    ) {
        boolean show = preview || hasMedia;
        if (!show) return new LiteHudRenderer.BoxBounds(x, y, 0, 0);

        String tStr = hasMedia ? title : "Midnight City";
        String aStr = hasMedia ? (artist.isEmpty() ? (playing ? "Playing" : "Paused") : artist) : "M83 • Preview";
        boolean play = hasMedia ? playing : true;
        int w = 176, h = 40;
        boolean scaled = Math.abs(scale - 1.0f) > 0.01f;
        if (scaled) {
            g.pose().pushMatrix();
            g.pose().translate((float) x, (float) y);
            g.pose().scale(scale, scale);
            g.pose().translate((float) -x, (float) -y);
        }
        try {
            int a = Math.max(preview || interactive ? 195 : 0, Math.min(255, alpha));
            int accent = play ? PolyUI.GREEN : PolyUI.AMBER;
            int bd = interactive ? PolyUI.ACCENT : PolyUI.withAlpha(accent, 0x85);
            PolyUI.drawCard(g, x, y, w, h, 6, PolyUI.withAlpha(PolyUI.BG_BASE, a), bd, PolyUI.SHEEN, false);

            // Music emblem badge
            PolyUI.drawCard(g, x + 6, y + 6, 28, 28, 6, PolyUI.withAlpha(accent, 0x26), PolyUI.withAlpha(accent, 0x80), 0, false);
            drawNote(g, x + 16, y + 15, accent);
            PolyUI.drawGlowDot(g, x + 28, y + 8, accent);

            // Title & artist
            int tx = x + 40, textMax = interactive ? 76 : (w - 48);
            g.text(mc.font, mc.font.plainSubstrByWidth(tStr, textMax), tx, y + 9, PolyUI.TEXT_PRIMARY, true);
            g.text(mc.font, mc.font.plainSubstrByWidth(aStr, textMax), tx, y + 22, PolyUI.TEXT_MUTED, false);

            // Controls (highlighted & clickable when chat is open!)
            int bx = x + w - 58, by = y + 11;
            int lmx = scaled ? (int) (x + (mx - x) / scale) : mx;
            int lmy = scaled ? (int) (y + (my - y) / scale) : my;
            drawCtrl(g, bx, by, 16, 18, 0, false, interactive && hit(lmx, lmy, bx, by, 16, 18), interactive);
            drawCtrl(g, bx + 18, by, 18, 18, play ? 2 : 1, true, interactive && hit(lmx, lmy, bx + 18, by, 18, 18), interactive);
            drawCtrl(g, bx + 38, by, 16, 18, 3, false, interactive && hit(lmx, lmy, bx + 38, by, 16, 18), interactive);
        } finally {
            if (scaled) g.pose().popMatrix();
        }
        return new LiteHudRenderer.BoxBounds(x, y, w, h);
    }

    public static boolean handleWidgetClick(double mx, double my, int x, int y, float scale) {
        if (!hasMedia) return false;
        float sc = scale <= 0.1f ? 1.0f : scale;
        double lx = x + (mx - x) / sc, ly = y + (my - y) / sc;
        int bx = x + 176 - 58, by = y + 11;
        if (hit(lx, ly, bx, by, 16, 18)) { prevTrack(); return true; }
        if (hit(lx, ly, bx + 18, by, 18, 18)) { togglePlayPause(); return true; }
        if (hit(lx, ly, bx + 38, by, 16, 18)) { nextTrack(); return true; }
        return false;
    }

    private static void drawCtrl(GuiGraphicsExtractor g, int x, int y, int w, int h, int kind, boolean main, boolean hov, boolean active) {
        int bg = hov ? PolyUI.ACCENT : (main ? PolyUI.ACCENT_SOFT : PolyUI.withAlpha(PolyUI.CARD_BG, active ? 0xEE : 0x88));
        int bd = hov ? PolyUI.ACCENT_HOVER : (main ? PolyUI.withAlpha(PolyUI.ACCENT, 0x80) : PolyUI.withAlpha(PolyUI.BORDER_HOVER, active ? 0xC0 : 0x55));
        PolyUI.drawCard(g, x, y, w, h, 4, bg, bd, 0, false);
        int col = hov ? PolyUI.TEXT_PRIMARY : (active ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
        int cx = x + w / 2, cy = y + h / 2;
        if (kind == 0) { g.fill(cx - 4, cy - 3, cx - 3, cy + 4, col); drawTriLeft(g, cx, cy, col); }
        else if (kind == 1) { drawTriRight(g, cx - 1, cy, col); }
        else if (kind == 2) { g.fill(cx - 3, cy - 3, cx - 1, cy + 4, col); g.fill(cx + 1, cy - 3, cx + 3, cy + 4, col); }
        else { drawTriRight(g, cx - 3, cy, col); g.fill(cx + 3, cy - 3, cx + 4, cy + 4, col); }
    }

    private static void drawTriRight(GuiGraphicsExtractor g, int x, int y, int c) { g.fill(x - 1, y - 3, x, y + 4, c); g.fill(x, y - 2, x + 1, y + 3, c); g.fill(x + 1, y - 1, x + 2, y + 2, c); g.fill(x + 2, y, x + 3, y + 1, c); }
    private static void drawTriLeft(GuiGraphicsExtractor g, int x, int y, int c) { g.fill(x + 2, y - 3, x + 3, y + 4, c); g.fill(x + 1, y - 2, x + 2, y + 3, c); g.fill(x, y - 1, x + 1, y + 2, c); g.fill(x - 1, y, x, y + 1, c); }
    private static void drawNote(GuiGraphicsExtractor g, int x, int y, int c) { g.fill(x + 3, y, x + 8, y + 2, c); g.fill(x + 3, y + 2, x + 4, y + 8, c); g.fill(x + 7, y + 2, x + 8, y + 7, c); PolyUI.roundedFill(g, x, y + 6, 4, 3, 1, c); PolyUI.roundedFill(g, x + 5, y + 5, 3, 3, 1, c); }
    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
}
