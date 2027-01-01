package com.liteclient.gui;

import com.liteclient.config.LiteConfig;
import com.liteclient.hud.LiteMediaController;
import com.liteclient.mixin.PlayerSkinWidgetAccessor;
import com.liteclient.skin.ElyBySkinManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.entity.player.PlayerModelPart;

public final class LiteTitleExtras {
    private static final int EQ_BARS = 9;
    private static final String[] W_LBL = {"H", "J", "C", "S", "A"};

    private float time = 0.0f, skinZoom = 1.0f, targetZoom = 1.0f;
    private float rippleLife = 0.0f, wardAlpha = 0.0f;
    private boolean dragRotate = false;
    private final float[] eqH = new float[EQ_BARS];
    private int resumeX, resumeY, resumeW, resumeH = 32;
    private boolean resumeVisible = false;
    private int wardX, wardY, wardW = 92, wardH = 17;
    private float resumeHover = 0.0f;

    public void setDraggingSkin(boolean d) { this.dragRotate = d; }
    public void pulseRipple() { this.rippleLife = 1.0f; }
    public void adjustZoom(double scrollY) { this.targetZoom = Math.max(0.75f, Math.min(1.55f, this.targetZoom + (scrollY > 0 ? 0.1f : -0.1f))); }

    public void updateAndRenderSkin(
            GuiGraphicsExtractor g, Font font, Minecraft mc, PlayerSkinWidget widget,
            int cardX, int cardY, int cardW, int cardH, int widgetW, int widgetH,
            int mx, int my, float dt
    ) {
        this.time += dt;
        this.skinZoom += (this.targetZoom - this.skinZoom) * Math.min(1.0f, dt * 10.0f);
        boolean playing = LiteMediaController.isPlaying();
        float bob = playing ? (float) Math.abs(Math.sin(this.time * 6.08f)) * -3.5f : (float) Math.sin(this.time * 1.9f) * 1.4f;
        int cx = cardX + cardW / 2, baseY = cardY + 10;
        int pivotY = baseY + widgetH / 2;

        // 1. Cursor tracking (smoothly yields while user drags to rotate 360)
        if (!this.dragRotate && widget != null) {
            PlayerSkinWidgetAccessor acc = (PlayerSkinWidgetAccessor) widget;
            float nx = Math.max(-1f, Math.min(1f, (mx - cx) / 140.0f));
            float ny = Math.max(-1f, Math.min(1f, (my - pivotY) / 110.0f));
            float tgtY = 20.0f + nx * 34.0f + (playing ? (float) Math.sin(this.time * 3.04f) * 6.0f : 0.0f);
            float tgtX = -4.0f - ny * 14.0f;
            float k = Math.min(1.0f, dt * 6.5f);
            acc.liteclient$setRotY(acc.liteclient$getRotY() + (tgtY - acc.liteclient$getRotY()) * k);
            acc.liteclient$setRotX(acc.liteclient$getRotX() + (tgtX - acc.liteclient$getRotX()) * k);
        }

        // 2. Theme-colored expanding click ripple
        if (this.rippleLife > 0.0f) {
            this.rippleLife = Math.max(0.0f, this.rippleLife - dt * 1.8f);
            float p = 1.0f - this.rippleLife;
            int rx = (int) (18 + p * 46), ry = (int) (24 + p * 40);
            int a = Math.round(this.rippleLife * this.rippleLife * 190.0f);
            PolyUI.roundedOutline(g, cx - rx, pivotY - ry, rx * 2, ry * 2, 10, PolyUI.withAlpha(PolyUI.ACCENT_HOVER, a));
        }

        // 3. Soft shadow + zoomable/bobbing 3D skin
        int shadowY = cardY + cardH - 30;
        int sw = Math.round(24 * this.skinZoom);
        PolyUI.roundedFill(g, cx - sw, shadowY, sw * 2, 8, 4, 0x3A000000);
        PolyUI.roundedFill(g, cx - (sw * 2 / 3), shadowY + 2, (sw * 4) / 3, 4, 2, 0x4A000000);

        if (widget != null) {
            widget.setPosition(cx - widgetW / 2, baseY + Math.round(bob));
            boolean doScale = Math.abs(this.skinZoom - 1.0f) > 0.01f;
            if (doScale) { g.pose().pushMatrix(); g.pose().translate((float) cx, (float) pivotY); g.pose().scale(this.skinZoom, this.skinZoom); g.pose().translate((float) -cx, (float) -pivotY); }
            try { widget.extractRenderState(g, mx, my, dt); }
            finally { if (doScale) g.pose().popMatrix(); }
        }

        // 4. Name pill + mini live equalizer bars when music is playing
        String nameDraw = font.plainSubstrByWidth(mc.getUser().getName(), Math.max(40, cardW - 10));
        int pillW = font.width(nameDraw) + 12, pillY = cardY + cardH - 22;
        PolyUI.drawPill(g, font, cx - pillW / 2, pillY, 16, nameDraw, PolyUI.TEXT_PRIMARY, PolyUI.withAlpha(PolyUI.BG_BASE, 0xC8), PolyUI.withAlpha(playing ? PolyUI.GREEN : PolyUI.ACCENT, 0x80));

        float eqTotal = 0.0f;
        for (int i = 0; i < EQ_BARS; i++) {
            float tgt = playing ? (0.25f + 0.75f * (float) Math.abs(Math.sin(this.time * (5.2f + i * 0.85f) + i * 1.1f))) : 0.0f;
            this.eqH[i] += (tgt - this.eqH[i]) * Math.min(1.0f, dt * 12.0f);
            eqTotal += this.eqH[i];
        }
        if (eqTotal > 0.12f) {
            int eqW = EQ_BARS * 4 - 1, ex0 = cx - eqW / 2, eyBase = pillY - 3;
            for (int i = 0; i < EQ_BARS; i++) {
                int bh = Math.max(1, Math.round(this.eqH[i] * 8.0f));
                g.fill(ex0 + i * 4, eyBase - bh, ex0 + i * 4 + 3, eyBase, PolyUI.lerpColor(PolyUI.ACCENT, PolyUI.ACCENT_HOVER, this.eqH[i]));
            }
        }

        // 5. Quick Wardrobe strip (fades in on hover over skin/pill/strip)
        this.wardX = cx - this.wardW / 2;
        this.wardY = pillY + 18;
        boolean hovZone = hit(mx, my, cardX - 6, cardY, cardW + 12, cardH + 22);
        this.wardAlpha += ((hovZone ? 1.0f : 0.0f) - this.wardAlpha) * Math.min(1.0f, dt * 12.0f);
        if (this.wardAlpha > 0.06f) {
            int a = Math.round(this.wardAlpha * 235.0f);
            boolean hat = mc.options.isModelPartEnabled(PlayerModelPart.HAT);
            boolean jac = mc.options.isModelPartEnabled(PlayerModelPart.JACKET);
            boolean cap = mc.options.isModelPartEnabled(PlayerModelPart.CAPE);
            PolyUI.drawCard(g, this.wardX, this.wardY, this.wardW, this.wardH, 5, PolyUI.withAlpha(PolyUI.SURFACE, a), PolyUI.withAlpha(PolyUI.BORDER_HOVER, a), 0, false);
            for (int i = 0; i < 5; i++) {
                int bx = this.wardX + 3 + i * 17, by = this.wardY + 2;
                boolean on = (i == 0 && hat) || (i == 1 && jac) || (i == 2 && cap);
                boolean bh = hovZone && hit(mx, my, bx, by, 16, 13);
                int c = on ? PolyUI.GREEN : (i == 3 ? PolyUI.SKY : (i == 4 ? PolyUI.AMBER : PolyUI.TEXT_DIM));
                if (on || bh) PolyUI.roundedFill(g, bx, by, 16, 13, 3, PolyUI.withAlpha(c, bh ? 0x55 : 0x26));
                g.centeredText(font, W_LBL[i], bx + 8, by + 3, PolyUI.withAlpha(on || bh ? PolyUI.TEXT_PRIMARY : c, a));
            }
        }
    }

