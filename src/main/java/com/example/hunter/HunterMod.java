package com.example.hunter;

import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.joml.Vector3f;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;

@Mod("hunter")
public class HunterMod {
    @SubscribeEvent
    public void onThrownEntityFall(net.minecraftforge.event.entity.living.LivingFallEvent event) {
        if (MadGodGrab.isThrown(event.getEntity())
                || MadGodLimbs.isDown(event.getEntity())) {
            event.setCanceled(true);
        }
    }
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "hunter");
    static final RegistryObject<Block> HUNT_MARKER = BLOCKS.register("hunt_marker", HuntMarkerBlock::new);
    static final RegistryObject<Block> CORRUPTED_BLOCK = BLOCKS.register("corrupted_block", CorruptedBlock::new);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, "hunter");
    static final RegistryObject<EntityType<LimbTestPlayer>> TEST_PLAYER = ENTITIES.register("test_player",
        () -> EntityType.Builder.of(LimbTestPlayer::new, MobCategory.MISC)
            .sized(0.6F, 1.8F).noSave().updateInterval(1).build("hunter:test_player"));
    public static final RegistryObject<EntityType<HunterDummy>> DUMMY = ENTITIES.register("effect_dummy",
        () -> EntityType.Builder.of(HunterDummy::new, MobCategory.MISC)
            .sized(0.8F, 2.5F).clientTrackingRange(10).build("hunter:effect_dummy"));
    public static final RegistryObject<EntityType<HunterZombie>> HUNTER_ZOMBIE = ENTITIES.register("hunter_zombie",
        () -> EntityType.Builder.of(HunterZombie::new, MobCategory.MONSTER)
            .sized(0.6F, 1.95F).clientTrackingRange(10).build("hunter:hunter_zombie"));
    public static final int FOG_RANGE = 192;
    private static final double FOG_FADE_DISTANCE = 32.0D;
    static final double STARE_RANGE = 30.0D;
    private static final float STARE_DAMAGE_BASE = 4.0F;
    private static final float STARE_DAMAGE_INTENSITY_BONUS = 8.0F;
    private static final float STARE_FINISHING_DAMAGE = 40.0F;
    private static final DustParticleOptions STARE_PARTICLES =
        new DustParticleOptions(new Vector3f(1.0F, 0.0F, 0.0F), 1.0F);
    private final Map<UUID, StareProgress> stareProgress = new HashMap<>();
    private final Map<UUID, Integer> stareTests = new HashMap<>();
    private final Map<UUID, Integer> fogTests = new HashMap<>();
    private final Map<UUID, Float> lastFogIntensity = new HashMap<>();
    private final Map<UUID, Float> lastStareIntensity = new HashMap<>();
    private int infectionTestTicksRemaining;
    private final Map<UUID, UUID> lastStareHunter = new HashMap<>();
    public HunterMod(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        ENTITIES.register(modBus);
        BLOCKS.register(modBus);
        modBus.addListener(this::registerAttributes);
        MinecraftForge.EVENT_BUS.register(this);
        HunterNetwork.register();
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(TEST_PLAYER.get(), LimbTestPlayer.createMobAttributes().build());
        event.put(DUMMY.get(), Villager.createAttributes().build());
        event.put(HUNTER_ZOMBIE.get(), net.minecraft.world.entity.monster.Zombie.createAttributes().build());
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(
            Commands.literal("hunter")
                .then(Commands.literal("grab").requires(s -> s.hasPermission(2))
                    .executes(c -> {
                        c.getSource().sendSuccess(() -> Component.literal(
                            "Grab / Throw is " + (MadGodGrab.isEnabled() ? "enabled." : "disabled.")), false);
                        return 1;
                    })
                    .then(Commands.literal("on").executes(c -> setGrabEnabled(c.getSource(), true)))
                    .then(Commands.literal("off").executes(c -> setGrabEnabled(c.getSource(), false))))
                .then(Commands.literal("add").requires(s -> s.hasPermission(2))
                    .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        HunterManager.addHunter(EntityArgument.getPlayer(c, "player"));
                        c.getSource().sendSuccess(() -> Component.literal("Hunter added"), true);
                        return 1;
                    })))
                .then(Commands.literal("remove").requires(s -> s.hasPermission(2))
                    .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        ServerPlayer p = EntityArgument.getPlayer(c, "player");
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
                .then(Commands.literal("test")
                    .then(Commands.literal("curseblood").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("target", EntityArgument.player()).executes(c ->
                            BloodCurse.startTest(c.getSource().getPlayerOrException(),
                                EntityArgument.getPlayer(c, "target")) ? 1 : 0)))
                    .then(Commands.literal("infection").executes(c -> {
                        ServerPlayer player = c.getSource().getPlayerOrException();
                        if (!HunterManager.isHunter(player.getUUID())) {
                            c.getSource().sendFailure(Component.literal("Only hunters can start the infection test."));
                            return 0;
                        }
                        if (infectionTestTicksRemaining > 0) {
                            c.getSource().sendFailure(Component.literal("An infection test is already running."));
                            return 0;
                        }
                        infectionTestTicksRemaining = 30 * 20;
                        player.sendSystemMessage(Component.literal(
                            "Infection test started: 10 anger per second for 30 seconds. Delete a chunk first."));
                        return 1;
                    }))
                    .then(Commands.literal("stare").executes(c -> {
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
                    .then(Commands.literal("redblock").executes(c -> {
                        ServerPlayer player = c.getSource().getPlayerOrException();
                        if (!HunterManager.isHunter(player.getUUID())) {
                            c.getSource().sendFailure(Component.literal("Only hunters can test the Red Block Hunt."));
                            return 0;
                        }
                        return RedBlockHunt.startSelfTest(player) ? 1 : 0;
                    }))
                    .then(Commands.literal("fog").executes(c -> {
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
                    .then(Commands.literal("player").requires(s -> s.hasPermission(2)
                        || (s.getEntity() instanceof ServerPlayer p && HunterManager.isHunter(p.getUUID())))
                        .executes(c -> LimbTestPlayer.spawn(c.getSource()))
                        .then(Commands.literal("remove").executes(c -> LimbTestPlayer.removeNearby(c.getSource()))))
                    .then(Commands.literal("dummy").requires(s -> s.hasPermission(2)
                        || (s.getEntity() instanceof ServerPlayer p && HunterManager.isHunter(p.getUUID())))
                        .executes(c -> spawnEffectTestNpc(c.getSource()))
                        .then(Commands.literal("remove")
                            .executes(c -> removeEffectTestNpcs(c.getSource())))))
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

    private static int setGrabEnabled(CommandSourceStack source, boolean enabled) {
        MadGodGrab.setEnabled(enabled);
        source.sendSuccess(() -> Component.literal(
            "Grab / Throw " + (enabled ? "enabled." : "disabled.")), true);
        return 1;
    }

    @SubscribeEvent
    public void onWatchChunk(net.minecraftforge.event.level.ChunkWatchEvent.Watch event) {
        AngerData.get(event.getLevel().getServer()).syncChunkEffect(
            event.getLevel(), event.getPos(), event.getPlayer());
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer player) {
            HunterManager.restoreHunter(player);
            HunterNetwork.sendHunterEffects(player);
            HunterNetwork.sendHunterAppearancesTo(player);
            if (HunterManager.isHunter(player.getUUID())) {
                HunterNetwork.broadcastHunterAppearance(player.getUUID(), true);
                player.sendSystemMessage(Component.literal(
                    "The world's anger: " + AngerData.get(player.server).get() + " points."
                ));
            }
        }
    }

    @SubscribeEvent
    public void onAuraFogTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MadGodGrab.tick(event.getServer());
        AngerData anger = AngerData.get(event.getServer());
        anger.tickDeletions(event.getServer());
        if (infectionTestTicksRemaining > 0) {
            infectionTestTicksRemaining--;
            if (infectionTestTicksRemaining % 20 == 0) {
                anger.addPlayerPoints(10);
                if (infectionTestTicksRemaining == 0) {
                    event.getServer().getPlayerList().broadcastSystemMessage(
                        Component.literal("Infection test complete: 300 anger awarded."), false);
                }
            }
        }
        anger.tickInfections(event.getServer());
        if (event.getServer().getTickCount() % 5 != 0) {
            return;
        }
        List<ServerPlayer> onlinePlayers = event.getServer().getPlayerList().getPlayers();
        List<Entity> fogSources = new ArrayList<>();
        List<LivingEntity> stareSources = new ArrayList<>();
        for (ServerPlayer player : onlinePlayers) {
            if (HunterManager.isHunter(player.getUUID()) && player.isAlive()) {
                collectSources(player, fogSources, stareSources);
            }
        }
        for (HunterDummy dummy : HunterDummy.LOADED) {
            if (dummy.isAlive() && HunterManager.isEffectTestNpc(dummy)) {
                collectSources(dummy, fogSources, stareSources);
            }
        }

        if (event.getServer().getTickCount() % 20 == 0) {
            for (Entity source : fogSources) {
                burnAnimalsInFog(source);
            }
        }

        for (ServerPlayer viewer : onlinePlayers) {
            float strongestAura = 0.0F;
            for (Entity hunter : fogSources) {
                if (hunter == viewer || hunter.level() != viewer.serverLevel()) {
                    continue;
                }
                double distanceSq = viewer.distanceToSqr(hunter);
                if (distanceSq > FOG_RANGE * FOG_RANGE) {
                    continue;
                }
                double distance = Math.sqrt(distanceSq);
                float proximity = (float) Math.min(1.0D, (FOG_RANGE - distance) / FOG_FADE_DISTANCE);
                float smoothProximity = proximity * proximity * (3.0F - 2.0F * proximity);
                strongestAura = Math.max(strongestAura, smoothProximity);
                if (strongestAura == 1.0F) break;
            }
            if (fogTests.containsKey(viewer.getUUID())) {
                updateFogTest(viewer);
            } else {
                sendFogStateIfChanged(viewer, strongestAura);
            }
            if (stareTests.containsKey(viewer.getUUID())) {
                updateStareTest(viewer);
            } else {
                updateStareAura(viewer, stareSources);
            }
        }
    }

    private static void burnAnimalsInFog(Entity source) {
        for (Animal animal : source.level().getEntitiesOfClass(Animal.class,
                source.getBoundingBox().inflate(FOG_RANGE),
                target -> target.isAlive() && !target.fireImmune()
                    && target.distanceToSqr(source) < FOG_RANGE * FOG_RANGE)) {
            animal.setSecondsOnFire(2);
        }
    }

    private static void collectSources(LivingEntity source, List<Entity> fog, List<LivingEntity> stare) {
        if (HunterManager.isAuraEnabled(source)) fog.add(source);
        if (HunterManager.isStareAuraEnabled(source)) stare.add(source);
    }

    private static int spawnEffectTestNpc(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        HunterDummy npc = DUMMY.get().create(player.serverLevel());
        if (npc == null) {
            source.sendFailure(Component.literal("Could not create the hunter effect test NPC."));
            return 0;
        }

        Vec3 look = player.getLookAngle();
        npc.moveTo(player.getX() + look.x * 3.0D, player.getY(),
            player.getZ() + look.z * 3.0D, player.getYRot() + 180.0F, 0.0F);
        npc.setNoAi(true);
        npc.setNoGravity(true);
        npc.setInvulnerable(true);
        npc.setPersistenceRequired();
        npc.setCustomName(Component.literal("Hunter Effect Test NPC"));
        npc.setCustomNameVisible(true);
        HunterManager.configureEffectTestNpc(npc);
        if (!player.serverLevel().addFreshEntity(npc)) {
            source.sendFailure(Component.literal("Could not spawn the hunter effect test NPC."));
            return 0;
        }

        source.sendSuccess(() -> Component.literal(
            "Spawned a stationary Hunter Effect Test NPC. Its cursed fog burns animals, including pets, "
                + "within " + FOG_RANGE + " blocks. Look at it for the stare curse. "
                + "Use /hunter test dummy remove to remove nearby test NPCs."), false);
        return 1;
    }

    private static int removeEffectTestNpcs(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        List<HunterDummy> npcs = player.serverLevel().getEntitiesOfClass(
            HunterDummy.class, player.getBoundingBox().inflate(64.0D),
            HunterManager::isEffectTestNpc);
        npcs.forEach(Entity::discard);
        source.sendSuccess(() -> Component.literal(
            "Removed " + npcs.size() + " nearby Hunter Effect Test NPC(s)."), false);
        return npcs.size();
    }

    private void sendFogStateIfChanged(ServerPlayer viewer, float intensity) {
        UUID id = viewer.getUUID();
        float previous = lastFogIntensity.getOrDefault(id, -1.0F);
        if (Math.abs(previous - intensity) >= 0.01F
                || (intensity == 0.0F && previous != 0.0F)) {
            lastFogIntensity.put(id, intensity);
            HunterNetwork.sendFogState(viewer, intensity);
        }
    }

    private void sendStareStateIfChanged(ServerPlayer viewer, float intensity, UUID hunterId) {
        UUID id = viewer.getUUID();
        float previous = lastStareIntensity.getOrDefault(id, -1.0F);
        UUID previousHunter = lastStareHunter.get(id);
        if (Math.abs(previous - intensity) >= 0.01F || !Objects.equals(previousHunter, hunterId)) {
            lastStareIntensity.put(id, intensity);
            lastStareHunter.put(id, hunterId);
            HunterNetwork.sendStareState(viewer, intensity, hunterId);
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
            sendStareStateIfChanged(viewer, 0.0F, null);
            return;
        }
        float intensity = Math.min(1.0F, ticks / 120.0F);
        sendStareStateIfChanged(viewer, intensity, null);
        Vec3 eye = viewer.getEyePosition();
        Vec3 look = viewer.getViewVector(1.0F);
        viewer.serverLevel().sendParticles(viewer, STARE_PARTICLES, false,
            eye.x + look.x * 0.35D, eye.y - 0.15D, eye.z + look.z * 0.35D,
            4, 0.12D, 0.25D, 0.12D, 0.02D);
    }

    private void updateStareAura(ServerPlayer viewer, List<LivingEntity> stareHunters) {
        Entity staredHunter = null;
        double closestDistanceSq = Double.MAX_VALUE;
        for (LivingEntity hunter : stareHunters) {
            if (hunter == viewer || hunter.level() != viewer.serverLevel() || MadGodGrab.isHolding(hunter, viewer)) {
                continue;
            }
            double distanceSq = viewer.distanceToSqr(hunter);
            if (distanceSq > STARE_RANGE * STARE_RANGE || distanceSq >= closestDistanceSq
                    || HunterManager.shouldHide(hunter, viewer) || !MadGodStare.isLookingAt(viewer, hunter)) {
                continue;
            }
            staredHunter = hunter;
            closestDistanceSq = distanceSq;
        }

        StareProgress progress = stareProgress.get(viewer.getUUID());
        if (staredHunter == null || !viewer.isAlive()) {
            stareProgress.remove(viewer.getUUID());
            sendStareStateIfChanged(viewer, 0.0F, null);
            return;
        }
        if (progress == null || !progress.hunterId.equals(staredHunter.getUUID())) {
            progress = new StareProgress(staredHunter.getUUID(), 5);
            stareProgress.put(viewer.getUUID(), progress);
        } else {
            progress.ticks += 5;
        }

        float intensity = Math.min(1.0F, progress.ticks / 120.0F);
        sendStareStateIfChanged(viewer, intensity, staredHunter.getUUID());
        boolean canTakeStareDamage = !HunterManager.isHunter(viewer.getUUID());
        if (progress.ticks >= 20) {
            if (canTakeStareDamage) {
                viewer.hurt(viewer.damageSources().magic(),
                    STARE_DAMAGE_BASE + intensity * STARE_DAMAGE_INTENSITY_BONUS);
            }
            Vec3 eye = viewer.getEyePosition();
            Vec3 look = viewer.getViewVector(1.0F);
            viewer.serverLevel().sendParticles(viewer, STARE_PARTICLES, false,
                eye.x + look.x * 0.35D, eye.y - 0.15D, eye.z + look.z * 0.35D,
                4, 0.12D, 0.25D, 0.12D, 0.02D);
        }
        if (canTakeStareDamage && progress.ticks >= 120 && viewer.isAlive()) {
            viewer.hurt(viewer.damageSources().magic(), STARE_FINISHING_DAMAGE);
        }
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
            stareProgress.remove(clone.getUUID());
            if (HunterManager.isHunter(clone.getUUID())) {
                HunterNetwork.broadcastHunterAppearance(clone.getUUID(), true);
            }
        }
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        HunterManager.resetSession();
        MadGodGrab.resetSession();
        HunterPossession.resetSession();
        HunterDummy.LOADED.clear();
        infectionTestTicksRemaining = 0;
        stareProgress.clear();
        stareTests.clear();
        fogTests.clear();
        lastFogIntensity.clear();
        lastStareIntensity.clear();
        lastStareHunter.clear();
    }

    // If the chosen player leaves, go back to invisible/silent
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        UUID leaving = e.getEntity().getUUID();
        MadGodGrab.disconnect(player);
        HunterManager.disconnect(leaving);
        stareProgress.remove(leaving);
        stareTests.remove(leaving);
        fogTests.remove(leaving);
        lastFogIntensity.remove(leaving);
        lastStareIntensity.remove(leaving);
        lastStareHunter.remove(leaving);
        for (UUID h : HunterManager.huntersChoosing(leaving)) {
            ServerPlayer hp = player.server.getPlayerList().getPlayer(h);
            if (hp != null) HunterManager.setChosen(hp, null);
        }
    }
}

