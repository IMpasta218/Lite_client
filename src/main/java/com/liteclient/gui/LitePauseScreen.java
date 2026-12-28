package com.liteclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class LitePauseScreen extends Screen {
    public static boolean bypassRedirect = false;

    private static final int BTN_W = 132;
    private static final int BTN_H = 24;
    private static final int GAP = 6;
    private static final int RIGHT_PAD = 14;

    private final boolean showPauseMenu;
    private boolean singleplayer = false;
    private long lastFrameNs = 0L;
    private int colX, headerY;

    private final PolyUI.Btn btnResume = new PolyUI.Btn("Resume", PolyUI.Btn.PRIMARY);
    private final PolyUI.Btn btnOptions = new PolyUI.Btn("Options", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnOneMenu = new PolyUI.Btn("LiteMenu", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnFriends = new PolyUI.Btn("Friends", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnStats = new PolyUI.Btn("Stats", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnVanilla = new PolyUI.Btn("Vanilla Menu", PolyUI.Btn.GHOST);
    private final PolyUI.Btn btnLeave = new PolyUI.Btn("Disconnect", PolyUI.Btn.DANGER_STYLE);
    private final PolyUI.Btn[] buttons = new PolyUI.Btn[7];

    public LitePauseScreen(boolean showPauseMenu) {
        super(Component.literal("Paused"));
        this.showPauseMenu = showPauseMenu;
    }

    @Override
    protected void init() {
        this.singleplayer = this.minecraft != null && this.minecraft.isLocalServer();
        PolyUI.Btn leaveBtn = new PolyUI.Btn(this.singleplayer ? "Save & Quit" : "Disconnect", PolyUI.Btn.DANGER_STYLE);
        this.buttons[0] = this.btnResume;
        this.buttons[1] = this.btnOptions;
        this.buttons[2] = this.btnOneMenu;
        this.buttons[3] = this.btnFriends;
        this.buttons[4] = this.btnStats;
        this.buttons[5] = this.btnVanilla;
        this.buttons[6] = leaveBtn;

        int w = Math.min(BTN_W, Math.max(98, this.width / 3));
        int h = this.height >= 260 ? BTN_H : 20;
        int gap = this.height >= 260 ? GAP : 4;
        int totalH = this.buttons.length * h + (this.buttons.length - 1) * gap + 8;
        int startY = Math.max(28, (this.height - totalH) / 2 + 6);
        this.colX = this.width - w - RIGHT_PAD;
        this.headerY = startY - 18;

        for (int i = 0; i < this.buttons.length; i++) {
            int extra = (i == 6) ? 8 : 0;
            PolyUI.Btn b = this.buttons[i];
            b.x = this.colX;
            b.y = startY + i * (h + gap) + extra;
            b.w = w;
            b.h = h;
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // Intentionally empty — completely see-through pause menu
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = this.lastFrameNs == 0L ? 0.016f : Math.min(0.05f, (now - this.lastFrameNs) / 1e9f);
        this.lastFrameNs = now;

        // Tiny floating label pill above the right-side buttons (no panel/dim over world)
        String tag = this.singleplayer ? "PAUSED" : "MENU";
        int tw = this.font.width(tag) + 20;
        int tx = this.colX + this.buttons[0].w - tw;
        PolyUI.drawCard(g, tx, this.headerY, tw, 14, 7, PolyUI.withAlpha(PolyUI.BG_BASE, 0xC8), PolyUI.withAlpha(PolyUI.ACCENT, 0x80), 0, true);
        PolyUI.drawGlowDot(g, tx + 7, this.headerY + 5, PolyUI.ACCENT);
        g.text(this.font, tag, tx + 15, this.headerY + 3, PolyUI.TEXT_PRIMARY, true);

        // Floating rounded buttons on the right edge (only things drawn on screen)
        for (int i = 0; i < this.buttons.length; i++) {
            PolyUI.Btn b = this.buttons[i];
            PolyUI.roundedFill(g, b.x, b.y + 2, b.w, b.h, 6, PolyUI.SHADOW);
            b.draw(g, this.font, mouseX, mouseY, true, dt);
        }

        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();

        if (this.btnResume.hit(mx, my)) { onClose(); return true; }
        if (this.btnOptions.hit(mx, my)) { this.minecraft.gui.setScreen(new LiteOptionsScreen(this, this.minecraft.options)); return true; }
        if (this.btnOneMenu.hit(mx, my)) { this.minecraft.gui.setScreen(new OneMenuScreen(this)); return true; }
        if (this.btnFriends.hit(mx, my)) { this.minecraft.gui.setScreen(new FriendsScreen(this)); return true; }
        if (this.btnStats.hit(mx, my)) {
            if (this.minecraft.player != null) {
                this.minecraft.gui.setScreen(new StatsScreen(this, this.minecraft.player.getStats()));
            }
            return true;
        }
        if (this.btnVanilla.hit(mx, my)) {
            bypassRedirect = true;
            this.minecraft.gui.setScreen(new PauseScreen(this.showPauseMenu));
            return true;
        }
        if (this.buttons[6] != null && this.buttons[6].hit(mx, my)) {
            if (this.singleplayer) {
                this.minecraft.disconnectWithSavingScreen();
                this.minecraft.gui.setScreen(new LiteTitleScreen());
            } else {
                this.minecraft.disconnectFromWorld(Component.literal("Disconnected"));
                this.minecraft.gui.setScreen(new LiteMultiplayerScreen(new LiteTitleScreen()));
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return this.showPauseMenu;
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(null);
    }
}
