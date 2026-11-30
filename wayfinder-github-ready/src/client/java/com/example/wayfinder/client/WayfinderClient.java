package com.example.wayfinder.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

public final class WayfinderClient implements ClientModInitializer {
    private static KeyMapping openTeleportMenu;

    @Override
    public void onInitializeClient() {
        openTeleportMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.wayfinder.open_gui", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openTeleportMenu.consumeClick()) {
                if (client.player != null && client.getConnection() != null) {
                    client.gui.setScreen(new RandomTeleportScreen());
                }
            }
        });
    }
}
