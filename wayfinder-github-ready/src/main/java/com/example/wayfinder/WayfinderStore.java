package com.example.wayfinder;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class WayfinderStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<MinecraftServer, WayfinderStore> CACHE = new WeakHashMap<>();

    public Map<String, Map<String, SavedPosition>> homes = new HashMap<>();
    public Map<String, Map<String, SavedPosition>> spots = new HashMap<>();
    public SavedPosition spawn;

    private WayfinderStore() { }

    public static synchronized WayfinderStore get(MinecraftServer server) {
        return CACHE.computeIfAbsent(server, WayfinderStore::load);
    }

    public Map<String, SavedPosition> homesFor(UUID player) {
        if (homes == null) homes = new HashMap<>();
        return homes.computeIfAbsent(player.toString(), ignored -> new HashMap<>());
    }

    public Map<String, SavedPosition> spotsFor(UUID player) {
        if (spots == null) spots = new HashMap<>();
        return spots.computeIfAbsent(player.toString(), ignored -> new HashMap<>());
    }

    private static WayfinderStore load(MinecraftServer server) {
        Path path = dataPath(server);
        if (!Files.exists(path)) return new WayfinderStore();
        try (Reader reader = Files.newBufferedReader(path)) {
            WayfinderStore loaded = GSON.fromJson(reader, WayfinderStore.class);
            if (loaded == null) loaded = new WayfinderStore();
            if (loaded.homes == null) loaded.homes = new HashMap<>();
            if (loaded.spots == null) loaded.spots = new HashMap<>();
            return loaded;
        } catch (Exception exception) {
            System.err.println("[Wayfinder] Could not read saved teleport data: " + exception.getMessage());
            return new WayfinderStore();
        }
    }

    public static synchronized void save(MinecraftServer server) {
        WayfinderStore data = CACHE.get(server);
        if (data == null) return;
        Path path = dataPath(server);
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(data, writer);
            }
        } catch (Exception exception) {
            System.err.println("[Wayfinder] Could not save teleport data: " + exception.getMessage());
        }
    }

    private static Path dataPath(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("wayfinder-data.json");
    }
}
