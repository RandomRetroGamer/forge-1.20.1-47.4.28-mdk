package com.example.hunter;

import java.util.Comparator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.example.hunter.mixin.ChunkMapAccessor;
import com.example.hunter.mixin.TrackedEntityInvoker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.network.chat.Component;

public class HunterManager {
    private static final String HUNTER_DATA_KEY = "hunter:is_hunter";
    private static final String NEXT_CRACK_KEY = "hunter:next_ground_crack";
    private static final long CRACK_COOLDOWN_TICKS = 30 * 60 * 20;
    private static final String PREVIOUS_MAYFLY_KEY = "hunter:previous_mayfly";
    private static final String AURA_ENABLED_KEY = "hunter:aura_enabled";
    private static final String STARE_AURA_ENABLED_KEY = "hunter:stare_aura_enabled";
    private static final String EFFECT_TEST_NPC_KEY = "hunter:effect_test_npc";
    // Microphone callbacks read these from the voice chat thread.
    private static final Set<UUID> HUNTERS = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> VISIBLE_TO_EVERYONE = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, UUID> CHOSEN = new ConcurrentHashMap<>();

    static void resetSession() {
        HUNTERS.clear();
        VISIBLE_TO_EVERYONE.clear();
        CHOSEN.clear();
    }

    static void disconnect(UUID id) {
        CHOSEN.remove(id);
        VISIBLE_TO_EVERYONE.remove(id);
        if (HUNTERS.remove(id)) HunterNetwork.broadcastHunterAppearance(id, false);
    }

    public static boolean isHunter(UUID id) { return HUNTERS.contains(id); }
    public static void addHunter(ServerPlayer player) {
        if (!HUNTERS.add(player.getUUID())) return;
        player.getPersistentData().putBoolean(HUNTER_DATA_KEY, true);
        enableHunterFlight(player);
        retrack(player);
        HunterNetwork.broadcastHunterAppearance(player.getUUID(), true);
        HunterNetwork.sendHunterEffects(player);
    }
    public static void removeHunter(ServerPlayer player) {
        HunterPossession.end(player);
        UUID id = player.getUUID();
        HUNTERS.remove(id);
        VISIBLE_TO_EVERYONE.remove(id);
        CHOSEN.remove(id);
        player.getPersistentData().remove(AURA_ENABLED_KEY);
        player.getPersistentData().remove(STARE_AURA_ENABLED_KEY);
        player.getPersistentData().remove(HUNTER_DATA_KEY);
        HunterAuraEvents.clearTrail(player);
        if (player.getPersistentData().contains(PREVIOUS_MAYFLY_KEY)) {
            boolean previouslyCouldFly = player.getPersistentData().getBooleanOr(PREVIOUS_MAYFLY_KEY, false);
            player.getAbilities().mayfly = previouslyCouldFly;
            if (!previouslyCouldFly) {
                player.getAbilities().flying = false;
            }
            player.getPersistentData().remove(PREVIOUS_MAYFLY_KEY);
            player.onUpdateAbilities();
        }
        retrack(player);
        HunterNetwork.broadcastHunterAppearance(id, false);
        HunterNetwork.sendHunterEffects(player);
    }
    public static void restoreHunter(ServerPlayer player) {
        UUID id = player.getUUID();
        if (player.getPersistentData().getBooleanOr(HUNTER_DATA_KEY, false)) {
            HUNTERS.add(id);
            enableHunterFlight(player);
            HunterAuraEvents.clearTrail(player);
            retrack(player);
        } else {
            HUNTERS.remove(id);
        }
    }
    public static void copyHunterStatus(Player original, Player clone) {
        if (original.getPersistentData().contains(NEXT_CRACK_KEY)) {
            clone.getPersistentData().putLong(NEXT_CRACK_KEY, original.getPersistentData().getLongOr(NEXT_CRACK_KEY, 0L));
        }
        if (original.getPersistentData().getBooleanOr(HUNTER_DATA_KEY, false)) {
            clone.getPersistentData().putBoolean(HUNTER_DATA_KEY, true);
            if (original.getPersistentData().contains(PREVIOUS_MAYFLY_KEY)) {
                clone.getPersistentData().putBoolean(
                    PREVIOUS_MAYFLY_KEY,
                    original.getPersistentData().getBooleanOr(PREVIOUS_MAYFLY_KEY, false)
                );
            }
            if (original.getPersistentData().getBooleanOr(AURA_ENABLED_KEY, false)) {
                clone.getPersistentData().putBoolean(AURA_ENABLED_KEY, true);
            }
            if (original.getPersistentData().getBooleanOr(STARE_AURA_ENABLED_KEY, false)) {
                clone.getPersistentData().putBoolean(STARE_AURA_ENABLED_KEY, true);
            }
            HUNTERS.add(clone.getUUID());
            if (clone instanceof ServerPlayer serverPlayer) {
                enableHunterFlight(serverPlayer);
            }
        }
    }
    public static UUID chosenFor(UUID hunter) { return CHOSEN.get(hunter); }
    public static boolean appearsToEveryone(UUID hunter) { return VISIBLE_TO_EVERYONE.contains(hunter); }

