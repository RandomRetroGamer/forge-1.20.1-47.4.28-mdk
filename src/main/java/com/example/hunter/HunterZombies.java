package com.example.hunter;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.levelgen.Heightmap;

public final class HunterZombies {
    private static final String EXPIRES = "hunterZombieExpires";
    private static final double RANGE = 50.0;

    static void summon(ServerPlayer hunter) {
        ServerLevel level = hunter.level();
        int spawned = 0;
        for (int i = 0; i < 20; i++) {
            double angle = 2 * Math.PI * i / 20;
            int x = hunter.getBlockX() + (int) Math.round(5 * Math.cos(angle));
            int z = hunter.getBlockZ() + (int) Math.round(5 * Math.sin(angle));
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            Zombie zombie = HunterMod.HUNTER_ZOMBIE.get().create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            if (zombie == null) continue;
            zombie.snapTo(x + 0.5, pos.getY(), z + 0.5, 0, 0);
            if (!level.noCollision(zombie)) continue;
            zombie.setBaby(false);
            zombie.setPersistenceRequired();
            zombie.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.45D);
            zombie.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(RANGE);
            zombie.getPersistentData().putLong(EXPIRES, level.getGameTime() + 3 * 60 * 20);
            if (level.addFreshEntity(zombie)) spawned++;
        }
        hunter.sendSystemMessage(Component.literal("Summoned " + spawned + " hunter zombies for 3 minutes."));
    }

    static void tick(HunterZombie zombie, ServerLevel level) {
        if (!zombie.getPersistentData().contains(EXPIRES)) return;
        if (level.getGameTime() >= zombie.getPersistentData().getLongOr(EXPIRES, 0L)) {
            zombie.discard();
            return;
        }
        if ((zombie.tickCount + zombie.getId()) % 20 == 0) {
            ServerPlayer nearest = null;
            double best = RANGE * RANGE;
            for (ServerPlayer player : level.players()) {
                double distance = zombie.distanceToSqr(player);
                if (distance < best && player.isAlive() && !player.isSpectator() && !player.isCreative()
                        && !HunterManager.isHunter(player.getUUID())) {
                    nearest = player;
                    best = distance;
                }
            }
            if (nearest != zombie.getTarget()) zombie.setTarget(nearest);
        }
    }

    private HunterZombies() {}
}

