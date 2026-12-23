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
    private EditBox quickPlayBox;
    private long lastFrameNs = 0L;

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
    private final PolyUI.Btn btnQuit = new PolyUI.Btn("Quit", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn btnQuick = new PolyUI.Btn("Quick Connect", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn[] allBtns = {btnSingle, btnMulti, btnMods, btnOptions, btnQuit, btnQuick};

    public LiteTitleScreen() {
        super(Component.literal("LiteClient"));
    }

    @Override
    protected void init() {
        LiteConfig cfg = LiteConfig.get();
        this.pad = Math.max(10, Math.min(14, this.width / 50));

        // Floating left sidebar
        this.railX = this.pad;
        this.railY = this.pad;
        this.railH = Math.max(120, this.height - this.pad * 2);
        this.railW = this.width >= 520 ? 160 : (this.width >= 400 ? 132 : 112);

        int btnX = this.railX + 10;
        int btnW = this.railW - 20;
        int btnH = this.height >= 260 ? 24 : 20;
        int step = btnH + 6;
        int navTop = this.railY + 52;
        int navBottom = this.railY + this.railH - btnH - 18;
        int navBlockH = step * 4 - 6;
        int startY = Math.max(navTop, Math.min(navBottom - navBlockH, navTop + (navBottom - navTop - navBlockH) / 2));

        setRect(this.btnSingle, btnX, startY, btnW, btnH);
        setRect(this.btnMulti, btnX, startY + step, btnW, btnH);
        setRect(this.btnMods, btnX, startY + step * 2, btnW, btnH);
        setRect(this.btnOptions, btnX, startY + step * 3, btnW, btnH);
        setRect(this.btnQuit, btnX, this.railY + this.railH - btnH - 10, btnW, btnH);

        // Top-right pills (clamped inside right area so they never clip)
        int rightLeft = this.railX + this.railW + 10;
        int rightLimit = this.width - this.pad;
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

        this.fH = 24;
        this.pH = 24;
        this.fY = this.pad;
        this.pY = this.pad;
        this.fW = Math.min(Math.max(72, this.font.width(this.fLabel) + 24), availTopW / 2 - gap);
        int maxPW = Math.max(84, availTopW - this.fW - gap);
        this.pW = Math.min(maxPW, Math.max(100, this.font.width(this.pillLabel) + 26));
        this.pX = rightLimit - this.pW;
        this.fX = Math.max(rightLeft, this.pX - gap - this.fW);
        this.topBarBottom = this.pad + this.pH;

        // Player preview card (strictly clamped inside window & below top bar)
        int mainRight = rightLimit;
        this.showSkinCard = !cfg.lowSpecMode && (rightLimit - rightLeft) >= 270 && (this.height - this.topBarBottom - this.pad) >= 136;
        if (this.showSkinCard) {
            this.skinCardH = Math.min(168, Math.max(124, this.height - this.topBarBottom - this.pad - 16));
            int widgetH = Math.max(76, this.skinCardH - 42);
            int widgetW = Math.min(82, (int) (widgetH * 0.63f));
            this.skinCardW = Math.max(104, Math.min(126, widgetW + 32));
            this.skinCardX = rightLimit - this.skinCardW;
            int spaceH = this.height - this.pad - (this.topBarBottom + 10);
            this.skinCardY = this.topBarBottom + 10 + Math.max(0, (spaceH - this.skinCardH) / 2);
            mainRight = this.skinCardX - 12;

            String curName = this.minecraft.getUser().getName();
            Supplier<PlayerSkin> officialLookup = this.minecraft.getSkinManager().createLookup(new GameProfile(AccountManager.getCurrentUuid(), curName), false);
            PlayerSkinWidget skinWidget = new PlayerSkinWidget(widgetW, widgetH, this.minecraft.getEntityModels(), () -> {
                if (cfg.elyBySkinsEnabled && (AccountManager.isCurrentElyBy() || cfg.elyBySkinsForAll)) {
                    PlayerSkin ely = ElyBySkinManager.getOrFetch(curName);
                    if (ely != null) return ely;
                }
                if (!AccountManager.isCurrentOffline() && !AccountManager.isCurrentElyBy()) return officialLookup.get();
                return DefaultPlayerSkin.get(AccountManager.getCurrentUuid());
            });
            skinWidget.setPosition(this.skinCardX + (this.skinCardW - widgetW) / 2, this.skinCardY + 10);
            this.addRenderableWidget(skinWidget);
        }

        // Quickplay card centered cleanly between sidebar and skin card
        int qpAvailW = Math.max(116, mainRight - rightLeft);
        this.qpCenterX = rightLeft + qpAvailW / 2;
        this.qpCardW = Math.min(228, qpAvailW - 4);
        this.qpCardH = 98;
        this.qpCardX = this.qpCenterX - this.qpCardW / 2;
        int spaceH = this.height - this.pad - (this.topBarBottom + 10);
        this.qpCardY = this.topBarBottom + 10 + Math.max(0, (spaceH - this.qpCardH) / 2);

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
        this.addRenderableWidget(this.quickPlayBox);

        setRect(this.btnQuick, this.inputX, this.inputY + this.inputH + 8, this.inputW, 24);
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
        if (cfg.lowSpecMode) g.fill(0, 0, this.width, this.height, PolyUI.BG_BASE);
        else PolyUI.drawBackdrop(g, this.width, this.height);

        // Floating rounded sidebar
        PolyUI.drawCard(g, this.railX, this.railY, this.railW, this.railH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        PolyUI.drawGlowDot(g, this.railX + 12, this.railY + 16, PolyUI.ACCENT);
        String brand = this.font.plainSubstrByWidth("LITE CLIENT", this.railW - 36);
        g.text(this.font, brand, this.railX + 22, this.railY + 14, PolyUI.TEXT_PRIMARY, true);
        String sub = cfg.lowSpecMode ? "Low-Spec Mode" : "Fabric 26.2";
        g.text(this.font, this.font.plainSubstrByWidth(sub, this.railW - 24), this.railX + 12, this.railY + 28, PolyUI.TEXT_DIM, false);
        g.fill(this.railX + 12, this.railY + 42, this.railX + this.railW - 12, this.railY + 43, PolyUI.BORDER);

        for (int i = 0; i < 5; i++) this.allBtns[i].draw(g, this.font, mouseX, mouseY, true, dt);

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
        PolyUI.drawCard(g, this.qpCardX, this.qpCardY, this.qpCardW, this.qpCardH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, !cfg.lowSpecMode);
        String qpTitle = "QUICKPLAY";
        int qpTitleW = this.font.width(qpTitle);
        PolyUI.drawGlowDot(g, this.qpCenterX - qpTitleW / 2 - 10, this.qpCardY + 14, PolyUI.ACCENT);
        g.text(this.font, qpTitle, this.qpCenterX - qpTitleW / 2, this.qpCardY + 12, PolyUI.TEXT_PRIMARY, true);

        boolean qpFocused = this.quickPlayBox != null && this.quickPlayBox.isFocused();
        PolyUI.drawCard(g, this.inputX, this.inputY, this.inputW, this.inputH, 6, PolyUI.INPUT_BG, qpFocused ? PolyUI.ACCENT : PolyUI.BORDER, 0, false);
        this.btnQuick.draw(g, this.font, mouseX, mouseY, true, dt);

        // Player preview rounded card
        if (this.showSkinCard) {
            PolyUI.drawCard(g, this.skinCardX, this.skinCardY, this.skinCardW, this.skinCardH, 8, PolyUI.SURFACE, PolyUI.BORDER, PolyUI.SHEEN, true);
            String nameDraw = this.font.plainSubstrByWidth(this.minecraft.getUser().getName(), this.skinCardW - 24);
            int pillW = this.font.width(nameDraw) + 12;
            PolyUI.drawPill(g, this.font, this.skinCardX + (this.skinCardW - pillW) / 2, this.skinCardY + this.skinCardH - 24, 16, nameDraw, PolyUI.TEXT_PRIMARY, PolyUI.INPUT_BG, PolyUI.BORDER);
        }

        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (super.mouseClicked(event, doubleClick)) return true;

        if (this.quickPlayBox != null && !hit(mx, my, this.inputX, this.inputY, this.inputW, this.inputH)) {
            this.quickPlayBox.setFocused(false);
        }
        if (event.button() != 0) return false;

        if (this.btnSingle.hit(mx, my)) { this.minecraft.gui.setScreen(new SelectWorldScreen(this)); return true; }
        if (this.btnMulti.hit(mx, my)) { this.minecraft.gui.setScreen(new JoinMultiplayerScreen(this)); return true; }
        if (this.btnMods.hit(mx, my)) { this.minecraft.gui.setScreen(new OneMenuScreen(this)); return true; }
        if (this.btnOptions.hit(mx, my)) { this.minecraft.gui.setScreen(new OptionsScreen(this, this.minecraft.options, false)); return true; }
        if (this.btnQuit.hit(mx, my)) { this.minecraft.stop(); return true; }
        if (this.btnQuick.hit(mx, my)) { quickConnect(); return true; }
        if (hit(mx, my, this.fX, this.fY, this.fW, this.fH)) { this.minecraft.gui.setScreen(new FriendsScreen(this)); return true; }
        if (hit(mx, my, this.pX, this.pY, this.pW, this.pH)) { this.minecraft.gui.setScreen(new AccountSwitcherScreen(this)); return true; }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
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
    public boolean isPauseScreen() {
        return false;
    }
}
