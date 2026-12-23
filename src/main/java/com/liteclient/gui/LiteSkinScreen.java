package com.liteclient.gui;

import com.liteclient.auth.AccountManager;
import com.liteclient.config.LiteConfig;
import com.liteclient.skin.ElyBySkinManager;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerSkin;
import org.lwjgl.glfw.GLFW;

import java.util.function.Supplier;

public class LiteSkinScreen extends Screen {
    private static final int HEADER_H = 38, DOCK_H = 38;
    private static final PlayerModelPart[] PARTS = {
            PlayerModelPart.CAPE, PlayerModelPart.HAT, PlayerModelPart.JACKET,
            PlayerModelPart.LEFT_SLEEVE, PlayerModelPart.RIGHT_SLEEVE,
            PlayerModelPart.LEFT_PANTS_LEG, PlayerModelPart.RIGHT_PANTS_LEG
    };

    private final Screen parent;
    private final Options options;
    private final float[] knob = new float[PARTS.length];
    private final float[] hov = new float[PARTS.length];
    private float handHov = 0.0f;
    private long lastFrameNs = 0L;
    private boolean showPreview;

    private int panelX, panelW, headerY, bodyY, bodyH, dockY, dockW, dockX;
    private int leftX, leftW, prevX, prevW, rowX, rowW, rowStartY, rowH = 24, rowGap = 4;
    private int handY;
    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnDone = new PolyUI.Btn("Done", PolyUI.Btn.PRIMARY);

    public LiteSkinScreen(Screen parent, Options options) {
        super(Component.literal("Skin & Cape"));
        this.parent = parent; this.options = options;
        for (int i = 0; i < PARTS.length; i++) this.knob[i] = options.isModelPartEnabled(PARTS[i]) ? 1.0f : 0.0f;
    }

    @Override
    protected void init() {
        LiteConfig cfg = LiteConfig.get();
        int padX = Math.max(12, Math.min(34, this.width / 22));
        this.panelW = Math.min(500, this.width - padX * 2);
        this.panelX = (this.width - this.panelW) / 2;
        this.headerY = 10; this.bodyY = this.headerY + HEADER_H + 8;
        this.dockY = this.height - DOCK_H - 10;
        this.bodyH = Math.max(160, this.dockY - 8 - this.bodyY);
        this.dockW = Math.min(this.panelW, 180); this.dockX = (this.width - this.dockW) / 2;

        this.btnDone.x = this.panelX + this.panelW - 64; this.btnDone.y = this.headerY + 8; this.btnDone.w = 54; this.btnDone.h = 22;
        this.btnVanilla.x = this.btnDone.x - 62; this.btnVanilla.y = this.headerY + 8; this.btnVanilla.w = 56; this.btnVanilla.h = 22;

        this.showPreview = !cfg.lowSpecMode && this.panelW >= 360;
        if (this.showPreview) {
            this.prevW = 136; this.prevX = this.panelX + this.panelW - this.prevW;
            this.leftX = this.panelX; this.leftW = this.panelW - this.prevW - 10;
            String curName = this.minecraft.getUser().getName();
            Supplier<PlayerSkin> official = this.minecraft.getSkinManager().createLookup(new GameProfile(AccountManager.getCurrentUuid(), curName), false);
            int wh = Math.max(96, Math.min(146, this.bodyH - 46)), ww = (int) (wh * 0.62f);
            PlayerSkinWidget w = new PlayerSkinWidget(ww, wh, this.minecraft.getEntityModels(), () -> {
                if (cfg.elyBySkinsEnabled && (AccountManager.isCurrentElyBy() || cfg.elyBySkinsForAll)) {
                    PlayerSkin ely = ElyBySkinManager.getOrFetch(curName);
                    if (ely != null) return ely;
                }
                if (!AccountManager.isCurrentOffline() && !AccountManager.isCurrentElyBy()) return official.get();
                return DefaultPlayerSkin.get(AccountManager.getCurrentUuid());
            });
            w.setPosition(this.prevX + (this.prevW - ww) / 2, this.bodyY + Math.max(10, (this.bodyH - 26 - wh) / 2));
            this.addRenderableWidget(w);
        } else {
            this.leftX = this.panelX; this.leftW = this.panelW;
        }
        this.rowX = this.leftX + 10; this.rowW = this.leftW - 20; this.rowStartY = this.bodyY + 10;
        this.handY = this.rowStartY + PARTS.length * (this.rowH + this.rowGap) + 4;
    }

    private static String partLabel(PlayerModelPart p) {
        return switch (p) {
            case CAPE -> "Cape"; case HAT -> "Hat / Head Layer"; case JACKET -> "Jacket";
            case LEFT_SLEEVE -> "Left Sleeve"; case RIGHT_SLEEVE -> "Right Sleeve";
            case LEFT_PANTS_LEG -> "Left Pants Leg"; case RIGHT_PANTS_LEG -> "Right Pants Leg";
        };
    }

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
        PolyUI.drawGlowDot(g, this.panelX + 12, this.headerY + 16, PolyUI.VIOLET);
        g.text(this.font, "Skin & Cape", this.panelX + 22, this.headerY + 15, PolyUI.TEXT_PRIMARY, true);
        this.btnVanilla.draw(g, this.font, mx, my, true, dt);
        this.btnDone.draw(g, this.font, mx, my, true, dt);

