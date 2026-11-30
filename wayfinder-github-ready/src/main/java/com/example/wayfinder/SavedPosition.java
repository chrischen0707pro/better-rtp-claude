package com.example.wayfinder;

import net.minecraft.server.level.ServerPlayer;

public final class SavedPosition {
    public String dimension;
    public double x;
    public double y;
    public double z;
    public float yaw;
    public float pitch;

    public SavedPosition() { }

    public SavedPosition(String dimension, double x, double y, double z, float yaw, float pitch) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public static SavedPosition from(ServerPlayer player) {
        return new SavedPosition(player.serverLevel().dimension().location().toString(),
                player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
    }
}
