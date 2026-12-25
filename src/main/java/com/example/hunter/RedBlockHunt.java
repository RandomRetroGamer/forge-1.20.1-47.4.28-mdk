package com.example.hunter;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class RedBlockHunt {
    private static final int RADIUS = 50;
    private static final int SECONDS = 30;
    private static final int REWARD = 100;
    private static final Map<UUID, Hunt> ACTIVE = new HashMap<>();

    private record Hunt(UUID hunter, UUID target, ServerLevel level, BlockPos marker, long deadline) {}

    static void start(ServerPlayer hunter, ServerPlayer target) {
        if (target == hunter) {
            hunter.sendSystemMessage(Component.literal("That player is not available for a hunt."));
            return;
        }
        begin(hunter, target);
    }

    static boolean startSelfTest(ServerPlayer hunter) {
        return begin(hunter, hunter);
    }

    private static boolean begin(ServerPlayer hunter, ServerPlayer target) {
        if (target == null || !target.isAlive() || target.isSpectator()) {
            hunter.sendSystemMessage(Component.literal("That player is not available for a hunt."));
            return false;
        }
        if (ACTIVE.containsKey(target.getUUID())) {
            hunter.sendSystemMessage(Component.literal("That player already has a Red Block Hunt."));
            return false;
        }
        ServerLevel level = target.level();
        BlockPos marker = findMarker(target);
        if (marker == null || !level.setBlockAndUpdate(marker, HunterMod.HUNT_MARKER.get().defaultBlockState())) {
            hunter.sendSystemMessage(Component.literal("No suitable spot near that player. No hunt started."));
            return false;
        }
        ACTIVE.put(target.getUUID(), new Hunt(hunter.getUUID(), target.getUUID(), level, marker,
            level.getGameTime() + SECONDS * 20));
        level.scheduleTick(marker, HunterMod.HUNT_MARKER.get(), SECONDS * 20 + 1);
        target.sendSystemMessage(Component.literal("Red Block Hunt! Find and click the glowing red block within "
            + RADIUS + " blocks of here. You have " + SECONDS + " seconds."));
        if (hunter != target) {
            hunter.sendSystemMessage(Component.literal("Red Block Hunt started for " + target.getScoreboardName() + "."));
        }
        return true;
    }

    // Follow walkable ground toward random offsets rather than picking a cave or rooftop through a wall.
    private static BlockPos findMarker(ServerPlayer target) {
        ServerLevel level = target.level();
        BlockPos origin = target.blockPosition();
        RandomSource random = target.getRandom();
        BlockPos fallback = null;
        int fallbackCount = 0;
        for (int attempt = 0; attempt < 64; attempt++) {
            int dx = random.nextInt(2 * RADIUS + 1) - RADIUS;
            int dz = random.nextInt(2 * RADIUS + 1) - RADIUS;
            if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
            BlockPos pos = origin;
            while (dx != 0 || dz != 0) {
                boolean stepX = random.nextInt(Math.abs(dx) + Math.abs(dz)) < Math.abs(dx);
                int x = stepX ? Integer.signum(dx) : 0;
                int z = stepX ? 0 : Integer.signum(dz);
                BlockPos next = pos.offset(x, 0, z);
                if (!isLoaded(level, next) || !level.getWorldBorder().isWithinBounds(next)) break;
                if (!canStand(level, next)) {
                    if (level.isEmptyBlock(pos.above(2)) && canStand(level, next.above())) {
                        next = next.above();
                    } else if (level.isEmptyBlock(next.above()) && canStand(level, next.below())) {
                        next = next.below();
                    } else {
                        break;
                    }
                }
                pos = next;
                dx -= x;
                dz -= z;
            }
            double distance = Vec3.atCenterOf(pos).distanceToSqr(target.position());
            if (!pos.equals(origin) && distance <= RADIUS * RADIUS
                    && level.getEntities(null, new AABB(pos)).isEmpty()) {
                // Prefer the sampled destination; a wall encountered early otherwise
                // makes the first nearby obstruction disproportionately likely.
                if (dx == 0 && dz == 0) return pos;
                if (random.nextInt(++fallbackCount) == 0) fallback = pos;
            }
        }
        return fallback;
    }

    private static boolean isLoaded(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static boolean canStand(ServerLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos.above()) && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above())
            && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    static boolean hasMarker(ServerLevel level, BlockPos pos) {
        return ACTIVE.values().stream().anyMatch(hunt -> hunt.level == level && hunt.marker.equals(pos));
    }

    @SubscribeEvent
    public static boolean rightClick(PlayerInteractEvent.RightClickBlock event) {
        if (handleClick(event.getEntity(), event.getPos())) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            return true;
        }
        return false;
    }

    @SubscribeEvent
    public static boolean leftClick(PlayerInteractEvent.LeftClickBlock event) {
        return handleClick(event.getEntity(), event.getPos());
    }

    private static boolean handleClick(net.minecraft.world.entity.player.Player actor, BlockPos pos) {
        if (!(actor instanceof ServerPlayer player)
                || !player.level().getBlockState(pos).is(HunterMod.HUNT_MARKER.get())) return false;
        Hunt hunt = ACTIVE.get(player.getUUID());
        if (hunt != null && hunt.level == player.level() && hunt.marker.equals(pos)
                && !player.isSpectator() && player.isAlive() && player.isWithinBlockInteractionRange(hunt.marker, 0)) {
            ACTIVE.remove(hunt.target);
            finish(hunt, hunt.level.getGameTime() >= hunt.deadline ? Outcome.TIMEOUT : Outcome.FOUND);
        }
        return true;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent.Post event) {
        MinecraftServer server = event.server();
        Iterator<Hunt> hunts = ACTIVE.values().iterator();
        while (hunts.hasNext()) {
            Hunt hunt = hunts.next();
            ServerPlayer target = server.getPlayerList().getPlayer(hunt.target);
            long remaining = hunt.deadline - hunt.level.getGameTime();
            Outcome outcome;
            if (target == null || target.level() != hunt.level || !target.isAlive() || target.isSpectator()
                    || server.getPlayerList().getPlayer(hunt.hunter) == null || !HunterManager.isHunter(hunt.hunter)
                    || (isLoaded(hunt.level, hunt.marker)
                        && !hunt.level.getBlockState(hunt.marker).is(HunterMod.HUNT_MARKER.get()))) {
                outcome = Outcome.CANCELLED;
            } else if (remaining <= 0) {
                outcome = Outcome.TIMEOUT;
            } else {
                if (remaining % 20 == 0) {
                    target.sendSystemMessage(Component.literal("Find the glowing red block: " + remaining / 20 + "s"), true);
                }
                continue;
            }
            hunts.remove();
            finish(hunt, outcome);
        }
    }

    private enum Outcome { FOUND, TIMEOUT, CANCELLED }

    private static void finish(Hunt hunt, Outcome outcome) {
        if (isLoaded(hunt.level, hunt.marker) && hunt.level.getBlockState(hunt.marker).is(HunterMod.HUNT_MARKER.get())) {
            hunt.level.removeBlock(hunt.marker, false);
        }
        MinecraftServer server = hunt.level.getServer();
        ServerPlayer target = server.getPlayerList().getPlayer(hunt.target);
        ServerPlayer hunter = server.getPlayerList().getPlayer(hunt.hunter);
        String name = target != null ? target.getScoreboardName() : "The player";
        String message = switch (outcome) {
            case FOUND -> name + " found the red block in time!";
            case TIMEOUT -> {
                if (hunt.target.equals(hunt.hunter)) yield "Red Block Hunt test timed out. No points awarded.";
                AngerData.get(server).add(REWARD);
                yield name + " ran out of time. Hunter anger +" + REWARD + ".";
            }
            case CANCELLED -> "Red Block Hunt cancelled. No points awarded.";
        };
        if (hunter != null && hunter != target) hunter.sendSystemMessage(Component.literal(message));
        if (target != null) target.sendSystemMessage(Component.literal(message));
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        ACTIVE.values().forEach(hunt -> finish(hunt, Outcome.CANCELLED));
        ACTIVE.clear();
    }
}
