package com.example.hunter;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class BloodCurse {
    static final int COST = 200;
    private static final float MIN_HIT_DAMAGE = 5.0F;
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

    private static boolean canStart(ServerPlayer caster, ServerPlayer player) {
        if (!eligible(player) || MadGodLimbs.isDown(player) || isCursed(player.getUUID())) {
            caster.sendSystemMessage(Component.literal(
                "Choose a living, uncursed Survival or Adventure player who isn't a Hunter or possessed."));
            return false;
        }
        if (!caster.server.isPvpAllowed()) {
            caster.sendSystemMessage(Component.literal("Blood Curse requires PvP."));
            return false;
        }
        return true;
    }

    static boolean startTest(ServerPlayer tester, ServerPlayer player) {
        if (tester == player) {
            tester.sendSystemMessage(Component.literal("Choose another player to hunt you."));
            return false;
        }
        if (!canStart(tester, player)) return false;
        if (!eligible(tester)) {
            tester.sendSystemMessage(Component.literal(
                "To be hunted, you must be alive in Survival or Adventure, not a Hunter or possessed."));
            return false;
        }
        if (!tester.canHarmPlayer(player)) {
            tester.sendSystemMessage(Component.literal("Your team rules prevent PvP with that player."));
            return false;
        }
        if (tester.serverLevel() != player.serverLevel() || !player.hasLineOfSight(tester)) {
            tester.sendSystemMessage(Component.literal("Stand in sight of that player in the same dimension."));
            return false;
        }
        start(tester, player, tester);
        tester.sendSystemMessage(Component.literal("Blood Curse test: " + player.getScoreboardName()
            + " is hunting you for up to " + SECONDS + " seconds. No anger spent."));
        return true;
    }

    static void cast(ServerPlayer hunter, ServerPlayer player) {
        if (!HunterManager.isHunter(hunter.getUUID()) || !canStart(hunter, player)) return;
        ServerPlayer quarry = null;
        double best = Double.POSITIVE_INFINITY;
        for (ServerPlayer other : player.serverLevel().players()) {
            if (other == player || !eligible(other) || !other.canHarmPlayer(player)) continue;
            double distance = player.distanceToSqr(other);
            if (distance <= best && player.hasLineOfSight(other)) {
                quarry = other;
                best = distance;
            }
        }
        if (quarry == null) {
            hunter.sendSystemMessage(Component.literal("That player cannot see an eligible PvP target. No anger spent."));
            return;
        }
        if (!AngerData.get(hunter.server).trySpend(COST)) {
            hunter.sendSystemMessage(Component.literal("Blood Curse needs " + COST + " anger points."));
            return;
        }

        start(hunter, player, quarry);
        hunter.sendSystemMessage(Component.literal("Blood Curse: " + player.getScoreboardName()
            + " is hunting " + quarry.getScoreboardName() + " for " + COST + " anger points."));
    }

    private static void start(ServerPlayer caster, ServerPlayer player, ServerPlayer quarry) {
        long deadline = caster.server.overworld().getGameTime() + SECONDS * 20L;
        ACTIVE.put(player.getUUID(), new Curse(caster.getUUID(), quarry.getUUID(), deadline));
        player.stopRiding();
        player.stopUsingItem();
        if (player.isSleeping()) player.stopSleepInBed(true, true);
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        HunterNetwork.sendBloodCurse(player, quarry);
        player.sendSystemMessage(Component.literal("Blood Curse! Voice chat is silenced. Hunt "
            + quarry.getScoreboardName() + " until they die or " + SECONDS + " seconds pass."));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        ACTIVE.forEach((id, curse) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            ServerPlayer quarry = server.getPlayerList().getPlayer(curse.quarry());
            if (now >= curse.deadline() || !eligible(player) || MadGodLimbs.isDown(player) || !eligible(quarry)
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
    public static void onMeleeDamage(LivingDamageEvent event) {
        // Apply the floor after armor, without reviving fully blocked or absorbed hits.
        if (event.getAmount() <= 0 || !event.getSource().is(DamageTypes.PLAYER_ATTACK)
                || !(event.getSource().getDirectEntity() instanceof ServerPlayer attacker)) return;
        Curse curse = ACTIVE.get(attacker.getUUID());
        if (curse != null && curse.quarry().equals(event.getEntity().getUUID())) {
            event.setAmount(Math.max(MIN_HIT_DAMAGE, event.getAmount()));
        }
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
