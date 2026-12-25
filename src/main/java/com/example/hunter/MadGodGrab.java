package com.example.hunter;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

final class MadGodGrab {
    private static final Map<UUID, Entity> HELD = new HashMap<>();
    private static final Map<Entity, Integer> THROWN = new HashMap<>();
    private static final double FORCE = 3.0;
    private static boolean enabled = false;

    static boolean isEnabled() {
        return enabled;
    }

    static void setEnabled(boolean value) {
        enabled = value;
        if (!enabled) {
            HELD.clear();
            THROWN.clear();
        }
    }

    static boolean isThrown(Entity entity) {
        return THROWN.containsKey(entity);
    }

    static boolean isHolding(Entity hunter, Entity target) {
        return HELD.get(hunter.getUUID()) == target;
    }

    static void disconnect(ServerPlayer player) {
        HELD.remove(player.getUUID());
        HELD.values().remove(player);
        THROWN.remove(player);
    }

    static void resetSession() {
        setEnabled(false);
    }

    static void activate(ServerPlayer player) {
        if (!enabled || !player.isAlive() || !HunterManager.isHunter(player.getUUID())) return;
        Entity held = HELD.remove(player.getUUID());
        if (held != null && held.isAlive() && held.level() == player.level()) {
            // A limbless victim is put down, not launched into a wall.
            if (held instanceof LivingEntity victim && MadGodLimbs.isDown(victim)) {
                held.setOnGround(false);
                held.setDeltaMovement(0, -0.08D, 0);
                held.syncVelocity = true;
                return;
            }
            held.setDeltaMovement(player.getLookAngle().scale(FORCE));
            held.syncVelocity = true;
            THROWN.put(held, 100);
            return;
        }
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(8));
        Vec3 blockHit = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, player)).getLocation();
        double best = start.distanceToSqr(blockHit);
        Entity target = null;
        for (Entity candidate : player.level().getEntities(player, player.getBoundingBox().expandTowards(
                player.getLookAngle().scale(8)).inflate(1),
                e -> e.isAlive() && (e instanceof Mob || e.isPickable()))) {
            var hit = candidate.getBoundingBox().inflate(0.3).clip(start, end);
            if (hit.isPresent() && start.distanceToSqr(hit.get()) < best && !HELD.containsValue(candidate)) {
                best = start.distanceToSqr(hit.get());
                target = candidate;
            }
        }
        if (target != null) {
            target.stopRiding();
            HELD.put(player.getUUID(), target);
            THROWN.remove(target);
        }
    }

    static void tick(MinecraftServer server) {
        if (!enabled) return;
        Iterator<Map.Entry<UUID, Entity>> heldIt = HELD.entrySet().iterator();
        while (heldIt.hasNext()) {
            var entry = heldIt.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Entity target = entry.getValue();
            if (player == null || !player.isAlive() || !HunterManager.isHunter(entry.getKey())
                    || !target.isAlive() || target.level() != player.level()) {
                heldIt.remove();
                continue;
            }
            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getLookAngle();
            Vec3 position = eye.add(look.scale(2.5)).subtract(0, target.getBbHeight() / 2, 0);
            if (target instanceof ServerPlayer || target instanceof LimbTestPlayer) {
                // Looking down at a prone player must not drag their hitbox through the floor.
                double reach = 2.5;
                while (!target.level().noCollision(target, target.getBoundingBox().move(position.subtract(target.position())))
                        && reach > 0.5) {
                    reach -= 0.125;
                    position = eye.add(look.scale(reach)).subtract(0, target.getBbHeight() / 2, 0);
                }
                if (reach <= 0.5) continue;
            }
            target.teleportTo(position.x, position.y, position.z);
            target.setDeltaMovement(Vec3.ZERO);
            target.fallDistance = 0;
            target.syncVelocity = true;
        }
        Iterator<Map.Entry<Entity, Integer>> thrownIt = THROWN.entrySet().iterator();
        while (thrownIt.hasNext()) {
            var entry = thrownIt.next();
            Entity target = entry.getKey();
            if (!target.isAlive() || entry.getValue() <= 0) {
                thrownIt.remove();
            } else if (target.horizontalCollision) {
                if (target instanceof LivingEntity living) {
                    living.hurt(target.damageSources().generic(), (float) (FORCE * 12));
                }
                thrownIt.remove();
            } else if (target.onGround()) {
                thrownIt.remove();
            } else {
                entry.setValue(entry.getValue() - 1);
            }
        }
    }

    private MadGodGrab() {}
}
