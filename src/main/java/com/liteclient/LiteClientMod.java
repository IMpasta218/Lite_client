package com.liteclient;

import com.liteclient.auth.AccountManager;
import com.liteclient.compat.ModMenuBridge;
import com.liteclient.config.LiteConfig;
import com.liteclient.config.PackManager;
import com.liteclient.friends.FriendsManager;
import com.liteclient.gui.OneMenuScreen;
import com.liteclient.hud.HudTracker;
import com.liteclient.hud.LiteHudRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class LiteClientMod implements ClientModInitializer {
    public static final String MOD_ID = "liteclient";
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath(MOD_ID, "hud");
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

    private static KeyMapping openMenuKey;
    private static KeyMapping zoomKey, clearChatKey, chatPeekKey, chatBind1Key, chatBind2Key, photoKey, mediaPpKey, mediaNextKey, mediaPrevKey, mcMusicKey, freelookKey;

    private static void sendQuickChat(net.minecraft.client.Minecraft mc, String msg) {
        if (mc.player == null || mc.getConnection() == null || msg == null) return;
        String t = msg.trim();
        if (t.isEmpty()) return;
        if (t.startsWith("/")) mc.getConnection().sendCommand(t.substring(1));
        else mc.getConnection().sendChat(t);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onInitializeClient() {
        long _liteT0 = System.nanoTime();
        LiteConfig.load();
        com.liteclient.gui.PolyUI.applyTheme(LiteConfig.get().themeAccent, LiteConfig.get().themeBg, LiteConfig.get().themeBackdropGlow);
        AccountManager.load();
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            FriendsManager.load();
            com.liteclient.config.EmojiManager.load();
            com.liteclient.script.LiteScriptEngine.loadAll();
        });

        FabricLoader.getInstance().getModContainer(MOD_ID).ifPresent(container -> {
            ResourceManagerHelper.registerBuiltinResourcePack(
                    Identifier.fromNamespaceAndPath(MOD_ID, "fullbright"), container, ResourcePackActivationType.NORMAL);
            ResourceManagerHelper.registerBuiltinResourcePack(
                    Identifier.fromNamespaceAndPath(MOD_ID, "clear_overlays"), container, ResourcePackActivationType.NORMAL);
            ResourceManagerHelper.registerBuiltinResourcePack(
                    Identifier.fromNamespaceAndPath(MOD_ID, "clear_weather"), container, ResourcePackActivationType.NORMAL);
            ResourceManagerHelper.registerBuiltinResourcePack(
                    Identifier.fromNamespaceAndPath(MOD_ID, "no_explosions"), container, ResourcePackActivationType.NORMAL);
        });

        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.liteclient.open_menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, CATEGORY));
        zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.liteclient.zoom", InputConstants.Type.KEYSYM, InputConstants.KEY_C, CATEGORY));
        clearChatKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.liteclient.clear_chat", InputConstants.Type.KEYSYM, InputConstants.KEY_F8, CATEGORY));
        chatPeekKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.liteclient.chat_peek", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));
        chatBind1Key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.liteclient.chat_bind_1", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));
        chatBind2Key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.liteclient.chat_bind_2", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));
        photoKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.liteclient.photo_shot", InputConstants.Type.KEYSYM, InputConstants.KEY_F9, CATEGORY));
        mediaPpKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.liteclient.media_pp", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));
        mediaNextKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.liteclient.media_next", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));
        mediaPrevKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.liteclient.media_prev", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));
        mcMusicKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.liteclient.mc_music", InputConstants.Type.KEYSYM, InputConstants.KEY_F10, CATEGORY));
        freelookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.liteclient.freelook", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            PackManager.sync(mc);
            HudTracker.tick(mc);
            while (openMenuKey.consumeClick()) {
                if (mc.gui.screen() == null) mc.gui.setScreen(new OneMenuScreen(null));
            }
            HudTracker.setZoomHeld(mc.gui.screen() == null && zoomKey.isDown());
            HudTracker.setFreelookHeld(mc, mc.gui.screen() == null && freelookKey.isDown());
            boolean f3Held = InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_F3);
            com.liteclient.hud.LiteChatHelper.peekHeld = mc.gui.screen() == null && chatPeekKey.isDown();
            while (clearChatKey.consumeClick()) { if (f3Held) { com.liteclient.hud.LiteChatHelper.allowNextClear = true; mc.gui.hud.getChat().clearMessages(false); } }
            while (chatBind1Key.consumeClick()) { sendQuickChat(mc, LiteConfig.get().chatBind1); }
            while (chatBind2Key.consumeClick()) { sendQuickChat(mc, LiteConfig.get().chatBind2); }
            while (photoKey.consumeClick()) { com.liteclient.hud.LitePhotoMode.capture(mc); }
            while (mediaPpKey.consumeClick()) { com.liteclient.hud.LiteMediaController.togglePlayPause(); }
            while (mediaNextKey.consumeClick()) { com.liteclient.hud.LiteMediaController.nextTrack(); }
            while (mediaPrevKey.consumeClick()) { com.liteclient.hud.LiteMediaController.prevTrack(); }
            while (mcMusicKey.consumeClick()) { com.liteclient.hud.LiteMediaController.toggleOrStartMcMusic(mc); }
            com.liteclient.hud.LiteMediaController.tick(mc);
            com.liteclient.script.LiteScriptEngine.tick(mc);
            com.liteclient.config.ProfileManager.tickAutoSwitch(mc);
        });

        ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
            if (!LiteConfig.get().compactDurabilityTooltip || !stack.isDamageableItem()) return;
            int max = stack.getMaxDamage();
            int rem = Math.max(0, max - stack.getDamageValue());
            int pct = max > 0 ? (rem * 100) / max : 100;
            lines.add(Component.literal("Durability: " + rem + "/" + max + " (" + pct + "%)")
                    .withStyle(ChatFormatting.GRAY));
        });

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(MOD_ID, "motion_blur"), com.liteclient.hud.LiteBlurController::renderOverlay);
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS, HUD_ID, LiteHudRenderer::extract);
        System.out.println("[LiteClient] onInitializeClient finished in " + ((System.nanoTime() - _liteT0) / 1_000_000L) + "ms");
    }
}
