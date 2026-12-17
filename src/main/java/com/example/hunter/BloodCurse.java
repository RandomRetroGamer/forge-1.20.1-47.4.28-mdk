package com.example.hunter;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class BloodCurse {
    static final int COST = 200;
    static final int RANGE = 16;
    static final int SECONDS = 60;

    // Only the server thread changes sessions. Voice chat reads membership on its own thread.
    private static final Map<UUID, Curse> ACTIVE = new ConcurrentHashMap<>();
    private record Curse(UUID caster, UUID quarry, long deadline) {}

    static boolean isCursed(UUID player) {
        return ACTIVE.containsKey(player);
    }

    private static boolean eligible(ServerPlayer player) {
        return player != null && !(player instanceof FakePlayer) && player.isAlive()
            && !player.isRemoved() && !player.isSpectator() && !player.isCreative()
            && !HunterManager.isHunter(player.getUUID()) && !HunterPossession.isPossessed(player.getUUID());
    }

    static void cast(ServerPlayer hunter, ServerPlayer player) {
        if (!HunterManager.isHunter(hunter.getUUID())) return;
        if (!eligible(player) || isCursed(player.getUUID())) {
            hunter.sendSystemMessage(Component.literal("Choose a living, uncursed player who isn't a Hunter or possessed."));
            return;
        }
        if (!hunter.server.isPvpAllowed()) {
            hunter.sendSystemMessage(Component.literal("Blood Curse requires PvP."));
            return;
        }
        ServerPlayer quarry = null;
        double best = RANGE * RANGE;
        for (ServerPlayer other : player.serverLevel().players()) {
            if (other == player || !eligible(other) || !other.canHarmPlayer(player)) continue;
            double distance = player.distanceToSqr(other);
            if (distance <= best && player.hasLineOfSight(other)) {
                quarry = other;
                best = distance;
            }
        }
        if (quarry == null) {
            hunter.sendSystemMessage(Component.literal("No visible PvP target within " + RANGE
                + " blocks of that player. No anger spent."));
            return;
        }
        if (!AngerData.get(hunter.server).trySpend(COST)) {
            hunter.sendSystemMessage(Component.literal("Blood Curse needs " + COST + " anger points."));
            return;
        }

        long deadline = hunter.server.overworld().getGameTime() + SECONDS * 20L;
        ACTIVE.put(player.getUUID(), new Curse(hunter.getUUID(), quarry.getUUID(), deadline));
        player.stopRiding();
        player.stopUsingItem();
        if (player.isSleeping()) player.stopSleepInBed(true, true);
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        HunterNetwork.sendBloodCurse(player, quarry);
        player.sendSystemMessage(Component.literal("Blood Curse! Voice chat is silenced. Hunt "
            + quarry.getScoreboardName() + " until they die or " + SECONDS + " seconds pass."));
        hunter.sendSystemMessage(Component.literal("Blood Curse: " + player.getScoreboardName()
            + " is hunting " + quarry.getScoreboardName() + " for " + COST + " anger points."));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        ACTIVE.forEach((id, curse) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            ServerPlayer quarry = server.getPlayerList().getPlayer(curse.quarry());
            if (now >= curse.deadline() || !eligible(player) || !eligible(quarry)
                    || player.serverLevel() != quarry.serverLevel() || !quarry.canHarmPlayer(player)) {
                finish(server, id, curse);
                return;
            }
            long remaining = curse.deadline() - now;
            // Beyond tracking range the client may no longer have the quarry's entity.
            if (remaining % 10 == 0 && player.distanceToSqr(quarry) > 32 * 32) {
                HunterNetwork.sendBloodCurse(player, quarry);
            }
            if (remaining % 20 == 0) {
                player.displayClientMessage(Component.literal("Blood Curse | " + quarry.getScoreboardName()
                    + " | " + remaining / 20 + "s | Voice silenced"), true);
            }
            // Client input steers the chase; only the server decides when a hit is legal.
            if (player.getAttackStrengthScale(0.5F) >= 1.0F && player.canReach(quarry, 0)
                    && player.hasLineOfSight(quarry)) {
                player.attack(quarry);
                player.swing(InteractionHand.MAIN_HAND, true);
                if (!player.isAlive() || !quarry.isAlive()) finish(server, id, curse);
            }
        });
    }

    private static void finish(MinecraftServer server, UUID id, Curse curse) {
        if (!ACTIVE.remove(id, curse)) return;
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null && !player.hasDisconnected()) {
            HunterNetwork.sendBloodCurse(player, null);
            player.displayClientMessage(Component.literal("Blood Curse lifted. Voice restored."), true);
        }
        ServerPlayer hunter = server.getPlayerList().getPlayer(curse.caster());
        if (hunter != null) hunter.sendSystemMessage(Component.literal("Blood Curse ended for "
            + (player == null ? "a disconnected player" : player.getScoreboardName()) + "."));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer leaving)) return;
        ACTIVE.forEach((id, curse) -> {
            if (id.equals(leaving.getUUID()) || curse.quarry().equals(leaving.getUUID())) {
                finish(leaving.server, id, curse);
            }
        });
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Curse curse = ACTIVE.get(player.getUUID());
        if (curse != null && !curse.quarry().equals(event.getTarget().getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent event) {
        if (event.isCancelable() && event.getEntity() instanceof ServerPlayer player
                && isCursed(player.getUUID())) event.setCanceled(true);
    }

    private BloodCurse() {}
}
