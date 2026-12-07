package com.example.hunter;

import java.util.UUID;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod("hunter")
public class HunterMod {
    private static final DustParticleOptions STARE_PARTICLES =
        new DustParticleOptions(new Vector3f(1.0F, 0.0F, 0.0F), 1.0F);
    private final Map<UUID, StareProgress> stareProgress = new HashMap<>();
    private final Map<UUID, Integer> stareTests = new HashMap<>();
    private final Map<UUID, Integer> fogTests = new HashMap<>();
    private final Map<UUID, Float> lastFogIntensity = new HashMap<>();
    private final Map<UUID, Float> lastStareIntensity = new HashMap<>();
    public HunterMod() {
        MinecraftForge.EVENT_BUS.register(this);
        HunterNetwork.register();
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(
            Commands.literal("hunter")
                .then(Commands.literal("add").requires(s -> s.hasPermission(2))
                    .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        HunterManager.addHunter(EntityArgument.getPlayer(c, "player"));
                        c.getSource().sendSuccess(() -> Component.literal("Hunter added"), true);
                        return 1;
                    })))
                .then(Commands.literal("remove").requires(s -> s.hasPermission(2))
                    .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        ServerPlayer p = EntityArgument.getPlayer(c, "player");
                        HunterManager.setChosen(p, null);
                        HunterManager.removeHunter(p);
                        return 1;
                    })))
                .then(Commands.literal("menu").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (HunterManager.isHunter(p.getUUID())) HunterNetwork.openMenu(p);
                    return 1;
                }))
                .then(Commands.literal("release").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    boolean ended = HunterPossession.end(p);
                    c.getSource().sendSuccess(() -> Component.literal(
                        ended ? "You left the body." : "You aren't controlling anyone."), false);
                    return 1;
                }))
                .then(Commands.literal("test").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!HunterManager.isHunter(p.getUUID())) {
                        p.sendSystemMessage(Component.literal("Only hunters can test the stare effect."));
                        return 0;
                    }
                    stareTests.put(p.getUUID(), 0);
                    p.sendSystemMessage(Component.literal(
                        "Stare effect preview started for 6 seconds. You will not take damage."));
                    return 1;
                }))
                .then(Commands.literal("fogtest").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!HunterManager.isHunter(p.getUUID())) {
                        p.sendSystemMessage(Component.literal("Only hunters can test the aura fog."));
                        return 0;
                    }
                    fogTests.put(p.getUUID(), 0);
                    p.sendSystemMessage(Component.literal(
                        "Aura fog preview started for 6 seconds. It will not change your aura setting."));
                    return 1;
                }))
                .then(Commands.literal("points")
                    .executes(c -> showAngerPoints(c.getSource()))
                    .then(Commands.literal("get").executes(c -> showAngerPoints(c.getSource())))
                    .then(Commands.literal("add")
                        .requires(s -> s.hasPermission(2))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                            .executes(c -> {
                                int amount = IntegerArgumentType.getInteger(c, "amount");
                                AngerData.get(c.getSource().getServer()).add(amount);
                                c.getSource().sendSuccess(
                                    () -> Component.literal("Added " + amount + " anger points."),
                                    true
                                );
                                return 1;
                            }))))
        );
    }

    private static int showAngerPoints(CommandSourceStack source) {
        int points = AngerData.get(source.getServer()).get();
        source.sendSuccess(() -> Component.literal("Anger: " + points), false);
        return points;
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer player) {
            HunterManager.restoreHunter(player);
            HunterNetwork.sendAuraStatesTo(player);
            if (HunterManager.isAuraEnabled(player)) {
                HunterNetwork.broadcastAuraState(player);
            }
            if (HunterManager.isHunter(player.getUUID())) {
                player.sendSystemMessage(Component.literal(
                    "The world's anger: " + AngerData.get(player.server).get() + " points."
                ));
            }
        }
    }

    @SubscribeEvent
    public void onAuraFogTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 5 != 0) {
            return;
        }
        List<ServerPlayer> onlinePlayers = event.getServer().getPlayerList().getPlayers();
        List<ServerPlayer> fogHunters = onlinePlayers.stream()
            .filter(player -> HunterManager.isHunter(player.getUUID())
                && HunterManager.isAuraEnabled(player))
            .toList();
        List<ServerPlayer> stareHunters = onlinePlayers.stream()
            .filter(player -> HunterManager.isHunter(player.getUUID())
                && HunterManager.isStareAuraEnabled(player))
            .toList();

        for (ServerPlayer viewer : onlinePlayers) {
            float strongestAura = 0.0F;
            for (ServerPlayer hunter : fogHunters) {
                if (hunter == viewer || hunter.serverLevel() != viewer.serverLevel()) {
                    continue;
                }
                double distance = viewer.distanceTo(hunter);
                if (distance > 120.0D) {
                    continue;
                }
                float proximity = (float) (1.0D - distance / 120.0D);
                float smoothProximity = proximity * proximity * (3.0F - 2.0F * proximity);
                strongestAura = Math.max(strongestAura, 0.08F + 0.92F * smoothProximity);
            }
            if (fogTests.containsKey(viewer.getUUID())) {
                updateFogTest(viewer);
            } else {
                sendFogStateIfChanged(viewer, strongestAura);
            }
            if (stareTests.containsKey(viewer.getUUID())) {
                updateStareTest(viewer);
            } else {
                updateStareAura(viewer, stareHunters);
            }
        }
    }

    private void sendFogStateIfChanged(ServerPlayer viewer, float intensity) {
        UUID id = viewer.getUUID();
        float previous = lastFogIntensity.getOrDefault(id, -1.0F);
        if (Math.abs(previous - intensity) >= 0.01F) {
            lastFogIntensity.put(id, intensity);
            HunterNetwork.sendFogState(viewer, intensity);
        }
    }

    private void sendStareStateIfChanged(ServerPlayer viewer, float intensity) {
        UUID id = viewer.getUUID();
        float previous = lastStareIntensity.getOrDefault(id, -1.0F);
        if (Math.abs(previous - intensity) >= 0.01F) {
            lastStareIntensity.put(id, intensity);
            HunterNetwork.sendStareState(viewer, intensity);
        }
    }

    private void updateFogTest(ServerPlayer viewer) {
        int ticks = fogTests.merge(viewer.getUUID(), 5, Integer::sum);
        if (ticks >= 120) {
            fogTests.remove(viewer.getUUID());
            sendFogStateIfChanged(viewer, 0.0F);
            return;
        }
        sendFogStateIfChanged(viewer, 1.0F);
    }

    private void updateStareTest(ServerPlayer viewer) {
        int ticks = stareTests.merge(viewer.getUUID(), 5, Integer::sum);
        if (ticks >= 120) {
            stareTests.remove(viewer.getUUID());
            sendStareStateIfChanged(viewer, 0.0F);
            return;
        }
        float intensity = Math.min(1.0F, ticks / 120.0F);
        sendStareStateIfChanged(viewer, intensity);
        Vec3 eye = viewer.getEyePosition();
        Vec3 look = viewer.getViewVector(1.0F);
        viewer.serverLevel().sendParticles(viewer, STARE_PARTICLES, false,
            eye.x + look.x * 0.35D, eye.y - 0.15D, eye.z + look.z * 0.35D,
            4, 0.12D, 0.25D, 0.12D, 0.02D);
    }

    private void updateStareAura(ServerPlayer viewer, List<ServerPlayer> stareHunters) {
        ServerPlayer staredHunter = null;
        double closestDistance = Double.MAX_VALUE;
        for (ServerPlayer hunter : stareHunters) {
            if (hunter == viewer || !HunterManager.isHunter(hunter.getUUID())
                    || !HunterManager.isStareAuraEnabled(hunter)
                    || hunter.serverLevel() != viewer.serverLevel()
                    || HunterManager.shouldHide(hunter, viewer)) {
                continue;
            }
            double distance = viewer.distanceTo(hunter);
            if (distance > 120.0D || distance >= closestDistance || !isLookingAt(viewer, hunter)) {
                continue;
            }
            staredHunter = hunter;
            closestDistance = distance;
        }

        StareProgress progress = stareProgress.get(viewer.getUUID());
        if (staredHunter == null || !viewer.isAlive()) {
            stareProgress.remove(viewer.getUUID());
            sendStareStateIfChanged(viewer, 0.0F);
            return;
        }
        if (progress == null || !progress.hunterId.equals(staredHunter.getUUID())) {
            progress = new StareProgress(staredHunter.getUUID(), 5);
            stareProgress.put(viewer.getUUID(), progress);
        } else {
            progress.ticks += 5;
        }

        float intensity = Math.min(1.0F, progress.ticks / 120.0F);
        sendStareStateIfChanged(viewer, intensity);
        if (progress.ticks >= 20) {
            viewer.hurt(viewer.damageSources().magic(), 0.5F + intensity * 2.0F);
            Vec3 eye = viewer.getEyePosition();
            Vec3 look = viewer.getViewVector(1.0F);
            viewer.serverLevel().sendParticles(viewer, STARE_PARTICLES, false,
                eye.x + look.x * 0.35D, eye.y - 0.15D, eye.z + look.z * 0.35D,
                4, 0.12D, 0.25D, 0.12D, 0.02D);
        }
        if (progress.ticks >= 120 && viewer.isAlive()) {
            viewer.hurt(viewer.damageSources().magic(), 20.0F);
        }
    }

    private static boolean isLookingAt(ServerPlayer viewer, ServerPlayer hunter) {
        Vec3 toHunter = hunter.getEyePosition().subtract(viewer.getEyePosition());
        double distance = toHunter.length();
        if (distance == 0.0D) {
            return true;
        }
        return viewer.getViewVector(1.0F).dot(toHunter.scale(1.0D / distance)) >= 0.985D
            && viewer.hasLineOfSight(hunter);
    }

    private static final class StareProgress {
        private final UUID hunterId;
        private int ticks;

        private StareProgress(UUID hunterId, int ticks) {
            this.hunterId = hunterId;
            this.ticks = ticks;
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.getServer().getTickCount() % 20 != 0) {
            return;
        }
        for (ServerPlayer player : e.getServer().getPlayerList().getPlayers()) {
            if (HunterManager.isHunter(player.getUUID())) {
                HunterManager.sendVisibilityStatus(player);
            }
        }
    }

    @SubscribeEvent
    public void onClone(PlayerEvent.Clone e) {
        if (e.getOriginal() instanceof ServerPlayer original
                && e.getEntity() instanceof ServerPlayer clone) {
            HunterManager.copyHunterStatus(original, clone);
        }
    }

    // If the chosen player leaves, go back to invisible/silent
    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID leaving = e.getEntity().getUUID();
        stareProgress.remove(leaving);
        stareTests.remove(leaving);
        fogTests.remove(leaving);
        lastFogIntensity.remove(leaving);
        lastStareIntensity.remove(leaving);
        for (UUID h : HunterManager.huntersChoosing(leaving)) {
            ServerPlayer hp = e.getEntity().getServer().getPlayerList().getPlayer(h);
            if (hp != null) HunterManager.setChosen(hp, null);
        }
    }
}