    public void renderResumeCard(GuiGraphicsExtractor g, Font font, int x, int y, int w, int limitBottom, int mx, int my, float dt) {
        LiteConfig cfg = LiteConfig.get();
        this.resumeVisible = cfg.lastPlayedType != 0 && cfg.lastPlayedTarget != null && !cfg.lastPlayedTarget.isEmpty() && (y + this.resumeH <= limitBottom);
        if (!this.resumeVisible) return;
        this.resumeX = x; this.resumeY = y; this.resumeW = w;
        boolean hov = hit(mx, my, x, y, w, this.resumeH);
        this.resumeHover += ((hov ? 1.0f : 0.0f) - this.resumeHover) * Math.min(1.0f, dt * 14.0f);
        int acc = cfg.lastPlayedType == 1 ? PolyUI.GREEN : PolyUI.SKY;
        PolyUI.drawCard(g, x, y, w, this.resumeH, 8, PolyUI.lerpColor(PolyUI.SURFACE, PolyUI.CARD_HOVER, this.resumeHover), PolyUI.lerpColor(PolyUI.BORDER, acc, this.resumeHover), PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, x + 10, y + 13, acc);
        String tag = cfg.lastPlayedType == 1 ? "WORLD" : "SERVER";
        int pw = font.width("Resume") + 12;
        PolyUI.drawPill(g, font, x + w - pw - 8, y + 8, 16, "Resume", hov ? PolyUI.TEXT_PRIMARY : acc, PolyUI.withAlpha(acc, hov ? 0x55 : 0x22), PolyUI.withAlpha(acc, 0x80));
        int maxT = Math.max(40, w - pw - 36);
        g.text(font, "JUMP BACK IN • " + tag, x + 20, y + 6, PolyUI.TEXT_DIM, false);
        String rName = (cfg.lastPlayedName == null || cfg.lastPlayedName.isEmpty()) ? cfg.lastPlayedTarget : cfg.lastPlayedName;
        g.text(font, font.plainSubstrByWidth(rName, maxT), x + 20, y + 17, PolyUI.TEXT_PRIMARY, true);
    }

