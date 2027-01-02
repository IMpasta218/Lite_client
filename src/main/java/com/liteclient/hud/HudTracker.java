package com.liteclient.hud;

import com.liteclient.config.LiteConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class HudTracker {
    private static final int CAP = 128;
    private static final long[] LEFT_CLICKS = new long[CAP];
    private static final long[] RIGHT_CLICKS = new long[CAP];
    private static int lHead = 0, lCount = 0, rHead = 0, rCount = 0;

    private static final long START_MS = System.currentTimeMillis();
    private static int combo = 0, lastTargetId = -1, lastHurtTime = 0;
    private static long lastHitMs = 0L, lastTimeSyncMs = 0L, lastServerTick = 0L;
    private static double lastReach = 0.0, currentTps = 20.0;

    private static boolean zoomHeld = false, freelookActive = false;
    private static float activeZoomMult = -1.0f;
    private static float flYaw = 0.0f, flPitch = 0.0f;
    private static float currentZoomMult = 1.0f;
    private static long lastZoomNs = System.nanoTime();

    private HudTracker() {}

    public static synchronized void recordLeftClick() {
        LEFT_CLICKS[(lHead + lCount) % CAP] = System.currentTimeMillis();
        if (lCount < CAP) lCount++; else lHead = (lHead + 1) % CAP;
    }

    public static synchronized void recordRightClick() {
        RIGHT_CLICKS[(rHead + rCount) % CAP] = System.currentTimeMillis();
        if (rCount < CAP) rCount++; else rHead = (rHead + 1) % CAP;
    }

    public static synchronized int getLeftCps() {
        long cutoff = System.currentTimeMillis() - 1000L;
        while (lCount > 0 && LEFT_CLICKS[lHead] < cutoff) { lHead = (lHead + 1) % CAP; lCount--; }
        return lCount;
    }

    public static synchronized int getRightCps() {
        long cutoff = System.currentTimeMillis() - 1000L;
        while (rCount > 0 && RIGHT_CLICKS[rHead] < cutoff) { rHead = (rHead + 1) % CAP; rCount--; }
        return rCount;
    }


    public static void setFreelookHeld(Minecraft mc, boolean held) {
        if (held && !freelookActive && mc.player != null) {
            flYaw = mc.player.getYRot();
            flPitch = mc.player.getXRot();
        }
        freelookActive = held && mc.player != null;
    }
    public static boolean isFreelookActive() { return freelookActive; }
    public static float getFreelookYaw() { return flYaw; }
    public static float getFreelookPitch() { return flPitch; }
    public static void addFreelookDelta(float dyaw, float dpitch) {
        flYaw += dyaw;
        flPitch = Math.max(-90.0f, Math.min(90.0f, flPitch + dpitch));
    }

    public static void setZoomHeld(boolean held) {
        if (held && !zoomHeld) activeZoomMult = LiteConfig.get().zoomFovMultiplier;
        else if (!held) activeZoomMult = -1.0f;
        zoomHeld = held;
    }

    public static boolean handleZoomScroll(double yOffset) {
        LiteConfig cfg = LiteConfig.get();
        if (!cfg.zoomEnabled || !zoomHeld) return false;
        if (activeZoomMult <= 0.0f) activeZoomMult = cfg.zoomFovMultiplier;
        if (yOffset != 0.0) {
            float factor = yOffset > 0.0 ? 0.82f : 1.22f;
            activeZoomMult = Math.max(0.03f, Math.min(0.85f, activeZoomMult * factor));
        }
        return true;
    }

    public static boolean isZoomHeld() { return zoomHeld; }
    public static float getCurrentZoomMult() { return currentZoomMult; }

    public static float getZoomMultiplier() {
        LiteConfig cfg = LiteConfig.get();
        if (!cfg.zoomEnabled) { currentZoomMult = 1.0f; return 1.0f; }
        long now = System.nanoTime();
        float dt = lastZoomNs == 0L ? 0.016f : Math.min(0.05f, Math.max(0.0005f, (now - lastZoomNs) * 1e-9f));
        lastZoomNs = now;
        float zoomTgt = activeZoomMult > 0.0f ? activeZoomMult : cfg.zoomFovMultiplier;
        float target = zoomHeld ? zoomTgt : 1.0f;
        float k = 1.0f - (float) Math.exp(-dt * 16.0);
        currentZoomMult += (target - currentZoomMult) * k;
        if (!zoomHeld && Math.abs(currentZoomMult - 1.0f) < 0.002f) currentZoomMult = 1.0f;
        return currentZoomMult;
    }

    public static void recordAttack(Player player, Entity target) {
        long now = System.currentTimeMillis();
        Vec3 eye = player.getEyePosition();
        AABB box = target.getBoundingBox();
        double cx = Math.max(box.minX, Math.min(eye.x, box.maxX));
        double cy = Math.max(box.minY, Math.min(eye.y, box.maxY));
        double cz = Math.max(box.minZ, Math.min(eye.z, box.maxZ));
        lastReach = eye.distanceTo(new Vec3(cx, cy, cz));
        if (target.getId() == lastTargetId && (now - lastHitMs) <= 4000L) combo++;
        else { combo = 1; lastTargetId = target.getId(); }
        lastHitMs = now;
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null) { combo = 0; lastTargetId = -1; lastHurtTime = 0; return; }
        if (LiteConfig.get().toggleSprint && mc.gui.screen() == null) mc.options.keySprint.setDown(true);
        int hurt = mc.player.hurtTime;
        if (hurt > lastHurtTime) combo = 0;
        lastHurtTime = hurt;
        if (combo > 0 && (System.currentTimeMillis() - lastHitMs) > 4000L) combo = 0;
    }

    public static int getCombo() { return combo; }
    public static double getLastReach() { return (System.currentTimeMillis() - lastHitMs) <= 5000L ? lastReach : 0.0; }

    public static void recordServerTime(long gameTime) {
        long now = System.currentTimeMillis();
        if (lastTimeSyncMs > 0L && gameTime > lastServerTick) {
            long dtMs = now - lastTimeSyncMs, dtTicks = gameTime - lastServerTick;
            if (dtMs >= 200L && dtTicks <= 200L) {
                currentTps = Math.max(0.0, Math.min(20.0, (dtTicks * 1000.0) / dtMs));
                lastTimeSyncMs = now; lastServerTick = gameTime;
            }
        } else { lastTimeSyncMs = now; lastServerTick = gameTime; }
    }

    public static double getTps() { return currentTps; }
    public static long getPlaytimeSeconds() { return (System.currentTimeMillis() - START_MS) / 1000L; }
}