    public static boolean isEffectTestNpc(Entity entity) {
        return entity.getPersistentData().getBooleanOr(EFFECT_TEST_NPC_KEY, false);
    }

    public static boolean isEffectSource(Entity entity) {
        return (entity instanceof ServerPlayer player && isHunter(player.getUUID()))
            || isEffectTestNpc(entity);
    }

    public static void configureEffectTestNpc(Entity entity) {
        entity.getPersistentData().putBoolean(EFFECT_TEST_NPC_KEY, true);
        entity.getPersistentData().putBoolean(AURA_ENABLED_KEY, true);
        entity.getPersistentData().putBoolean(STARE_AURA_ENABLED_KEY, true);
    }

    public static boolean isAuraEnabled(Entity hunter) {
        return hunter.getPersistentData().getBooleanOr(AURA_ENABLED_KEY, false);
    }

    public static void setAuraEnabled(ServerPlayer hunter, boolean enabled) {
        hunter.getPersistentData().putBoolean(AURA_ENABLED_KEY, enabled);
        HunterNetwork.sendHunterEffects(hunter);
    }

    public static boolean isStareAuraEnabled(Entity hunter) {
        return hunter.getPersistentData().getBooleanOr(STARE_AURA_ENABLED_KEY, false);
    }

    public static void setStareAuraEnabled(ServerPlayer hunter, boolean enabled) {
        hunter.getPersistentData().putBoolean(STARE_AURA_ENABLED_KEY, enabled);
        HunterNetwork.sendHunterEffects(hunter);
    }

    public static void sendVisibilityStatus(ServerPlayer hunter) {
        if (VISIBLE_TO_EVERYONE.contains(hunter.getUUID())) {
            return;
        }
        UUID targetId = CHOSEN.get(hunter.getUUID());
        if (targetId == null) {
            hunter.sendSystemMessage(Component.literal("Invisible to everyone"), true);
            return;
        }
        ServerPlayer target = hunter.level().getServer().getPlayerList().getPlayer(targetId);
        if (target != null) {
            hunter.sendSystemMessage(Component.literal(
                "Appearing to " + target.getGameProfile().name()
            ), true);
        }
    }

    public static List<UUID> huntersChoosing(UUID target) {
        return CHOSEN.entrySet().stream()
            .filter(e -> e.getValue().equals(target)).map(Map.Entry::getKey).toList();
    }

    public static void setChosen(ServerPlayer hunter, UUID target) {
        boolean wasHidden = isHiddenFromEveryone(hunter);
        VISIBLE_TO_EVERYONE.remove(hunter.getUUID());
        if (target == null) CHOSEN.remove(hunter.getUUID());
        else CHOSEN.put(hunter.getUUID(), target);
        if (target == null) {
            HunterAuraEvents.clearTrail(hunter);
        }
        retrack(hunter);
        if (wasHidden && target != null) startAppearanceCracks(hunter);
    }

    public static void setVisibleToEveryone(ServerPlayer hunter) {
        boolean wasHidden = isHiddenFromEveryone(hunter);
        CHOSEN.remove(hunter.getUUID());
        VISIBLE_TO_EVERYONE.add(hunter.getUUID());
        retrack(hunter);
        if (wasHidden) startAppearanceCracks(hunter);
    }

    private static boolean isHiddenFromEveryone(ServerPlayer hunter) {
        UUID id = hunter.getUUID();
        return !VISIBLE_TO_EVERYONE.contains(id) && !CHOSEN.containsKey(id);
    }

    private static void startAppearanceCracks(ServerPlayer hunter) {
        long now = hunter.level().getServer().overworld().getGameTime();
        if (now < hunter.getPersistentData().getLongOr(NEXT_CRACK_KEY, 0L)) return;
        ServerLevel level = hunter.level();
        if (HunterTrailData.get(level).startCracks(level, hunter.blockPosition())) {
            hunter.getPersistentData().putLong(NEXT_CRACK_KEY, now + CRACK_COOLDOWN_TICKS);
        }
    }

    public static final int BLIND_COST = 5;
    public static final int SET_TIME_COST = 5;
    public static final int LIGHTNING_COST = 50;
    public static final int DELETE_CHUNK_COST = 100;
    public static final int CHUNK_DELETION_CHARGE_TICKS = 60;

    public static boolean strikeLightning(ServerPlayer hunter, ServerPlayer target) {
        if (target == null || target == hunter || !target.isAlive() || target.isSpectator()) {
            return false;
        }

        AngerData anger = AngerData.get(hunter.level().getServer());
        if (!anger.trySpend(LIGHTNING_COST)) {
            return false;
        }

        LightningBolt lightning = EntityTypes.LIGHTNING_BOLT.create(target.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
        if (lightning == null) {
            anger.add(LIGHTNING_COST);
            return false;
        }
        lightning.snapTo(target.getX(), target.getY(), target.getZ());
        lightning.setCause(hunter);
        target.level().addFreshEntity(lightning);
        return true;
    }

    /** Capture the rim before clearing it, even when the hunter is flying. */
    public static boolean beginChunkDeletion(ServerPlayer hunter) {
        ServerLevel level = hunter.level();
        int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            hunter.getBlockX(), hunter.getBlockZ());
        int rimY = ground <= level.getMinY() ? hunter.getBlockY() : Math.min(ground, hunter.getBlockY());
        return AngerData.get(hunter.level().getServer()).queueDeletion(level, hunter.chunkPosition(), rimY);
    }

