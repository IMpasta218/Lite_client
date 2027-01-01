package com.liteclient.hud;

import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryUtil;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

public final class LiteLocalAudio {
    private static volatile boolean playing = false, paused = false, finished = false;
    private static volatile float volume = 0.70f;
    private static volatile int playToken = 0;
    private static volatile Process ffmpegProc = null;
    private static volatile long playedBytes = 0L, totalBytes = 0L;
    private static volatile int bytesPerSec = 176400;
    private static Thread worker = null;

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(LiteLocalAudio::stop, "LiteClient-AudioStop"));
    }

    private LiteLocalAudio() {}

    public static boolean isPlaying() { return playing; }
    public static boolean isPaused() { return paused; }
    public static boolean consumeFinished() { if (!finished) return false; finished = false; return true; }
    public static void setVolume(float v) { volume = Math.max(0.0f, Math.min(1.0f, v)); }
    public static float getProgress() { return totalBytes > 0 ? Math.min(1.0f, (float) playedBytes / totalBytes) : 0.0f; }

    public static synchronized void togglePause() {
        if (!playing) return;
        paused = !paused;
    }

    public static synchronized void stop() {
        playToken++;
        playing = false; paused = false; finished = false;
        playedBytes = 0L; totalBytes = 0L;
        Process fp = ffmpegProc;
        ffmpegProc = null;
        if (fp != null) try { fp.destroyForcibly(); } catch (Throwable ignored) {}
        if (worker != null) worker.interrupt();
        worker = null;
    }

    public static synchronized void playFile(Path file, float vol) {
        stop();
        volume = Math.max(0.0f, Math.min(1.0f, vol));
        final int token = ++playToken;
        playing = true; paused = false; finished = false;
        String lower = file.getFileName().toString().toLowerCase(Locale.ROOT);
        worker = new Thread(() -> {
            try {
                if (lower.endsWith(".ogg")) playOgg(file, token);
                else if (lower.endsWith(".wav") || lower.endsWith(".aiff") || lower.endsWith(".au")) playJavaAudio(file, token);
                else playFfmpeg(file, token);
                if (playToken == token) { playing = false; paused = false; finished = true; }
            } catch (Throwable t) {
                if (playToken == token) { playing = false; paused = false; finished = false; }
                System.err.println("[LiteClient] Audio playback failed for " + file.getFileName() + ": " + t);
            }
        }, "LiteClient-LocalAudio");
        worker.setDaemon(true);
        worker.start();
    }

    private static void playJavaAudio(Path file, int token) throws Exception {
        try (AudioInputStream raw = AudioSystem.getAudioInputStream(file.toFile())) {
            AudioFormat base = raw.getFormat();
            AudioFormat pcm = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, base.getSampleRate(), 16, base.getChannels(), base.getChannels() * 2, base.getSampleRate(), false);
            try (AudioInputStream in = AudioSystem.getAudioInputStream(pcm, raw);
                 SourceDataLine line = AudioSystem.getSourceDataLine(pcm)) {
                line.open(pcm); line.start();
                bytesPerSec = Math.max(1, (int) (pcm.getSampleRate() * pcm.getFrameSize()));
                totalBytes = raw.getFrameLength() > 0 ? raw.getFrameLength() * pcm.getFrameSize() : 0L;
                byte[] buf = new byte[4096]; int n;
                while (playToken == token && (n = in.read(buf)) >= 0) {
                    waitIfPaused(token); if (playToken != token) break;
                    scalePcm16(buf, n, volume);
                    line.write(buf, 0, n);
                    playedBytes += n;
                }
                if (playToken == token) line.drain();
            }
        }
    }

    private static void playOgg(Path file, int token) throws Exception {
        IntBuffer chBuf = BufferUtils.createIntBuffer(1);
        IntBuffer srBuf = BufferUtils.createIntBuffer(1);
        ShortBuffer pcm = STBVorbis.stb_vorbis_decode_filename(file.toAbsolutePath().toString(), chBuf, srBuf);
        if (pcm == null) { playFfmpeg(file, token); return; }
        int ch = Math.max(1, chBuf.get(0)), sr = Math.max(8000, srBuf.get(0));
        try {
            AudioFormat fmt = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sr, 16, ch, ch * 2, sr, false);
            try (SourceDataLine line = AudioSystem.getSourceDataLine(fmt)) {
                line.open(fmt); line.start();
                bytesPerSec = sr * ch * 2;
                int totalSamples = pcm.remaining();
                totalBytes = (long) totalSamples * 2L;
                byte[] buf = new byte[4096];
                int idx = 0;
                while (playToken == token && idx < totalSamples) {
                    waitIfPaused(token); if (playToken != token) break;
                    int samples = Math.min(buf.length / 2, totalSamples - idx);
                    float v = volume;
                    for (int i = 0; i < samples; i++) {
                        int s = Math.max(-32768, Math.min(32767, Math.round(pcm.get(idx + i) * v)));
                        buf[i * 2] = (byte) (s & 0xFF);
                        buf[i * 2 + 1] = (byte) ((s >>> 8) & 0xFF);
                    }
                    line.write(buf, 0, samples * 2);
                    idx += samples;
                    playedBytes = (long) idx * 2L;
                }
                if (playToken == token) line.drain();
            }
        } finally {
            MemoryUtil.memFree(pcm);
        }
    }

    private static void playFfmpeg(Path file, int token) throws Exception {
        Process p = new ProcessBuilder("ffmpeg", "-v", "error", "-i", file.toAbsolutePath().toString(),
                "-f", "s16le", "-ac", "2", "-ar", "44100", "pipe:1").start();
        ffmpegProc = p;
        AudioFormat fmt = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, 44100f, 16, 2, 4, 44100f, false);
        try (SourceDataLine line = AudioSystem.getSourceDataLine(fmt);
             var in = p.getInputStream()) {
            line.open(fmt); line.start();
            bytesPerSec = 176400; totalBytes = 0L;
            byte[] buf = new byte[4096]; int n;
            while (playToken == token && (n = in.read(buf)) >= 0) {
                waitIfPaused(token); if (playToken != token) break;
                scalePcm16(buf, n & ~1, volume);
                line.write(buf, 0, n & ~1);
                playedBytes += n;
            }
            if (playToken == token) line.drain();
        } finally {
            try { p.destroyForcibly(); } catch (Throwable ignored) {}
            if (ffmpegProc == p) ffmpegProc = null;
        }
    }

    private static void waitIfPaused(int token) throws InterruptedException {
        while (paused && playToken == token) Thread.sleep(40L);
    }

    private static void scalePcm16(byte[] buf, int len, float v) {
        if (Math.abs(v - 1.0f) < 0.01f) return;
        for (int i = 0; i + 1 < len; i += 2) {
            short raw = (short) ((buf[i] & 0xFF) | (buf[i + 1] << 8));
            int s = Math.max(-32768, Math.min(32767, Math.round(raw * v)));
            buf[i] = (byte) (s & 0xFF);
            buf[i + 1] = (byte) ((s >>> 8) & 0xFF);
        }
    }

    public static Path extractAudioFromMp4(Path mp4, Path outDir) {
        if (mp4 == null || !Files.isRegularFile(mp4)) return null;
        try {
            Files.createDirectories(outDir);
            String fn = mp4.getFileName().toString();
            int dot = fn.lastIndexOf('.');
            String base = (dot > 0 ? fn.substring(0, dot) : fn).trim();
            if (base.isEmpty()) base = "track";
            for (int pass = 0; pass < 2; pass++) {
                String ext = pass == 0 ? ".ogg" : ".wav";
                Path dst = outDir.resolve(base + ext);
                for (int i = 1; Files.exists(dst); i++) dst = outDir.resolve(base + "_" + i + ext);
                Path tmp = outDir.resolve("." + base + "_" + System.nanoTime() + ".tmp" + ext);
                try {
                    ProcessBuilder pb = pass == 0
                            ? new ProcessBuilder("ffmpeg", "-v", "error", "-y", "-i", mp4.toAbsolutePath().toString(), "-vn", "-c:a", "libvorbis", "-q:a", "5", tmp.toAbsolutePath().toString())
                            : new ProcessBuilder("ffmpeg", "-v", "error", "-y", "-i", mp4.toAbsolutePath().toString(), "-vn", "-c:a", "pcm_s16le", "-ar", "44100", "-ac", "2", tmp.toAbsolutePath().toString());
                    int code = pb.start().waitFor();
                    if (code == 0 && Files.isRegularFile(tmp) && Files.size(tmp) > 0L) {
                        Files.move(tmp, dst, StandardCopyOption.REPLACE_EXISTING);
                        try { Files.deleteIfExists(mp4); } catch (Throwable ignored) {}
                        return dst;
                    }
                } catch (Throwable ignored) {
                } finally {
                    try { Files.deleteIfExists(tmp); } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }
}