    public boolean handleClick(Screen screen, Minecraft mc, double mx, double my, int cardX, int cardY, int cardW, int cardH) {
        return handleClick(screen, mc, mx, my, cardX, cardY, cardW, cardH, true);
    }

    public boolean handleClick(Screen screen, Minecraft mc, double mx, double my, int cardX, int cardY, int cardW, int cardH, boolean showSkin) {
        if (this.resumeVisible && hit(mx, my, this.resumeX, this.resumeY, this.resumeW, this.resumeH)) {
            LiteConfig cfg = LiteConfig.get();
            if (cfg.lastPlayedType == 1) {
                mc.createWorldOpenFlows().openWorld(cfg.lastPlayedTarget, () -> mc.gui.setScreen(screen));
            } else if (cfg.lastPlayedType == 2) {
                String rName = (cfg.lastPlayedName == null || cfg.lastPlayedName.isEmpty()) ? cfg.lastPlayedTarget : cfg.lastPlayedName;
                try { ConnectScreen.startConnecting(screen, mc, ServerAddress.parseString(cfg.lastPlayedTarget), new ServerData(rName, cfg.lastPlayedTarget, ServerData.Type.OTHER), false, null); }
                catch (Exception ignored) {}
            }
            return true;
        }
        if (!showSkin) return false;
        if (this.wardAlpha > 0.2f && hit(mx, my, this.wardX + 3, this.wardY + 2, 5 * 17, 13)) {
            int i = (int) ((mx - (this.wardX + 3)) / 17);
            if (i == 0) { mc.options.setModelPart(PlayerModelPart.HAT, !mc.options.isModelPartEnabled(PlayerModelPart.HAT)); mc.options.save(); }
            else if (i == 1) { mc.options.setModelPart(PlayerModelPart.JACKET, !mc.options.isModelPartEnabled(PlayerModelPart.JACKET)); mc.options.save(); }
            else if (i == 2) { mc.options.setModelPart(PlayerModelPart.CAPE, !mc.options.isModelPartEnabled(PlayerModelPart.CAPE)); mc.options.save(); }
            else if (i == 3) { ElyBySkinManager.clearCache(); ElyBySkinManager.prefetch(mc.getUser().getName()); }
            else if (i == 4) { mc.gui.setScreen(new AccountSwitcherScreen(screen)); }
            return true;
        }
        if (hit(mx, my, cardX, cardY, cardW, cardH - 22)) {
            pulseRipple();
            this.dragRotate = true;
            return false; // let PlayerSkinWidget also receive drag
        }
        return false;
    }

    public boolean handleScroll(double mx, double my, double sy, int cardX, int cardY, int cardW, int cardH) {
        if (hit(mx, my, cardX - 6, cardY - 6, cardW + 12, cardH + 12)) { adjustZoom(sy); return true; }
        return false;
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
}
