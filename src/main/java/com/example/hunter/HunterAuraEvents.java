package com.example.hunter;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class HunterAuraEvents {
    private static final Map<UUID, LastTrailPosition> LAST_TRAIL_POSITIONS = new HashMap<>();

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent.Post event) {
        if (event.player().level().isClientSide()
                || !(event.player() instanceof ServerPlayer player)) {
            return;
        }

        UUID playerId = player.getUUID();
        if (!HunterManager.isHunter(playerId)) {
            LAST_TRAIL_POSITIONS.remove(playerId);
            return;
        }

        if (HunterPossession.isPossessing(playerId)) {
            if (LAST_TRAIL_POSITIONS.containsKey(playerId)) clearTrail(player);
            return;
        }

        if (!HunterManager.appearsToEveryone(playerId)
                && HunterManager.chosenFor(playerId) == null) {
            if (LAST_TRAIL_POSITIONS.containsKey(playerId)) {
                clearTrail(player);
            }
            return;
        }

        if (player.onGround()) {
            ServerLevel level = player.level();
            BlockPos trailBlock = player.blockPosition().below();
            LastTrailPosition previous = LAST_TRAIL_POSITIONS.get(playerId);
            boolean enteredBlock = previous == null
                || !previous.dimension.equals(level.dimension())
                || !previous.block.equals(trailBlock);
            if (enteredBlock) {
                LAST_TRAIL_POSITIONS.put(playerId, new LastTrailPosition(level.dimension(), trailBlock.immutable()));
                HunterTrailData trailData = HunterTrailData.get(level);
                for (int offsetX = -1; offsetX <= 2; offsetX++) {
                    for (int offsetZ = -1; offsetZ <= 2; offsetZ++) {
                        BlockPos trailPos = trailBlock.offset(offsetX, 0, offsetZ);
                        trailData.blacken(level, trailPos, playerId);
                    }
                }
            }
        }
    }

    public static void clearTrail(ServerPlayer hunter) {
        LAST_TRAIL_POSITIONS.remove(hunter.getUUID());
        HunterTrailData.clearHunterTrail(hunter);
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_TRAIL_POSITIONS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent.Post event) {
        if (event.level() instanceof ServerLevel level
                && level.getGameTime() % 10 == 0) {
            HunterTrailData trail = HunterTrailData.get(level);
            trail.growCracks(level);
            trail.restoreExpired(level);
        }
    }

    private record LastTrailPosition(ResourceKey<Level> dimension, BlockPos block) {
    }

    private HunterAuraEvents() {
    }
}
