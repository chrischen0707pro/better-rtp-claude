package com.example.wayfinder.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class RandomTeleportScreen extends Screen {
    public RandomTeleportScreen() {
        super(Component.literal("Wayfinder - Random Teleport"));
    }

    @Override
    protected void init() {
        int buttonWidth = 190;
        int left = (this.width - buttonWidth) / 2;
        int top = this.height / 2 - 48;

        this.addRenderableWidget(Button.builder(Component.literal("Overworld"),
                button -> sendRtp("minecraft:overworld"))
                .bounds(left, top, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Nether"),
                button -> sendRtp("minecraft:the_nether"))
                .bounds(left, top + 26, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("The End"),
                button -> sendRtp("minecraft:the_end"))
                .bounds(left, top + 52, buttonWidth, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Close"),
                button -> this.minecraft.gui.setScreen(null))
                .bounds(left, top + 82, buttonWidth, 20).build());
    }

    private void sendRtp(String dimension) {
        if (this.minecraft.getConnection() == null) return;
        this.minecraft.getConnection().sendCommand("rtp " + dimension);
        this.minecraft.gui.setScreen(null);
    }
}
