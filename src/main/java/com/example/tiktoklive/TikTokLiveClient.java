package com.example.tiktoklive;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Registers a rebindable key (Options > Controls > Key Binds > "TikTok Live Chat") that opens the settings menu. */
public class TikTokLiveClient implements ClientModInitializer {
    private static KeyBinding openMenu;

    @Override
    public void onInitializeClient() {
        openMenu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.tiktoklive.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.tiktoklive"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.wasPressed()) {
                if (client.currentScreen != null) continue;
                if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
                    if (client.player != null) {
                        client.player.sendMessage(Text.literal("[TikTok] Install the Cloth Config mod (Fabric 1.21.1) to use the menu."), false);
                    }
                } else {
                    client.setScreen(ConfigScreen.create(null));
                }
            }
        });
    }
}
