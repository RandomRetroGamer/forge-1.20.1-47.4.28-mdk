package com.example.hunter;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HunterAuraEvents {
    private static final int TRAIL_PARTICLES_PER_STEP = 12;
    private static final int TRAIL_SMOKE_PARTICLES_PER_BLOCK = 1;
    private static final ParticleOptions BLACK_DUST =
        new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.BLACK_CONCRETE.defaultBlockState());
    private static final ParticleOptions TRAIL_SMOKE = ParticleTypes.LARGE_SMOKE;
    private static final Map<UUID, LastTrailPosition> LAST_TRAIL_POSITIONS = new HashMap<>();

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide
                || !(event.player instanceof ServerPlayer player)) {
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

        ServerLevel level = player.serverLevel();
        if (player.tickCount % 4 == 0) {
            spawnHunterParticles(player, level);
        }

        if (!HunterManager.appearsToEveryone(playerId)
                && HunterManager.chosenFor(playerId) == null) {
            if (LAST_TRAIL_POSITIONS.containsKey(playerId)) {
                clearTrail(player);
            }
            return;
        }

        if (player.onGround()) {
            BlockPos trailBlock = player.blockPosition().below();
            LastTrailPosition previous = LAST_TRAIL_POSITIONS.get(playerId);
            boolean enteredBlock = previous == null
                || !previous.dimension.equals(level.dimension())
                || !previous.block.equals(trailBlock);
            if (enteredBlock) {
                LAST_TRAIL_POSITIONS.put(playerId, new LastTrailPosition(level.dimension(), trailBlock.immutable()));
            }
            if (enteredBlock) {
                HunterTrailData trailData = HunterTrailData.get(level);
                int blockIndex = 0;
                for (int offsetX = -1; offsetX <= 2; offsetX++) {
                    for (int offsetZ = -1; offsetZ <= 2; offsetZ++) {
                        BlockPos trailPos = trailBlock.offset(offsetX, 0, offsetZ);
                        if (enteredBlock) {
                            int particleCount = TRAIL_PARTICLES_PER_STEP / 16
                                + (blockIndex < TRAIL_PARTICLES_PER_STEP % 16 ? 1 : 0);
                            sendTrail(player, level, BLACK_DUST,
                                trailPos.getX() + 0.5, trailPos.getY() + 1.02, trailPos.getZ() + 0.5,
                                particleCount, 0.3, 0.02, 0.3, 0.01);
                            sendTrail(player, level, TRAIL_SMOKE,
                                trailPos.getX() + 0.5, trailPos.getY() + 1.05, trailPos.getZ() + 0.5,
                                TRAIL_SMOKE_PARTICLES_PER_BLOCK, 0.2, 0.03, 0.2, 0.01);
                        }
                        trailData.blacken(level, trailPos, playerId);
                        blockIndex++;
                    }
                }
            }
        }
    }

    private static void spawnHunterParticles(ServerPlayer hunter, ServerLevel level) {
        double x = hunter.getX();
        double y = hunter.getY() + 0.9;
        double z = hunter.getZ();
        UUID chosenId = HunterManager.chosenFor(hunter.getUUID());

        if (HunterManager.appearsToEveryone(hunter.getUUID())) {
            level.sendParticles(BLACK_DUST, x, y, z, 3, 0.35, 0.65, 0.35, 0.01);
            return;
        }

        level.sendParticles(hunter, BLACK_DUST, false, x, y, z, 3, 0.35, 0.65, 0.35, 0.01);
        if (chosenId != null) {
            ServerPlayer chosen = hunter.server.getPlayerList().getPlayer(chosenId);
            if (chosen != null && chosen.serverLevel() == level) {
                level.sendParticles(chosen, BLACK_DUST, false, x, y, z, 3, 0.35, 0.65, 0.35, 0.01);
            }
        }
    }

    // ADD IT HERE
    private static void sendTrail(ServerPlayer hunter, ServerLevel level, ParticleOptions p,
            double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        if (HunterManager.appearsToEveryone(hunter.getUUID())) {
            level.sendParticles(p, x, y, z, count, dx, dy, dz, speed);
            return;
        }
        level.sendParticles(hunter, p, false, x, y, z, count, dx, dy, dz, speed);
        UUID chosenId = HunterManager.chosenFor(hunter.getUUID());
        if (chosenId != null) {
            ServerPlayer chosen = hunter.server.getPlayerList().getPlayer(chosenId);
            if (chosen != null && chosen.serverLevel() == level) {
                level.sendParticles(chosen, p, false, x, y, z, count, dx, dy, dz, speed);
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
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level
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
