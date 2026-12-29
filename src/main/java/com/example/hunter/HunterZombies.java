package com.example.hunter;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

public final class HunterZombies {
    private static final String EXPIRES = "hunterZombieExpires";
    private static final double RANGE = 50.0;
    private static final int HORDE_SIZE = 20;

    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (event.getSource().getEntity() instanceof HunterZombie killer) killer.dismissHorde();
            else if (event.getSource().getEntity() == null && player.getKillCredit() instanceof HunterZombie killer) {
                killer.dismissHorde();
            }
        }
    }

    static void summon(ServerPlayer hunter) {
        ServerLevel level = hunter.level();
        var horde = new ArrayList<HunterZombie>(HORDE_SIZE);
        // Fill obstructed positions from two extra rings in the same server tick.
        for (int i = 0; i < HORDE_SIZE * 3 && horde.size() < HORDE_SIZE; i++) {
            double angle = 2 * Math.PI * i / HORDE_SIZE;
            int radius = 5 + 2 * (i / HORDE_SIZE);
            int x = hunter.getBlockX() + (int) Math.round(radius * Math.cos(angle));
            int z = hunter.getBlockZ() + (int) Math.round(radius * Math.sin(angle));
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos pos = spawnPosition(level, x, hunter.getBlockY(), z);
            if (pos == null) continue;
            HunterZombie zombie = HunterMod.HUNTER_ZOMBIE.get().create(level, EntitySpawnReason.EVENT);
            if (zombie == null) continue;
            zombie.snapTo(x + 0.5, pos.getY(), z + 0.5, 0, 0);
            if (!level.noCollision(zombie)) continue;
            zombie.setBaby(false);
            zombie.setPersistenceRequired();
            zombie.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.45D);
            zombie.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(RANGE);
            zombie.getPersistentData().putLong(EXPIRES, level.getGameTime() + 3 * 60 * 20);
            if (level.addFreshEntity(zombie)) {
                zombie.joinHorde(horde);
                acquireTarget(zombie, level);
            }
        }
        hunter.sendSystemMessage(Component.literal("Summoned " + horde.size() + " hunter zombies until a kill or 3 minutes."));
    }

    private static BlockPos spawnPosition(ServerLevel level, int x, int y, int z) {
        // Prefer the hunter's floor indoors and underground rather than the roof above it.
        for (int dy = 2; dy >= -3; dy--) {
            if (y + dy <= level.getMinY() || y + dy >= level.getMaxY()) continue;
            BlockPos pos = new BlockPos(x, y + dy, z);
            if (level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above())
                    && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                return pos;
            }
        }
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        return ground.getY() > level.getMinY() && ground.getY() < level.getMaxY() ? ground : null;
    }

    static void tick(HunterZombie zombie, ServerLevel level) {
        if (level.getGameTime() >= zombie.getPersistentData().getLongOr(EXPIRES, Long.MAX_VALUE)) {
            zombie.discard();
            return;
        }
        if (zombie.tickCount == 0 || (zombie.tickCount + zombie.getId()) % 5 == 0) {
            acquireTarget(zombie, level);
        }
    }

    private static void acquireTarget(HunterZombie zombie, ServerLevel level) {
        ServerPlayer nearest = null;
        double best = RANGE * RANGE;
        for (ServerPlayer player : level.players()) {
            double distance = zombie.distanceToSqr(player);
            if (distance < best && zombie.canAttack(player)) {
                nearest = player;
                best = distance;
            }
        }
        if (nearest != zombie.getTarget()) zombie.setTarget(nearest);
    }

    private HunterZombies() {}
}

