package com.liteclient.gui;

import com.liteclient.auth.AccountManager;
import com.liteclient.config.LiteConfig;
import com.liteclient.friends.FriendsManager;
import com.liteclient.skin.ElyBySkinManager;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import org.lwjgl.glfw.GLFW;

import java.util.function.Supplier;

public class LiteTitleScreen extends Screen {
    public static boolean bypassTitleRedirect = false;
    private EditBox quickPlayBox;
    private PlayerSkinWidget skinWidget;
    private int skinWidgetW, skinWidgetH;
    private final LiteSkinClutch clutch = new LiteSkinClutch();
    private boolean ctxOpen = false;
    private int ctxX, ctxY, ctxW = 142;
    private long lastFrameNs = 0L;
    private boolean draggingPano = false, panoInit = false;
    private float panoSpin = 0.0f, panoParallax = 0.0f, panoVel = 0.0f;
    private double lastDragX = 0.0;

    private int pad;
    private int railX, railY, railW, railH;
    private int topBarBottom;
    private int qpCardX, qpCardY, qpCardW, qpCardH, qpCenterX;
    private int inputX, inputY, inputW, inputH;
    private int skinCardX, skinCardY, skinCardW, skinCardH;
    private boolean showSkinCard;

    private int fX, fY, fW, fH;
    private int pX, pY, pW, pH, pCol;
    private String fLabel = "Friends", pillLabel = "";
    private float fHover = 0.0f, pHover = 0.0f;