        PolyUI.drawCard(g, this.leftX, this.bodyY, this.leftW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        float sp = Math.min(1.0f, dt * 15.0f);
        for (int i = 0; i < PARTS.length; i++) {
            int ry = this.rowStartY + i * (this.rowH + this.rowGap);
            boolean on = this.options.isModelPartEnabled(PARTS[i]);
            boolean h = hit(mx, my, this.rowX, ry, this.rowW, this.rowH);
            this.knob[i] += ((on ? 1.0f : 0.0f) - this.knob[i]) * sp;
            this.hov[i] += ((h ? 1.0f : 0.0f) - this.hov[i]) * sp;
            int ac = i == 0 ? PolyUI.VIOLET : PolyUI.ACCENT_HOVER;
            PolyUI.drawCard(g, this.rowX, ry, this.rowW, this.rowH, 6,
                    PolyUI.lerpColor(on ? PolyUI.withAlpha(ac, 0x22) : PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.hov[i] * 0.7f),
                    PolyUI.lerpColor(on ? PolyUI.withAlpha(ac, 0x70) : PolyUI.BORDER, on ? ac : PolyUI.BORDER_HOVER, this.hov[i]), PolyUI.SHEEN, false);
            int sx = this.rowX + this.rowW - 30, sy = ry + (this.rowH - 12) / 2;
            PolyUI.roundedFill(g, sx, sy, 24, 12, 6, PolyUI.lerpColor(PolyUI.INPUT_BG, ac, this.knob[i]));
            PolyUI.roundedOutline(g, sx, sy, 24, 12, 6, on ? ac : PolyUI.BORDER_HOVER);
            PolyUI.roundedFill(g, sx + 2 + Math.round(this.knob[i] * 12.0f), sy + 2, 8, 8, 4, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED);
            g.text(this.font, partLabel(PARTS[i]), this.rowX + 8, ry + (this.rowH - 8) / 2, on ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, false);
        }

        // Main Hand pill selector
        if (this.handY + 24 <= this.bodyY + this.bodyH - 4) {
            boolean hh = hit(mx, my, this.rowX, this.handY, this.rowW, 24);
            this.handHov += ((hh ? 1.0f : 0.0f) - this.handHov) * Math.min(1.0f, dt * 14.0f);
            HumanoidArm arm = this.options.mainHand().get();
            String hText = "Main Hand: " + (arm == HumanoidArm.LEFT ? "Left" : "Right");
            PolyUI.drawCard(g, this.rowX, this.handY, this.rowW, 24, 6,
                    PolyUI.lerpColor(PolyUI.CARD_BG, PolyUI.CARD_HOVER, this.handHov),
                    PolyUI.lerpColor(PolyUI.BORDER, PolyUI.SKY, this.handHov), PolyUI.SHEEN, false);
            g.centeredText(this.font, hText, this.rowX + this.rowW / 2, this.handY + 8, PolyUI.SKY);
        }

        if (this.showPreview) {
            PolyUI.drawCard(g, this.prevX, this.bodyY, this.prevW, this.bodyH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, true);
            String nm = this.font.plainSubstrByWidth(this.minecraft.getUser().getName(), this.prevW - 22);
            int pw = this.font.width(nm) + 12;
            PolyUI.drawPill(g, this.font, this.prevX + (this.prevW - pw) / 2, this.bodyY + this.bodyH - 24, 16, nm, PolyUI.TEXT_PRIMARY, PolyUI.INPUT_BG, PolyUI.BORDER);
        }

        PolyUI.drawCard(g, this.dockX, this.dockY, this.dockW, DOCK_H, 8, PolyUI.DOCK_BG, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        g.centeredText(this.font, "Changes auto-save", this.width / 2, this.dockY + 15, PolyUI.TEXT_DIM);
        super.extractRenderState(g, mx, my, d);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, dbl)) return true;
        if (e.button() != 0) return false;
        if (this.btnDone.hit(mx, my)) { onClose(); return true; }
        if (this.btnVanilla.hit(mx, my)) { this.options.save(); this.minecraft.gui.setScreen(new SkinCustomizationScreen(this, this.options)); return true; }
        for (int i = 0; i < PARTS.length; i++) {
            int ry = this.rowStartY + i * (this.rowH + this.rowGap);
            if (hit(mx, my, this.rowX, ry, this.rowW, this.rowH)) {
                this.options.setModelPart(PARTS[i], !this.options.isModelPartEnabled(PARTS[i]));
                this.options.save(); return true;
            }
        }
        if (hit(mx, my, this.rowX, this.handY, this.rowW, 24)) {
            this.options.mainHand().set(this.options.mainHand().get() == HumanoidArm.LEFT ? HumanoidArm.RIGHT : HumanoidArm.LEFT);
            this.options.save(); return true;
        }
        return false;
    }

    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; } return super.keyPressed(e); }
    @Override public void onClose() { this.options.save(); this.minecraft.gui.setScreen(this.parent); }
}
