package com.example.wayfinder;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static net.minecraft.commands.Commands.argument;

public final class WayfinderMod implements ModInitializer {
    public static final String MOD_ID = "wayfinder";
    private static final Map<UUID, PendingRequest> PENDING_REQUESTS = new HashMap<>();
    private static final long REQUEST_LIFETIME_MS = 60_000L;

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register(this::registerCommands);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            WayfinderStore.save(server);
            PENDING_REQUESTS.clear();
        });
    }

    private void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher,
                                  CommandBuildContext buildContext,
                                  Commands.CommandSelection selection) {
        dispatcher.register(Commands.literal("rtp")
                .executes(context -> randomTeleport(context.getSource(), null))
                .then(argument("dimension", StringArgumentType.word())
                        .suggests((context, builder) -> {
                            context.getSource().getServer().getAllLevels().forEach(level ->
                                    builder.suggest(level.dimension().identifier().toString()));
                            builder.suggest("minecraft:overworld");
                            builder.suggest("minecraft:the_nether");
                            builder.suggest("minecraft:the_end");
                            return builder.buildFuture();
                        })
                        .executes(context -> randomTeleport(
                                context.getSource(), StringArgumentType.getString(context, "dimension")))));

        dispatcher.register(Commands.literal("sethome")
                .executes(context -> setHome(context.getSource(), "home"))
                .then(argument("name", StringArgumentType.word())
                        .executes(context -> setHome(context.getSource(), StringArgumentType.getString(context, "name")))));

        dispatcher.register(Commands.literal("home")
                .executes(context -> goHome(context.getSource(), "home"))
                .then(argument("name", StringArgumentType.word())
                        .suggests((context, builder) -> {
                            ServerPlayer player = context.getSource().getPlayer();
                            if (player != null) {
                                return SharedSuggestionProvider.suggest(WayfinderStore.get(context.getSource().getServer())
                                        .homesFor(player.getUUID()).keySet(), builder);
                            }
                            return builder.buildFuture();
                        })
                        .executes(context -> goHome(context.getSource(), StringArgumentType.getString(context, "name")))));

        dispatcher.register(Commands.literal("homes")
                .executes(context -> listHomes(context.getSource())));

        dispatcher.register(Commands.literal("delhome")
                .then(argument("name", StringArgumentType.word())
                        .executes(context -> deleteHome(context.getSource(), StringArgumentType.getString(context, "name")))));

        dispatcher.register(Commands.literal("setspot")
                .then(argument("name", StringArgumentType.word())
                        .executes(context -> setSpot(context.getSource(), StringArgumentType.getString(context, "name")))));

        dispatcher.register(Commands.literal("spot")
                .then(argument("name", StringArgumentType.word())
                        .suggests((context, builder) -> {
                            ServerPlayer player = context.getSource().getPlayer();
                            if (player != null) {
                                return SharedSuggestionProvider.suggest(WayfinderStore.get(context.getSource().getServer())
                                        .spotsFor(player.getUUID()).keySet(), builder);
                            }
                            return builder.buildFuture();
                        })
                        .executes(context -> goSpot(context.getSource(), StringArgumentType.getString(context, "name")))));

        dispatcher.register(Commands.literal("spots")
                .executes(context -> listSpots(context.getSource())));

        dispatcher.register(Commands.literal("delspot")
                .then(argument("name", StringArgumentType.word())
                        .executes(context -> deleteSpot(context.getSource(), StringArgumentType.getString(context, "name")))));

        dispatcher.register(Commands.literal("setspawn")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(context -> setSpawn(context.getSource())));

        dispatcher.register(Commands.literal("spawn")
                .executes(context -> goSpawn(context.getSource())));

        dispatcher.register(Commands.literal("tpa")
                .then(argument("player", EntityArgument.player())
                        .executes(context -> requestTeleport(context.getSource(),
                                EntityArgument.getPlayer(context, "player"), false))));

        dispatcher.register(Commands.literal("tpahere")
                .then(argument("player", EntityArgument.player())
                        .executes(context -> requestTeleport(context.getSource(),
                                EntityArgument.getPlayer(context, "player"), true))));

        dispatcher.register(Commands.literal("tpaccept")
                .executes(context -> acceptRequest(context.getSource())));

        dispatcher.register(Commands.literal("tpdeny")
                .executes(context -> denyRequest(context.getSource())));
    }

    private static int randomTeleport(CommandSourceStack source, String dimensionId) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception exception) {
            source.sendFailure(Component.literal("This command can only be used by a player."));
            return 0;
        }

        ServerLevel targetLevel;
        if (dimensionId == null || dimensionId.isBlank()) {
            targetLevel = player.level();
        } else {
            ResourceKey<Level> key = parseDimensionKey(dimensionId);
            if (key == null || (targetLevel = source.getServer().getLevel(key)) == null) {
                source.sendFailure(Component.literal("That dimension is not available on this server: " + dimensionId));
                return 0;
            }
        }

        int centerX;
        int centerZ;
        if (targetLevel == player.level()) {
            centerX = player.blockPosition().getX();
            centerZ = player.blockPosition().getZ();
        } else {
            BlockPos spawn = targetLevel.getRespawnData().pos();
            centerX = spawn.getX();
            centerZ = spawn.getZ();
        }

        int radius = targetLevel.dimension() == Level.NETHER ? 1800 : 6500;
        // Nether terrain is mostly solid, so 64 random Y samples frequently miss every air pocket.
        // More X/Z samples plus a downward column scan finds actual walkable floors instead.
        int maxAttempts = targetLevel.dimension() == Level.NETHER ? 256 : 192;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            int x = centerX + ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            int z = centerZ + ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            var border = targetLevel.getWorldBorder();
            x = (int) Math.max(border.getMinX() + 2, Math.min(border.getMaxX() - 2, x));
            z = (int) Math.max(border.getMinZ() + 2, Math.min(border.getMaxZ() - 2, z));

            // Load each sampled chunk before reading its terrain.
            targetLevel.getChunk(x >> 4, z >> 4);
            int y;
            if (targetLevel.dimension() == Level.NETHER) {
                // Stay below the bedrock roof and scan down to find the first safe floor.
                int upperY = Math.min(targetLevel.getMaxY() - 3, 120);
                int lowerY = Math.max(targetLevel.getMinY() + 2, 32);
                y = -1;
                for (int candidateY = upperY; candidateY >= lowerY; candidateY--) {
                    BlockPos candidateFeet = new BlockPos(x, candidateY, z);
                    BlockPos candidateHead = candidateFeet.above();
                    BlockPos candidateFloor = candidateFeet.below();
                    BlockState floorState = targetLevel.getBlockState(candidateFloor);
                    BlockState feetState = targetLevel.getBlockState(candidateFeet);
                    BlockState headState = targetLevel.getBlockState(candidateHead);
                    if (floorState.getFluidState().isEmpty()
                            && !floorState.getCollisionShape(targetLevel, candidateFloor).isEmpty()
                            && feetState.isAir() && headState.isAir()
                            && feetState.getFluidState().isEmpty() && headState.getFluidState().isEmpty()
                            && !isDangerousLandingBlock(floorState)) {
                        y = candidateY;
                        break;
                    }
                }
                if (y < 0) continue;
            } else {
                y = targetLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            }
            BlockPos feet = new BlockPos(x, y, z);
            BlockPos head = feet.above();
            BlockPos floorPos = feet.below();
            if (!border.isWithinBounds(feet)) continue;
            if (y <= targetLevel.getMinY() + 1 || y >= targetLevel.getMaxY() - 2) continue;

            BlockState floor = targetLevel.getBlockState(floorPos);
            BlockState feetState = targetLevel.getBlockState(feet);
            BlockState headState = targetLevel.getBlockState(head);
            if (!floor.getFluidState().isEmpty() || floor.getCollisionShape(targetLevel, floorPos).isEmpty()) continue;
            if (isDangerousLandingBlock(floor)) continue;
            if (!feetState.isAir() || !headState.isAir()) continue;
            if (!feetState.getFluidState().isEmpty() || !headState.getFluidState().isEmpty()) continue;

            boolean moved = player.teleportTo(targetLevel, x + 0.5, y, z + 0.5,
                    Set.<Relative>of(), player.getYRot(), player.getXRot(), true);
            if (moved) {
                player.sendSystemMessage(Component.literal("Randomly teleported to "
                        + targetLevel.dimension().identifier() + " at " + x + ", " + y + ", " + z + "."));
                return 1;
            }
        }

        source.sendFailure(Component.literal("Could not find a safe landing spot after " + maxAttempts + " attempts. Try /rtp again."));
        return 0;
    }

    private static boolean isDangerousLandingBlock(BlockState floor) {
        return floor.is(Blocks.CACTUS) || floor.is(Blocks.MAGMA_BLOCK) || floor.is(Blocks.CAMPFIRE)
                || floor.is(Blocks.SOUL_CAMPFIRE) || floor.is(Blocks.FIRE) || floor.is(Blocks.SOUL_FIRE)
                || floor.is(Blocks.WITHER_ROSE) || floor.is(Blocks.SWEET_BERRY_BUSH)
                || floor.is(Blocks.POWDER_SNOW);
    }

    private static int setHome(CommandSourceStack source, String name) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        if (!validName(name)) return invalidName(source);
        WayfinderStore store = WayfinderStore.get(source.getServer());
        store.homesFor(player.getUUID()).put(normalizeName(name), SavedPosition.from(player));
        WayfinderStore.save(source.getServer());
        player.sendSystemMessage(Component.literal("Home '" + normalizeName(name) + "' saved."));
        return 1;
    }

    private static int goHome(CommandSourceStack source, String name) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        SavedPosition position = WayfinderStore.get(source.getServer()).homesFor(player.getUUID()).get(normalizeName(name));
        if (position == null) {
            source.sendFailure(Component.literal("You do not have a home named '" + name + "'. Use /homes to see your homes."));
            return 0;
        }
        return teleportToSavedPosition(source, player, position, "home '" + normalizeName(name) + "'");
    }

    private static int listHomes(CommandSourceStack source) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        List<String> names = WayfinderStore.get(source.getServer()).homesFor(player.getUUID()).keySet().stream().sorted().toList();
        player.sendSystemMessage(Component.literal(names.isEmpty() ? "You have no homes. Use /sethome [name]." : "Your homes: " + String.join(", ", names)));
        return 1;
    }

    private static int deleteHome(CommandSourceStack source, String name) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        Map<String, SavedPosition> homes = WayfinderStore.get(source.getServer()).homesFor(player.getUUID());
        if (homes.remove(normalizeName(name)) == null) {
            source.sendFailure(Component.literal("No home named '" + name + "' was found."));
            return 0;
        }
        WayfinderStore.save(source.getServer());
        player.sendSystemMessage(Component.literal("Home '" + normalizeName(name) + "' deleted."));
        return 1;
    }

    private static int setSpot(CommandSourceStack source, String name) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        if (!validName(name)) return invalidName(source);
        WayfinderStore store = WayfinderStore.get(source.getServer());
        store.spotsFor(player.getUUID()).put(normalizeName(name), SavedPosition.from(player));
        WayfinderStore.save(source.getServer());
        player.sendSystemMessage(Component.literal("Spot '" + normalizeName(name) + "' saved. Use /spot " + normalizeName(name) + " to return."));
        return 1;
    }

    private static int goSpot(CommandSourceStack source, String name) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        SavedPosition position = WayfinderStore.get(source.getServer()).spotsFor(player.getUUID()).get(normalizeName(name));
        if (position == null) {
            source.sendFailure(Component.literal("No saved spot named '" + name + "'. Use /spots to list your spots."));
            return 0;
        }
        return teleportToSavedPosition(source, player, position, "spot '" + normalizeName(name) + "'");
    }

    private static int listSpots(CommandSourceStack source) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        List<String> names = WayfinderStore.get(source.getServer()).spotsFor(player.getUUID()).keySet().stream().sorted().toList();
        player.sendSystemMessage(Component.literal(names.isEmpty() ? "You have no saved spots. Use /setspot <name>." : "Your spots: " + String.join(", ", names)));
        return 1;
    }

    private static int deleteSpot(CommandSourceStack source, String name) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        Map<String, SavedPosition> spots = WayfinderStore.get(source.getServer()).spotsFor(player.getUUID());
        if (spots.remove(normalizeName(name)) == null) {
            source.sendFailure(Component.literal("No saved spot named '" + name + "' was found."));
            return 0;
        }
        WayfinderStore.save(source.getServer());
        player.sendSystemMessage(Component.literal("Spot '" + normalizeName(name) + "' deleted."));
        return 1;
    }

    private static int setSpawn(CommandSourceStack source) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        WayfinderStore.get(source.getServer()).spawn = SavedPosition.from(player);
        WayfinderStore.save(source.getServer());
        player.sendSystemMessage(Component.literal("Server spawn updated to your current location."));
        return 1;
    }

    private static int goSpawn(CommandSourceStack source) {
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;
        SavedPosition spawn = WayfinderStore.get(source.getServer()).spawn;
        if (spawn == null) {
            ServerLevel overworld = source.getServer().overworld();
            BlockPos pos = overworld.getRespawnData().pos();
            spawn = new SavedPosition(overworld.dimension().identifier().toString(),
                    pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
        }
        return teleportToSavedPosition(source, player, spawn, "spawn");
    }

    private static int requestTeleport(CommandSourceStack source, ServerPlayer namedPlayer, boolean askNamedPlayerToComeHere) {
        ServerPlayer sender = getPlayer(source);
        if (sender == null) return 0;
        if (sender.getUUID().equals(namedPlayer.getUUID())) {
            source.sendFailure(Component.literal("You cannot send a teleport request to yourself."));
            return 0;
        }

        ServerPlayer mover = askNamedPlayerToComeHere ? namedPlayer : sender;
        ServerPlayer destination = askNamedPlayerToComeHere ? sender : namedPlayer;
        // The named player is always the person who must accept the request.
        PENDING_REQUESTS.put(namedPlayer.getUUID(), new PendingRequest(mover.getUUID(), destination.getUUID(),
                sender.getUUID(), System.currentTimeMillis() + REQUEST_LIFETIME_MS));

        if (askNamedPlayerToComeHere) {
            namedPlayer.sendSystemMessage(Component.literal(sender.getName().getString()
                    + " wants you to teleport to them. Use /tpaccept or /tpdeny (expires in 60 seconds)."));
        } else {
            namedPlayer.sendSystemMessage(Component.literal(sender.getName().getString()
                    + " wants to teleport to you. Use /tpaccept or /tpdeny (expires in 60 seconds)."));
        }
        sender.sendSystemMessage(Component.literal("Teleport request sent to " + namedPlayer.getName().getString() + "."));
        return 1;
    }

    private static int acceptRequest(CommandSourceStack source) {
        ServerPlayer receiver = getPlayer(source);
        if (receiver == null) return 0;
        PendingRequest request = PENDING_REQUESTS.remove(receiver.getUUID());
        if (request == null) {
            source.sendFailure(Component.literal("You do not have a pending teleport request."));
            return 0;
        }
        if (System.currentTimeMillis() > request.expiresAt()) {
            source.sendFailure(Component.literal("That teleport request has expired."));
            return 0;
        }
        ServerPlayer mover = source.getServer().getPlayerList().getPlayer(request.mover());
        ServerPlayer destination = source.getServer().getPlayerList().getPlayer(request.destination());
        if (mover == null || destination == null) {
            source.sendFailure(Component.literal("A player in that teleport request is no longer online."));
            return 0;
        }
        boolean moved = mover.teleportTo(destination.level(), destination.getX(), destination.getY(), destination.getZ(),
                Set.<Relative>of(), destination.getYRot(), destination.getXRot(), true);
        if (!moved) {
            source.sendFailure(Component.literal("The teleport could not be completed."));
            return 0;
        }
        mover.sendSystemMessage(Component.literal("Teleport request accepted by " + receiver.getName().getString() + "."));
        if (!mover.getUUID().equals(receiver.getUUID())) {
            receiver.sendSystemMessage(Component.literal("Teleport request accepted."));
        }
        ServerPlayer requester = source.getServer().getPlayerList().getPlayer(request.requester());
        if (requester != null && !requester.getUUID().equals(receiver.getUUID()) && !requester.getUUID().equals(mover.getUUID())) {
            requester.sendSystemMessage(Component.literal("Your teleport request was accepted."));
        }
        return 1;
    }

    private static int denyRequest(CommandSourceStack source) {
        ServerPlayer receiver = getPlayer(source);
        if (receiver == null) return 0;
        PendingRequest request = PENDING_REQUESTS.remove(receiver.getUUID());
        if (request == null) {
            source.sendFailure(Component.literal("You do not have a pending teleport request."));
            return 0;
        }
        ServerPlayer requester = source.getServer().getPlayerList().getPlayer(request.requester());
        if (requester != null) requester.sendSystemMessage(Component.literal(receiver.getName().getString() + " denied your teleport request."));
        receiver.sendSystemMessage(Component.literal("Teleport request denied."));
        return 1;
    }

    private static int teleportToSavedPosition(CommandSourceStack source, ServerPlayer player,
                                               SavedPosition position, String label) {
        ResourceKey<Level> key = parseDimensionKey(position.dimension);
        ServerLevel target = key == null ? null : source.getServer().getLevel(key);
        if (target == null) {
            source.sendFailure(Component.literal("The saved dimension is not available on this server: " + position.dimension));
            return 0;
        }
        boolean moved = player.teleportTo(target, position.x, position.y, position.z,
                Set.<Relative>of(), position.yaw, position.pitch, true);
        if (!moved) {
            source.sendFailure(Component.literal("Could not teleport to " + label + "."));
            return 0;
        }
        player.sendSystemMessage(Component.literal("Teleported to " + label + "."));
        return 1;
    }

    private static ServerPlayer getPlayer(CommandSourceStack source) {
        try {
            return source.getPlayerOrException();
        } catch (Exception exception) {
            source.sendFailure(Component.literal("This command can only be used by a player."));
            return null;
        }
    }

    private static ResourceKey<Level> parseDimensionKey(String value) {
        try {
            String input = value.trim().toLowerCase(java.util.Locale.ROOT);
            if (input.indexOf(':') < 0) {
                input = switch (input) {
                    case "overworld" -> "minecraft:overworld";
                    case "nether" -> "minecraft:the_nether";
                    case "end" -> "minecraft:the_end";
                    default -> "minecraft:" + input;
                };
            }
            int colon = input.indexOf(':');
            String namespace = input.substring(0, colon);
            String path = input.substring(colon + 1);
            if (namespace.isBlank() || path.isBlank()) return null;
            Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
            return ResourceKey.create(Registries.DIMENSION, id);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_-]{1,24}");
    }

    private static String normalizeName(String name) {
        return name.toLowerCase(java.util.Locale.ROOT);
    }

    private static int invalidName(CommandSourceStack source) {
        source.sendFailure(Component.literal("Names must be 1-24 characters and use only letters, numbers, _ or -."));
        return 0;
    }

    private record PendingRequest(UUID mover, UUID destination, UUID requester, long expiresAt) { }
}