    private final PolyUI.Btn btnSingle = new PolyUI.Btn("Singleplayer", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnMulti = new PolyUI.Btn("Multiplayer", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnMods = new PolyUI.Btn("Mods & Packs", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnOptions = new PolyUI.Btn("Options", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnVanillaUi = new PolyUI.Btn("Vanilla UI", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnQuit = new PolyUI.Btn("Quit", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnQuick = new PolyUI.Btn("Quick Connect", PolyUI.Btn.PRIMARY);
    private int skyX, skyY, skyW;
    private final PolyUI.Btn[] allBtns = {btnSingle, btnMulti, btnMods, btnOptions, btnVanillaUi, btnQuit, btnQuick};

    public LiteTitleScreen() {
        super(Component.literal("LiteClient"));
    }

    @Override
    protected void init() {
        LiteConfig cfg = LiteConfig.get();
        this.pad = Math.max(10, Math.min(14, this.width / 50));

        // Floating sidebar (Left or Right from Title Layout settings)
        this.railX = cfg.titleSidebarRight ? (this.width - this.pad - this.railW) : this.pad;
        this.railY = this.pad;
        this.railH = Math.max(120, this.height - this.pad * 2);
        this.railW = this.width >= 520 ? 160 : (this.width >= 400 ? 132 : 112);

        int btnX = this.railX + 10;
        int btnW = this.railW - 20;
        int btnH = this.height >= 260 ? 24 : 20;
        int step = btnH + 6;
        int navTop = this.railY + 52;
        int navBottom = this.railY + this.railH - btnH - 42;
        int navBlockH = step * 4 - 6;
        int startY = Math.max(navTop, Math.min(navBottom - navBlockH, navTop + (navBottom - navTop - navBlockH) / 2));

        setRect(this.btnSingle, btnX, startY, btnW, btnH);
        setRect(this.btnMulti, btnX, startY + step, btnW, btnH);
        setRect(this.btnMods, btnX, startY + step * 2, btnW, btnH);
        setRect(this.btnOptions, btnX, startY + step * 3, btnW, btnH);
        setRect(this.btnQuit, btnX, this.railY + this.railH - btnH - 10, btnW, btnH);
        setRect(this.btnVanillaUi, btnX, this.btnQuit.y - 24, btnW, 19);

        // Open main area opposite the sidebar
        int rightLeft = cfg.titleSidebarRight ? this.pad : (this.railX + this.railW + 10);
        int rightLimit = cfg.titleSidebarRight ? (this.railX - 10) : (this.width - this.pad);
        int availTopW = Math.max(120, rightLimit - rightLeft);
        int gap = 6;

        int fCount = FriendsManager.getFriends().size();
        this.fLabel = fCount > 0 ? "Friends (" + fCount + ")" : "Friends";
        String mode = AccountManager.getCurrentModeLabel();
        this.pillLabel = this.minecraft.getUser().getName() + " [" + mode + "]";
        this.pCol = switch (AccountManager.getCurrentType()) {
            case OFFICIAL -> PolyUI.GREEN;
            case ELYBY -> PolyUI.VIOLET;
            case OFFLINE -> PolyUI.AMBER;
        };

        int barPos = Math.floorMod(cfg.titleTopBarPos, 4);
        boolean barTop = barPos < 2, barLeft = (barPos == 1 || barPos == 3);
        this.fH = 24; this.pH = 24;
        this.fY = barTop ? this.pad : (this.height - this.pad - this.fH);
        this.pY = this.fY;
        this.fW = Math.min(Math.max(72, this.font.width(this.fLabel) + 24), availTopW / 2 - gap);
        int maxPW = Math.max(84, availTopW - this.fW - gap);
        this.pW = Math.min(maxPW, Math.max(100, this.font.width(this.pillLabel) + 26));
        if (barLeft) { this.fX = rightLeft; this.pX = Math.min(rightLimit - this.pW, this.fX + this.fW + gap); }
        else { this.pX = rightLimit - this.pW; this.fX = Math.max(rightLeft, this.pX - gap - this.fW); }
        this.topBarBottom = barTop ? (this.pad + this.pH) : this.pad;
        int areaBot = barTop ? (this.height - this.pad) : (this.fY - 10);

        // Player preview card (strictly clamped inside window & below top bar)
        int mainRight = rightLimit;
        int mainLeft = rightLeft;
        this.showSkinCard = cfg.titleShowSkin && !cfg.lowSpecMode && (rightLimit - rightLeft) >= 220 && (areaBot - this.topBarBottom) >= 132;
        if (this.showSkinCard) {
            this.skinCardH = Math.min(114, Math.max(88, (areaBot - this.topBarBottom) / 2));
            int widgetH = Math.max(54, this.skinCardH - 30);
            int widgetW = Math.min(54, (int) (widgetH * 0.62f));
            this.skinCardW = Math.max(74, Math.min(92, widgetW + 22));
            int sp = Math.floorMod(cfg.titleSkinPos, 3);
            int baseSX = sp == 0 ? rightLeft : (sp == 1 ? (rightLeft + (rightLimit - rightLeft - this.skinCardW) / 2) : (rightLimit - this.skinCardW));
            this.skinCardX = Math.max(rightLeft, Math.min(rightLimit - this.skinCardW, baseSX + cfg.titleSkinOffsetX));
            int spaceH = areaBot - (this.topBarBottom + 10);
            int baseSY = this.topBarBottom + 10 + Math.max(0, (spaceH - this.skinCardH) / 2);
            this.skinCardY = Math.max(this.topBarBottom + 6, Math.min(areaBot - this.skinCardH, baseSY + cfg.titleSkinOffsetY));
            if (sp == 2) mainRight = Math.max(rightLeft + 120, this.skinCardX - 12);
            else if (sp == 0) mainLeft = Math.min(rightLimit - 120, this.skinCardX + this.skinCardW + 12);

            String curName = this.minecraft.getUser().getName();
            Supplier<PlayerSkin> officialLookup = this.minecraft.getSkinManager().createLookup(new GameProfile(AccountManager.getCurrentUuid(), curName), false);
            this.skinWidgetW = widgetW; this.skinWidgetH = widgetH;
            this.skinWidget = new PlayerSkinWidget(widgetW, widgetH, this.minecraft.getEntityModels(), () -> {
                if (cfg.elyBySkinsEnabled && (AccountManager.isCurrentElyBy() || cfg.elyBySkinsForAll)) {
                    PlayerSkin ely = ElyBySkinManager.getOrFetch(curName);
                    if (ely != null) return ely;
                }
                if (!AccountManager.isCurrentOffline() && !AccountManager.isCurrentElyBy()) return officialLookup.get();
                return DefaultPlayerSkin.get(AccountManager.getCurrentUuid());
            });
            int sBaseX = this.skinCardX + (this.skinCardW - widgetW) / 2, sBaseY = this.skinCardY + 10;
            this.clutch.setBase(sBaseX, sBaseY);
            this.skinWidget.setPosition((int) this.clutch.getCurX(), (int) this.clutch.getCurY());
            this.addRenderableWidget(this.skinWidget);
        }

        // Quickplay card centered cleanly between sidebar and skin card
        int qpAvailW = Math.max(116, mainRight - mainLeft);
        this.qpCardW = Math.min(228, qpAvailW - 4);
        this.qpCardH = 98;
        int baseQX = mainLeft + (qpAvailW - this.qpCardW) / 2;
        this.qpCardX = Math.max(rightLeft, Math.min(rightLimit - this.qpCardW, baseQX + cfg.titleQpOffsetX));
        this.qpCenterX = this.qpCardX + this.qpCardW / 2;
        int spaceH = areaBot - (this.topBarBottom + 10);
        int baseQY = this.topBarBottom + 10 + Math.max(0, (spaceH - this.qpCardH) / 2);
        this.qpCardY = Math.max(this.topBarBottom + 6, Math.min(areaBot - this.qpCardH, baseQY + cfg.titleQpOffsetY));

        this.inputW = this.qpCardW - 24;
        this.inputH = 22;
        this.inputX = this.qpCenterX - this.inputW / 2;
        this.inputY = this.qpCardY + 32;

        String prevIp = this.quickPlayBox != null ? this.quickPlayBox.getValue() : cfg.quickPlayServer;
        this.quickPlayBox = new EditBox(this.font, this.inputX + 8, this.inputY + 7, Math.max(40, this.inputW - 16), 12, Component.literal("Server IP"));
        this.quickPlayBox.setBordered(false);
        this.quickPlayBox.setMaxLength(128);
        this.quickPlayBox.setTextColor(PolyUI.TEXT_PRIMARY);
        this.quickPlayBox.setHint(Component.literal("play.example.com"));
        this.quickPlayBox.setValue(prevIp == null ? "" : prevIp);
        this.quickPlayBox.setVisible(cfg.titleShowQuickplay);
        this.addRenderableWidget(this.quickPlayBox);

        setRect(this.btnQuick, this.inputX, this.inputY + this.inputH + 8, this.inputW, 24);
        String skyTxt = "Sky: " + LitePanoramaManager.getCurrentName();
        this.skyW = this.font.width(skyTxt) + 14; this.skyX = cfg.titleSidebarRight ? this.pad : (this.width - this.pad - this.skyW); this.skyY = barTop ? (this.height - this.pad - 18) : (this.fY - 22);
    }

    private static void setRect(PolyUI.Btn b, int x, int y, int w, int h) {
        b.x = x; b.y = y; b.w = w; b.h = h;
    }

    private void quickConnect() {
        if (this.quickPlayBox == null) return;
        String ip = this.quickPlayBox.getValue().trim();
        if (ip.isEmpty()) return;
        LiteConfig cfg = LiteConfig.get();
        cfg.quickPlayServer = ip;
        LiteConfig.save();
        try {
            ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(ip), new ServerData("Quickplay", ip, ServerData.Type.OTHER), false, null);
        } catch (Exception ignored) {}
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1_000_000_000.0f);
        this.lastFrameNs = now;

        LiteConfig cfg = LiteConfig.get();
        if (cfg.lowSpecMode) {
            g.fill(0, 0, this.width, this.height, PolyUI.BG_BASE);
        } else {
            net.minecraft.client.renderer.Panorama pano = this.minecraft.gameRenderer.panorama();
            com.liteclient.mixin.PanoramaAccessor acc = (com.liteclient.mixin.PanoramaAccessor) pano;
            if (!this.panoInit) {
                this.panoSpin = acc.liteclient$getSpin();
                this.panoInit = true;
            }
            if (!this.draggingPano && !cfg.titleStillPano) {
                this.panoSpin += (4.0f + this.panoVel) * dt;
                this.panoVel *= (float) Math.pow(0.18, dt);
                if (Math.abs(this.panoVel) < 0.05f) this.panoVel = 0.0f;
            }
            float targetPx = (!cfg.titleStillPano && this.width > 0) ? ((mouseX / (float) this.width) - 0.5f) * 28.0f : 0.0f;
            this.panoParallax += (targetPx - this.panoParallax) * Math.min(1.0f, dt * 5.0f);
            acc.liteclient$setShouldSpin(false);
            acc.liteclient$setSpin((this.panoSpin + this.panoParallax) % 360.0f);
            this.extractPanorama(g, delta);

            // Soft theme-tinted wash so sidebar, Quickplay & floating skin stay crisp
            g.fill(0, 0, this.width, this.height, PolyUI.withAlpha(PolyUI.BG_BASE, 0x5A));
            if (PolyUI.BACKDROP_GLOW) {
                int bh = Math.max(16, this.height / 10);
                for (int i = 0; i < 4; i++) {
                    float f = 1.0f - (float) i / 4;
                    g.fill(0, i * bh, this.width, Math.min(this.height, (i + 1) * bh), PolyUI.withAlpha(PolyUI.GLOW_TOP, (int) (34.0f * f * f)));
                }
            }
        }

        // Floating rounded sidebar
        PolyUI.drawCard(g, this.railX, this.railY, this.railW, this.railH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.railX + 12, this.railY + 16, PolyUI.ACCENT);
        String brand = this.font.plainSubstrByWidth("LITE CLIENT", this.railW - 36);
        g.text(this.font, brand, this.railX + 22, this.railY + 14, PolyUI.TEXT_PRIMARY, true);
        String sub = cfg.lowSpecMode ? "Low-Spec Mode" : "Fabric 26.2";
        g.text(this.font, this.font.plainSubstrByWidth(sub, this.railW - 24), this.railX + 12, this.railY + 28, PolyUI.TEXT_DIM, false);
        g.fill(this.railX + 12, this.railY + 42, this.railX + this.railW - 12, this.railY + 43, PolyUI.BORDER);

        for (int i = 0; i < 6; i++) this.allBtns[i].draw(g, this.font, mouseX, mouseY, true, dt);

        // Top-right rounded pills (Friends & Account)
        float fTgt = hit(mouseX, mouseY, this.fX, this.fY, this.fW, this.fH) ? 1.0f : 0.0f;
        this.fHover += (fTgt - this.fHover) * Math.min(1.0f, dt * 14.0f);
        int fBg = PolyUI.lerpColor(PolyUI.SURFACE, 0xFF1A2540, this.fHover);
        int fBd = PolyUI.lerpColor(PolyUI.BORDER, PolyUI.SKY, this.fHover);
        PolyUI.drawCard(g, this.fX, this.fY, this.fW, this.fH, 6, fBg, fBd, PolyUI.SHEEN, false);
        PolyUI.drawGlowDot(g, this.fX + 8, this.fY + (this.fH - 5) / 2, PolyUI.SKY);
        g.text(this.font, this.font.plainSubstrByWidth(this.fLabel, this.fW - 24), this.fX + 18, this.fY + (this.fH - 8) / 2, PolyUI.TEXT_PRIMARY, false);

        float pTgt = hit(mouseX, mouseY, this.pX, this.pY, this.pW, this.pH) ? 1.0f : 0.0f;
        this.pHover += (pTgt - this.pHover) * Math.min(1.0f, dt * 14.0f);
        int pBg = PolyUI.lerpColor(PolyUI.SURFACE, PolyUI.withAlpha(this.pCol, 0x2E), this.pHover);
        int pBd = PolyUI.lerpColor(PolyUI.withAlpha(this.pCol, 0x70), this.pCol, this.pHover);
        PolyUI.drawCard(g, this.pX, this.pY, this.pW, this.pH, 6, pBg, pBd, PolyUI.SHEEN, false);
        PolyUI.drawGlowDot(g, this.pX + 8, this.pY + (this.pH - 5) / 2, this.pCol);
        g.text(this.font, this.font.plainSubstrByWidth(this.pillLabel, this.pW - 24), this.pX + 18, this.pY + (this.pH - 8) / 2, PolyUI.TEXT_PRIMARY, false);

        // Quickplay rounded card
        if (cfg.titleShowQuickplay) {
        PolyUI.drawCard(g, this.qpCardX, this.qpCardY, this.qpCardW, this.qpCardH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        String qpTitle = "QUICKPLAY";
        int qpTitleW = this.font.width(qpTitle);
        PolyUI.drawGlowDot(g, this.qpCenterX - qpTitleW / 2 - 10, this.qpCardY + 14, PolyUI.ACCENT);
        g.text(this.font, qpTitle, this.qpCenterX - qpTitleW / 2, this.qpCardY + 12, PolyUI.TEXT_PRIMARY, true);

        boolean qpFocused = this.quickPlayBox != null && this.quickPlayBox.isFocused();
        PolyUI.drawCard(g, this.inputX, this.inputY, this.inputW, this.inputH, 6, PolyUI.INPUT_BG, qpFocused ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        this.btnQuick.draw(g, this.font, mouseX, mouseY, true, dt);
        }

        // Floating player skin directly on the panorama with soft ground shadow
        if (this.showSkinCard && this.skinWidget != null) {
            float groundY = Math.max(40, this.skinCardY + 10);
            this.clutch.update(dt, groundY, this.skinWidgetW, this.skinWidgetH);
            this.skinWidget.setPosition((int) this.clutch.getCurX(), (int) this.clutch.getCurY());
            int cx = (int) this.clutch.getCurX() + this.skinWidgetW / 2;
            int shadowY = this.skinCardY + this.skinCardH - 34;
            PolyUI.roundedFill(g, cx - 32, shadowY, 64, 10, 5, 0x3A000000);
            PolyUI.roundedFill(g, cx - 22, shadowY + 2, 44, 6, 3, 0x4A000000);
            String nameDraw = this.font.plainSubstrByWidth(this.minecraft.getUser().getName(), this.skinCardW - 12);
            int pillW = this.font.width(nameDraw) + 12;
            PolyUI.drawPill(g, this.font, cx - pillW / 2, this.skinCardY + this.skinCardH - 22, 16, nameDraw, PolyUI.TEXT_PRIMARY, PolyUI.withAlpha(PolyUI.BG_BASE, 0xC8), PolyUI.withAlpha(PolyUI.ACCENT, 0x70));
        }

        if (!cfg.lowSpecMode) {
            String skyTxt = "Sky: " + LitePanoramaManager.getCurrentName();
            boolean sh = hit(mouseX, mouseY, this.skyX, this.skyY, this.skyW, 16);
            PolyUI.drawPill(g, this.font, this.skyX, this.skyY, 16, skyTxt, sh ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, PolyUI.withAlpha(PolyUI.BG_BASE, 0xC8), sh ? PolyUI.ACCENT : PolyUI.BORDER);
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (this.showSkinCard && cfg.titleStillPano) {
            this.clutch.renderOverlay(g, this.font, this.skinWidgetW, this.skinWidgetH);
        }
        if (this.ctxOpen) {
            String[] items = {
                cfg.titleStillPano ? "Mode: Still + Clutches" : "Mode: 360° Panorama",
                "Next Sky (" + LitePanoramaManager.getCurrentName() + ")",
                "Trigger Random Clutch",
                "Theme & Colors",
                "LiteMenu (Settings)"
            };
            int ch = items.length * 18 + 8;
            PolyUI.drawCard(g, this.ctxX, this.ctxY, this.ctxW, ch, 6, PolyUI.SURFACE, PolyUI.ACCENT, PolyUI.SHEEN, true);
            for (int i = 0; i < items.length; i++) {
                int iy = this.ctxY + 4 + i * 18;
                boolean ih = hit(mouseX, mouseY, this.ctxX + 4, iy, this.ctxW - 8, 17);
                if (ih) PolyUI.roundedFill(g, this.ctxX + 4, iy, this.ctxW - 8, 17, 4, PolyUI.ACCENT_SOFT);
                g.text(this.font, this.font.plainSubstrByWidth(items[i], this.ctxW - 14), this.ctxX + 9, iy + 5, ih ? PolyUI.TEXT_PRIMARY : PolyUI.TEXT_MUTED, i == 0);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (this.ctxOpen) {
            if (event.button() == 0 && hit(mx, my, this.ctxX, this.ctxY, this.ctxW, 5 * 18 + 8)) {
                int idx = (int) ((my - (this.ctxY + 4)) / 18);
                LiteConfig c = LiteConfig.get();
                if (idx == 0) { c.titleStillPano = !c.titleStillPano; LiteConfig.save(); }
                else if (idx == 1) { LitePanoramaManager.cycle(); this.minecraft.reloadResourcePacks(); }
                else if (idx == 2) { c.titleStillPano = true; LiteConfig.save(); this.clutch.triggerDemo(this.skinCardX + (this.skinCardW - this.skinWidgetW) / 2f, this.skinCardY + 10); }
                else if (idx == 3) { this.minecraft.gui.setScreen(new LiteThemeScreen(this)); }
                else if (idx == 4) { this.minecraft.gui.setScreen(new OneMenuScreen(this)); }
                this.ctxOpen = false; return true;
            }
            this.ctxOpen = false;
            if (event.button() == 0) return true;
        }
        if (event.button() == 1) {
            this.ctxX = (int) Math.min(this.width - this.ctxW - 6, Math.max(6, mx));
            this.ctxY = (int) Math.min(this.height - (5 * 18 + 14), Math.max(6, my));
            this.ctxOpen = true; return true;
        }
        if (event.button() == 0 && LiteConfig.get().titleStillPano && this.showSkinCard && this.skinWidget != null
                && hit(mx, my, (int) this.clutch.getCurX() - 10, (int) this.clutch.getCurY() - 8, this.skinWidgetW + 20, this.skinWidgetH + 16)) {
            this.clutch.startGrab(mx, my, this.skinCardX + (this.skinCardW - this.skinWidgetW) / 2f, this.skinCardY + 10);
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) return true;

        if (this.quickPlayBox != null && !hit(mx, my, this.inputX, this.inputY, this.inputW, this.inputH)) {
            this.quickPlayBox.setFocused(false);
        }
        if (event.button() != 0) return false;

        if (this.btnSingle.hit(mx, my)) { this.minecraft.gui.setScreen(new SelectWorldScreen(this)); return true; }
        if (this.btnMulti.hit(mx, my)) { this.minecraft.gui.setScreen(new JoinMultiplayerScreen(this)); return true; }
        if (this.btnMods.hit(mx, my)) { this.minecraft.gui.setScreen(new OneMenuScreen(this)); return true; }
        if (this.btnOptions.hit(mx, my)) { this.minecraft.gui.setScreen(new OptionsScreen(this, this.minecraft.options, false)); return true; }
        if (this.btnVanillaUi.hit(mx, my)) { bypassTitleRedirect = true; this.minecraft.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen()); return true; }
        if (this.btnQuit.hit(mx, my)) { this.minecraft.stop(); return true; }
        if (LiteConfig.get().titleShowQuickplay && this.btnQuick.hit(mx, my)) { quickConnect(); return true; }
        if (hit(mx, my, this.fX, this.fY, this.fW, this.fH)) { this.minecraft.gui.setScreen(new FriendsScreen(this)); return true; }
        if (!LiteConfig.get().lowSpecMode && hit(mx, my, this.skyX, this.skyY, this.skyW, 16)) { LitePanoramaManager.cycle(); this.minecraft.reloadResourcePacks(); return true; }
        if (hit(mx, my, this.pX, this.pY, this.pW, this.pH)) { this.minecraft.gui.setScreen(new AccountSwitcherScreen(this)); return true; }
        if (!LiteConfig.get().lowSpecMode && !hit(mx, my, this.railX, this.railY, this.railW, this.railH)
                && !hit(mx, my, this.qpCardX, this.qpCardY, this.qpCardW, this.qpCardH)) {
            this.draggingPano = true;
            this.lastDragX = mx;
            this.panoVel = 0.0f;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) { if (this.quickPlayBox != null) this.quickPlayBox.setFocused(false); return true; }
        if (this.quickPlayBox != null && this.quickPlayBox.isFocused()
                && (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
            quickConnect();
            return true;
        }
        return super.keyPressed(event);
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.clutch.isDragging() && event.button() == 0) {
            this.clutch.drag(event.x(), event.y(), this.width, this.height, this.skinWidgetW, this.skinWidgetH);
            return true;
        }
        if (this.draggingPano && event.button() == 0) {
            double dx = event.x() - this.lastDragX;
            this.lastDragX = event.x();
            this.panoSpin -= (float) (dx * 0.45);
            this.panoVel = (float) (-dx * 12.0);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.clutch.isDragging()) { this.clutch.release(Math.max(40, this.skinCardY + 10)); return true; }
        if (this.draggingPano) { this.draggingPano = false; return true; }
        return super.mouseReleased(event);
    }

    @Override
    public void removed() {
        if (this.minecraft != null) this.minecraft.gameRenderer.panorama().startSpin();
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void onClose() {}
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
