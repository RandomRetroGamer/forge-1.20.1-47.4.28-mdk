package com.example.hunter;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HunterPossession {
    public static final int COST = 50;
    public static final int MAX_TICKS = 20 * 30;

    // Voice-chat callbacks may run independently of the Minecraft server tick.
    private static final Map<UUID, Session> BY_HUNTER = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> HUNTER_BY_VICTIM = new ConcurrentHashMap<>();

    static void resetSession() {
        BY_HUNTER.clear();
        HUNTER_BY_VICTIM.clear();
    }

    public static boolean isPossessing(UUID hunter) { return BY_HUNTER.containsKey(hunter); }
    public static boolean isPossessed(UUID victim) { return HUNTER_BY_VICTIM.containsKey(victim); }
    public static UUID driverOf(UUID victim) { return HUNTER_BY_VICTIM.get(victim); }

    /** Returns an error message, or null on success. */
    public static String start(ServerPlayer hunter, ServerPlayer victim) {
        if (!HunterManager.isHunter(hunter.getUUID())) return "You are not a hunter.";
        if (isPossessing(hunter.getUUID())) return "You are already controlling a body.";
        if (victim == hunter || HunterManager.isHunter(victim.getUUID())) return "You can't take over that player.";
        if (isPossessed(victim.getUUID())) return "That player is already being controlled.";
        if (BloodCurse.isCursed(victim.getUUID())) return "That player is under a Blood Curse.";
        if (!victim.isAlive() || victim.isSpectator() || MadGodLimbs.isDown(victim)) return "That player can't be taken over right now.";
        if (!AngerData.get(hunter.server).trySpend(COST)) {
            return "Not enough anger points (need " + COST + ").";
        }

        BY_HUNTER.put(hunter.getUUID(), new Session(victim.getUUID()));
        HUNTER_BY_VICTIM.put(victim.getUUID(), hunter.getUUID());

        // Seamless start: the hunter moves to the victim, not the other way around
        hunter.teleportTo(victim.serverLevel(), victim.getX(), victim.getY(), victim.getZ(),
            victim.getYRot(), victim.getXRot());
        hunter.getAbilities().mayfly = false;   // a flying body would give it away
        hunter.getAbilities().flying = false;
        hunter.onUpdateAbilities();
        // Refresh tracking through the normal visibility rules.  Removing the
        // hunter entity globally also removes the local player entity from the
        // controlling client's view, which leaves the camera in the void.
        HunterManager.retrack(hunter);          // hidden from everyone except the hunter
        HunterManager.retrack(victim);          // hidden from the hunter only
        return null;
    }

    public static boolean end(ServerPlayer hunter) {
        return end(hunter.getUUID(), hunter.server);
    }

    private static boolean end(UUID hunterId, MinecraftServer server) {
        Session session = BY_HUNTER.remove(hunterId);
        if (session == null) return false;
        HUNTER_BY_VICTIM.remove(session.victimId);
        ServerPlayer hunter = server.getPlayerList().getPlayer(hunterId);
        if (hunter != null) {
            HunterManager.enableHunterFlight(hunter);
            HunterManager.retrack(hunter); // back to the normal visibility rules
        }
        ServerPlayer victim = server.getPlayerList().getPlayer(session.victimId);
        if (victim != null) {
            victim.setShiftKeyDown(false);
            victim.setSprinting(false);
            HunterManager.retrack(victim); // the hunter can see the victim again
        }
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || BY_HUNTER.isEmpty()) return;
        MinecraftServer server = event.getServer();
        for (UUID hunterId : List.copyOf(BY_HUNTER.keySet())) {
            Session session = BY_HUNTER.get(hunterId);
            ServerPlayer hunter = server.getPlayerList().getPlayer(hunterId);
            ServerPlayer victim = server.getPlayerList().getPlayer(session.victimId);
            if (hunter == null || victim == null || !hunter.isAlive() || !victim.isAlive() || MadGodLimbs.isDown(victim)
                    || hunter.serverLevel() != victim.serverLevel() || ++session.ticks > MAX_TICKS) {
                end(hunterId, server);
                continue;
            }
            mirror(hunter, victim);
        }
    }

    private static void mirror(ServerPlayer hunter, ServerPlayer victim) {
        double dx = victim.getX() - hunter.getX();
        double dy = victim.getY() - hunter.getY();
        double dz = victim.getZ() - hunter.getZ();
        float yawDifference = Math.abs(victim.getYRot() - hunter.getYRot());
        float pitchDifference = Math.abs(victim.getXRot() - hunter.getXRot());
        if (dx * dx + dy * dy + dz * dz > 0.0625
                || yawDifference > 1.0F || pitchDifference > 1.0F) {
            victim.connection.teleport(hunter.getX(), hunter.getY(), hunter.getZ(),
                hunter.getYRot(), hunter.getXRot());
        }
        victim.setYHeadRot(hunter.getYHeadRot());
        victim.setYBodyRot(hunter.yBodyRot);
        victim.setShiftKeyDown(hunter.isShiftKeyDown());
        victim.setSprinting(hunter.isSprinting());
        victim.setOnGround(hunter.onGround());
        if (hunter.swinging && hunter.swingTime == 0) {
            victim.swing(hunter.swingingArm, true);
        }
        if (victim.containerMenu != victim.inventoryMenu) {
            victim.closeContainer();
        }
    }

    // ---- lock the victim out ----

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent event) {
        if (event.isCancelable() && isPossessed(event.getEntity().getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (isPossessed(event.getEntity().getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (isPossessed(event.getPlayer().getUUID())) event.setCanceled(true);
    }

    // The hunter's hidden real body takes no damage while away (the victim's body does)
    @SubscribeEvent
    public static void onHunterHurt(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && isPossessing(p.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        UUID hunterId = isPossessed(id) ? HUNTER_BY_VICTIM.get(id) : id;
        if (hunterId != null) end(hunterId, player.server);
    }

    private static final class Session {
        private final UUID victimId;
        private int ticks;
        private Session(UUID victimId) { this.victimId = victimId; }
    }

    private HunterPossession() {
    }
}
