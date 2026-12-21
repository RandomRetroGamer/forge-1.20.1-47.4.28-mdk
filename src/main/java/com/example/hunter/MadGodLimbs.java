package com.example.hunter;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class MadGodLimbs {
    private static final String KEY = "hunter:lost_limbs";
    private static final String[] PARTS = {"left arm", "right arm", "left leg", "right leg", "head"};

    public static int lost(Player player) {
        return player.getPersistentData().getInt(KEY);
    }

    public static boolean missingArm(Player player, HumanoidArm arm) {
        return lost(player) >= (arm == HumanoidArm.LEFT ? 1 : 2);
    }

    public static boolean isDown(Player player) {
        return lost(player) >= 4 && player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    static void setLost(Player player, int count) {
        if (count == 0) player.getPersistentData().remove(KEY);
        else player.getPersistentData().putInt(KEY, count);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttack(AttackEntityEvent event) {
        if (isDown(event.getEntity())) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer hunter)
                || !(event.getTarget() instanceof ServerPlayer victim)
                || !MadGodGrab.isHolding(hunter, victim) || !HunterManager.isHunter(hunter.getUUID())
                || !hunter.isAlive() || hunter.isSpectator() || !victim.isAlive()
                || victim.isCreative() || victim.isSpectator() || HunterManager.isHunter(victim.getUUID())
                || hunter.level() != victim.level() || !victim.canHarmPlayer(hunter)) return;

        // Replace the swing before vanilla applies damage, knockback, or weapon effects.
        event.setCanceled(true);
        int previous = lost(victim);
        if (previous >= PARTS.length) return;
        hunter.resetAttackStrengthTicker();
        setLost(victim, previous + 1);
        HunterNetwork.syncLimbs(victim);
        victim.level().playSound(null, victim.blockPosition(), SoundEvents.PLAYER_HURT,
            SoundSource.PLAYERS, 1.0F, 0.8F);
        if (previous == 4) {
            victim.setLastHurtByPlayer(hunter);
            victim.kill();
            if (victim.isAlive()) {
                // Another mod prevented death. Keep the finishing hit available.
                setLost(victim, 4);
                HunterNetwork.syncLimbs(victim);
                return;
            }
        } else if (previous == 3) {
            victim.stopUsingItem();
            victim.stopRiding();
            if (victim.isSleeping()) victim.stopSleepInBed(true, true);
        }
        hunter.displayClientMessage(Component.literal(victim.getScoreboardName() + " lost their "
            + PARTS[previous] + "."), true);
        victim.displayClientMessage(Component.literal("You lost your " + PARTS[previous] + "."), true);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.START || lost(player) < 4) return;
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
    public static void onInteract(PlayerInteractEvent event) {
        if (event.isCancelable() && isDown(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (isDown(event.getPlayer())) event.setCanceled(true);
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
