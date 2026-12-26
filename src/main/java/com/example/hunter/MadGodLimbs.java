package com.example.hunter;

import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class MadGodLimbs {
    private static final String KEY = "hunter:lost_limbs";
    private static final String[] PARTS = {"left arm", "right arm", "left leg", "right leg", "head"};
    private static final ParticleOptions BLOOD =
        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());

    public static int lost(Player player) {
        return player.getPersistentData().getIntOr(KEY, 0);
    }

    public static boolean missingArm(Player player, HumanoidArm arm) {
        return lost(player) >= (arm == HumanoidArm.LEFT ? 1 : 2);
    }

    public static boolean isDown(LivingEntity entity) {
        if (entity instanceof LimbTestPlayer target) return target.lost() >= 4 && target.isAlive();
        return entity instanceof Player player && lost(player) >= 4
            && player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    static void setLost(Player player, int count) {
        if (count == 0) player.getPersistentData().remove(KEY);
        else player.getPersistentData().putInt(KEY, count);
    }

    private static void updateVictim(LivingEntity victim, int count) {
        if (victim instanceof ServerPlayer player) {
            setLost(player, count);
            HunterNetwork.syncLimbs(player);
        } else if (victim instanceof LimbTestPlayer target) {
            target.setLost(count);
        }
    }

    @SubscribeEvent(priority = Priority.LOWEST)
    public static boolean onAttack(AttackEntityEvent event) {
        if (isDown(event.getEntity())) {
            return true;
        }
        if (!(event.getEntity() instanceof ServerPlayer hunter)
                || !(event.getTarget() instanceof LivingEntity victim)
                || !MadGodGrab.isHolding(hunter, victim) || !HunterManager.isHunter(hunter.getUUID())
                || !hunter.isAlive() || hunter.isSpectator() || !victim.isAlive()
                || hunter.level() != victim.level()) return false;

        int previous;
        if (victim instanceof ServerPlayer player) {
            if (player.isCreative() || player.isSpectator() || HunterManager.isHunter(player.getUUID())
                    || !player.canHarmPlayer(hunter)) return false;
            previous = lost(player);
        } else if (victim instanceof LimbTestPlayer target) {
            previous = target.lost();
        } else return false;

        // Replace the swing before vanilla applies damage, knockback, or weapon effects.
        if (previous >= PARTS.length) return true;
        hunter.resetAttackStrengthTicker();
        updateVictim(victim, previous + 1);
        victim.level().playSound(null, victim.blockPosition(), SoundEvents.PLAYER_HURT,
            SoundSource.PLAYERS, 1.0F, 0.8F);
        if (previous == 4) {
            victim.setLastHurtByPlayer(hunter, 100);
            victim.kill(hunter.level());
            if (victim.isAlive()) {
                // Another mod prevented death. Keep the finishing hit available.
                updateVictim(victim, 4);
                return true;
            }
        } else if (previous == 3) {
            victim.stopUsingItem();
            victim.stopRiding();
            if (victim instanceof ServerPlayer player && player.isSleeping()) player.stopSleepInBed(true, true);
        }
        hunter.sendSystemMessage(Component.literal(victim.getName().getString() + " lost their "
            + PARTS[previous] + "."), true);
        if (victim instanceof ServerPlayer player) {
            player.sendSystemMessage(Component.literal("You lost your " + PARTS[previous] + "."), true);
        }
        return true;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent.Pre event) {
        Player player = event.player();
        if (lost(player) < 4) return;
        if (!isDown(player)) {
            if (player.getForcedPose() == Pose.SWIMMING) player.setForcedPose(null);
            return;
        }
        player.setForcedPose(Pose.SWIMMING);
        player.setSprinting(false);
        if (player.isPassenger()) player.stopRiding();
        if (player.isFallFlying()) player.stopFallFlying();
        // Still let gravity settle the player onto the floor when the grab ends.
        player.setDeltaMovement(0, Math.min(0, player.getDeltaMovement().y), 0);
    }

    @SubscribeEvent
    public static void onBleeding(LivingEvent.LivingTickEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || !victim.isAlive() || victim.tickCount % 2 != 0) return;
        int count = victim instanceof ServerPlayer player ? lost(player)
            : victim instanceof LimbTestPlayer target ? target.lost() : 0;
        if (count <= 0) return;

        // Coordinates relative to the body: X to the left, Y up, Z forward.
        boolean prone = victim.getPose() == Pose.SWIMMING;
        double[][] wounds = {{0.32, 1.35}, {-0.32, 1.35}, {0.12, 0.72}, {-0.12, 0.72}};
        double yaw = Math.toRadians(victim.yBodyRot);
        double leftX = Math.cos(yaw);
        double leftZ = Math.sin(yaw);
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        for (int i = 0; i < Math.min(count, wounds.length); i++) {
            double side = wounds[i][0];
            double height = wounds[i][1];
            double forward = prone ? height - 0.9 : 0;
            double x = victim.getX() + leftX * side + forwardX * forward;
            double y = victim.getY() + (prone ? 0.35 : height);
            double z = victim.getZ() + leftZ * side + forwardZ * forward;
            for (int drop = 0; drop < 2; drop++) {
                double vx = (level.getRandom().nextDouble() - 0.5) * 0.04;
                double vz = (level.getRandom().nextDouble() - 0.5) * 0.04;
                level.sendParticles(BLOOD, x, y, z, 0, vx, -0.12, vz, 1.0);
            }
        }
    }

    @SubscribeEvent
    public static boolean onInteract(PlayerInteractEvent.EntityInteractSpecific event) {
        return cannotInteract(event.getEntity());
    }

    @SubscribeEvent
    public static boolean onInteract(PlayerInteractEvent.RightClickBlock event) {
        return cannotInteract(event.getEntity());
    }

    @SubscribeEvent
    public static boolean onInteract(PlayerInteractEvent.RightClickItem event) {
        return cannotInteract(event.getEntity());
    }

    @SubscribeEvent
    public static boolean onInteract(PlayerInteractEvent.LeftClickBlock event) {
        return cannotInteract(event.getEntity());
    }

    private static boolean cannotInteract(Player player) {
        return isDown(player) || HunterPossession.isPossessed(player.getUUID())
            || (player instanceof ServerPlayer && BloodCurse.isCursed(player.getUUID()));
    }

    @SubscribeEvent
    public static boolean onBreak(BlockEvent.BreakEvent event) {
        return isDown(event.getPlayer());
    }

    @SubscribeEvent
    public static void onTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer target
                && lost(target) != 0) HunterNetwork.sendLimbs(viewer, target);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) HunterNetwork.sendLimbs(player, player);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) HunterNetwork.sendLimbs(player, player);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        // Ordinary Forge entity data survives logout, but not a new player instance.
        setLost(event.getEntity(), event.isWasDeath() ? 0 : lost(event.getOriginal()));
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) HunterNetwork.syncLimbs(player);
    }

    private MadGodLimbs() {}
}
