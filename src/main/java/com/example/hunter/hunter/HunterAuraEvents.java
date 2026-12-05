package com.example.hunter;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
    private static final int TRAIL_PARTICLES_PER_STEP = 16;
    private static final ParticleOptions BLACK_DUST =
        new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.BLACK_CONCRETE.defaultBlockState());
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

        if (!HunterManager.appearsToEveryone(playerId)
                && HunterManager.chosenFor(playerId) == null) {
            if (LAST_TRAIL_POSITIONS.containsKey(playerId)) {
                clearTrail(player);
            }
            return;
        }

        ServerLevel level = player.serverLevel();
        if (player.onGround()) {
            BlockPos trailBlock = player.blockPosition().below();
            LastTrailPosition previous = LAST_TRAIL_POSITIONS.get(playerId);
            boolean enteredBlock = previous == null
                || !previous.dimension.equals(level.dimension())
                || !previous.block.equals(trailBlock);
            int lateralX;
            int lateralZ;
            if (enteredBlock) {
                if (previous != null && previous.dimension.equals(level.dimension())) {
                    int dx = trailBlock.getX() - previous.block.getX();
                    int dz = trailBlock.getZ() - previous.block.getZ();
                    if (Math.abs(dx) >= Math.abs(dz)) {
                        lateralX = 0;
                        lateralZ = 1;
                    } else {
                        lateralX = 1;
                        lateralZ = 0;
                    }
                } else {
                    Direction lateral = player.getDirection().getClockWise();
                    lateralX = lateral.getStepX();
                    lateralZ = lateral.getStepZ();
                }
                LAST_TRAIL_POSITIONS.put(playerId,
                    new LastTrailPosition(level.dimension(), trailBlock.immutable(), lateralX, lateralZ));
            } else {
                lateralX = previous.lateralX;
                lateralZ = previous.lateralZ;
            }
            if (enteredBlock || player.tickCount % 10 == 0) {
                HunterTrailData trailData = HunterTrailData.get(level);
                for (int width = -1; width <= 1; width++) {
                    BlockPos trailPos = trailBlock.offset(lateralX * width, 0, lateralZ * width);
                    if (enteredBlock) {
                        int particleCount = TRAIL_PARTICLES_PER_STEP / 3
                            + (width == 0 ? TRAIL_PARTICLES_PER_STEP % 3 : 0);
                        level.sendParticles(BLACK_DUST,
                            trailPos.getX() + 0.5, trailPos.getY() + 1.02, trailPos.getZ() + 0.5,
                            particleCount, 0.3, 0.02, 0.3, 0.01);
                    }
                    trailData.blacken(level, trailPos, playerId);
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
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) {
            HunterTrailData.get(level).restoreExpired(level);
        }
    }

    private record LastTrailPosition(ResourceKey<Level> dimension, BlockPos block,
            int lateralX, int lateralZ) {
    }

    private HunterAuraEvents() {
    }
}