    /** Work downwards so falling blocks don't repeatedly land in the next batch. */
    static int clearLayers(ServerLevel level, LevelChunk chunk, int nextY) {
        ChunkPos chunkPos = chunk.getPos();
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int minY = level.getMinY();
        int maxY = level.getMaxY() + 1;
        BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();

        int y = Math.min(nextY, maxY - 1);
        long start = System.nanoTime();
        int layers = 0;
        while (y >= minY && layers < 4) {
            if (chunk.getSection(chunk.getSectionIndex(y)).hasOnlyAir()) {
                y = (y & ~15) - 1;
                continue;
            }
            for (int x = minX; x < minX + 16; x++) {
                for (int z = minZ; z < minZ + 16; z++) {
                    blockPos.set(x, y, z);
                    if (!chunk.getBlockState(blockPos).isAir()) {
                        level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            y--;
            layers++;
            if (System.nanoTime() - start >= 3_000_000L) break;
        }
        if (y >= minY) return y;

        AABB chunkBounds = new AABB(minX, minY, minZ, minX + 16, maxY, minZ + 16);
        for (Entity entity : level.getEntities((Entity) null, chunkBounds,
                entity -> !(entity instanceof Player) && entity.chunkPosition().equals(chunkPos))) {
            entity.discard();
        }
        chunk.markUnsaved();
        return y;
    }

    public static boolean setWorldTimeOfDay(ServerPlayer hunter, long timeOfDay) {
        if (timeOfDay < 0 || timeOfDay >= 24_000) {
            throw new IllegalArgumentException("Time of day must be between 0 and 23999.");
        }

        AngerData anger = AngerData.get(hunter.level().getServer());
        if (!anger.trySpend(SET_TIME_COST)) {
            return false;
        }

        var server = hunter.level().getServer();
        var clock = server.overworld().dimensionType().defaultClock().orElseThrow();
        long currentDayTime = server.clockManager().getInstance(clock).totalTicks();
        long currentDayStart = currentDayTime - Math.floorMod(currentDayTime, 24_000L);
        server.clockManager().setTotalTicks(clock, currentDayStart + timeOfDay);
        return true;
    }

    public static ServerPlayer blindNearestPlayer(ServerPlayer hunter) {
        ServerPlayer target = hunter.level().players().stream()
            .filter(p -> p != hunter)
            .filter(p -> p.distanceToSqr(hunter) <= 25.0)
            .min(Comparator.comparingDouble(p -> p.distanceToSqr(hunter)))
            .orElse(null);
        if (target == null) {
            return null;
        }

        AngerData anger = AngerData.get(hunter.level().getServer());
        if (!anger.trySpend(BLIND_COST)) {
            return null;
        }
        if (!target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50))) {
            anger.add(BLIND_COST);
            return null;
        }
        return target;
    }

    public static boolean shouldHide(Entity e, ServerPlayer viewer) {
        if (!(e instanceof ServerPlayer target)) return false;

        if (HunterPossession.isPossessed(target.getUUID())
                && viewer.getUUID().equals(HunterPossession.driverOf(target.getUUID()))) {
            return true;
        }

        if (!isHunter(target.getUUID())) return false;
        if (viewer.getUUID().equals(target.getUUID())) return false;
        if (HunterPossession.isPossessing(target.getUUID())) return true;
        if (VISIBLE_TO_EVERYONE.contains(target.getUUID())) return false;
        return !viewer.getUUID().equals(CHOSEN.get(target.getUUID()));
    }

    static void retrack(ServerPlayer hunter) {
        // Re-evaluate this player's viewers without tearing down everything they track.
        ServerLevel level = hunter.level();
        // Locator connections are independent of chunk entity tracking.
        level.getWaypointManager().updateWaypoint(hunter);
        ChunkMapAccessor map = (ChunkMapAccessor) level.getChunkSource().chunkMap;
        Object tracker = map.hunter$getEntityMap().get(hunter.getId());
        if (tracker instanceof TrackedEntityInvoker tracked) {
            tracked.hunter$updatePlayers(level.players());
        }
    }

    static void enableHunterFlight(ServerPlayer hunter) {
        if (!hunter.getPersistentData().contains(PREVIOUS_MAYFLY_KEY)) {
            hunter.getPersistentData().putBoolean(PREVIOUS_MAYFLY_KEY, hunter.getAbilities().mayfly);
        }
        hunter.getAbilities().mayfly = true;
        hunter.onUpdateAbilities();
    }
}
