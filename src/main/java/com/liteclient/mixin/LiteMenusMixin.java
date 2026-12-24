package com.liteclient.mixin;

import com.liteclient.gui.LiteMultiplayerScreen;
import com.liteclient.gui.LiteOptionsScreen;
import com.liteclient.gui.LitePauseScreen;
import com.liteclient.gui.LiteSingleplayerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
public abstract class LiteMenusMixin {
    @Shadow
    private Screen screen;

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen liteclient$redirectWorldAndServerMenus(Screen next) {
        if (next instanceof SelectWorldScreen) return new LiteSingleplayerScreen(this.screen);
        if (next instanceof JoinMultiplayerScreen) return new LiteMultiplayerScreen(this.screen);
        if (next instanceof PauseScreen p) {
            if (LitePauseScreen.bypassRedirect) {
                LitePauseScreen.bypassRedirect = false;
                return next;
            }
            if (p.showsPauseMenu()) return new LitePauseScreen(true);
            return next;
        }
        if (next instanceof OptionsScreen) {
            if (LiteOptionsScreen.bypassRedirect) {
                LiteOptionsScreen.bypassRedirect = false;
                return next;
            }
            return new LiteOptionsScreen(this.screen, Minecraft.getInstance().options);
        }
        return next;
    }
}
