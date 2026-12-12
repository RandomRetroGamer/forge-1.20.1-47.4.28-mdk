package com.example.hunter;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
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
import net.minecraft.world.entity.EntityType;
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
    private static final Set<UUID> HUNTERS = new HashSet<>();
    private static final Set<UUID> VISIBLE_TO_EVERYONE = new HashSet<>();
    private static final Map<UUID, UUID> CHOSEN = new HashMap<>();

    public static boolean isHunter(UUID id) { return HUNTERS.contains(id); }
    public static void addHunter(ServerPlayer player) {
        HUNTERS.add(player.getUUID());
        player.getPersistentData().putBoolean(HUNTER_DATA_KEY, true);
        enableHunterFlight(player);
        retrack(player);
        HunterNetwork.broadcastHunterAppearance(player.getUUID(), true);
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
            boolean previouslyCouldFly = player.getPersistentData().getBoolean(PREVIOUS_MAYFLY_KEY);
            player.getAbilities().mayfly = previouslyCouldFly;
            if (!previouslyCouldFly) {
                player.getAbilities().flying = false;
            }
            player.getPersistentData().remove(PREVIOUS_MAYFLY_KEY);
            player.onUpdateAbilities();
        }
        retrack(player);
        HunterNetwork.broadcastHunterAppearance(id, false);
    }
    public static void restoreHunter(ServerPlayer player) {
        UUID id = player.getUUID();
        if (player.getPersistentData().getBoolean(HUNTER_DATA_KEY)) {
            HUNTERS.add(id);
            enableHunterFlight(player);
            HunterAuraEvents.clearTrail(player);
        } else {
            HUNTERS.remove(id);
        }
        retrack(player);
    }
    public static void copyHunterStatus(Player original, Player clone) {
        if (original.getPersistentData().contains(NEXT_CRACK_KEY)) {
            clone.getPersistentData().putLong(NEXT_CRACK_KEY, original.getPersistentData().getLong(NEXT_CRACK_KEY));
        }
        if (original.getPersistentData().getBoolean(HUNTER_DATA_KEY)) {
            clone.getPersistentData().putBoolean(HUNTER_DATA_KEY, true);
            if (original.getPersistentData().contains(PREVIOUS_MAYFLY_KEY)) {
                clone.getPersistentData().putBoolean(
                    PREVIOUS_MAYFLY_KEY,
                    original.getPersistentData().getBoolean(PREVIOUS_MAYFLY_KEY)
                );
            }
            if (original.getPersistentData().getBoolean(AURA_ENABLED_KEY)) {
                clone.getPersistentData().putBoolean(AURA_ENABLED_KEY, true);
            }
            if (original.getPersistentData().getBoolean(STARE_AURA_ENABLED_KEY)) {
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
        return entity.getPersistentData().getBoolean(EFFECT_TEST_NPC_KEY);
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
        return hunter.getPersistentData().getBoolean(AURA_ENABLED_KEY);
    }

    public static void setAuraEnabled(ServerPlayer hunter, boolean enabled) {
        hunter.getPersistentData().putBoolean(AURA_ENABLED_KEY, enabled);
    }

    public static boolean isStareAuraEnabled(Entity hunter) {
        return hunter.getPersistentData().getBoolean(STARE_AURA_ENABLED_KEY);
    }

    public static void setStareAuraEnabled(ServerPlayer hunter, boolean enabled) {
        hunter.getPersistentData().putBoolean(STARE_AURA_ENABLED_KEY, enabled);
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
        ServerPlayer target = hunter.server.getPlayerList().getPlayer(targetId);
        if (target != null) {
            hunter.sendSystemMessage(Component.literal(
                "Appearing to " + target.getGameProfile().getName()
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
        long now = hunter.server.overworld().getGameTime();
        if (now < hunter.getPersistentData().getLong(NEXT_CRACK_KEY)) return;
        ServerLevel level = hunter.serverLevel();
        if (HunterTrailData.get(level).startCracks(level, hunter.blockPosition())) {
            hunter.getPersistentData().putLong(NEXT_CRACK_KEY, now + CRACK_COOLDOWN_TICKS);
        }
    }

    public static final int BLIND_COST = 5;
    public static final int SET_TIME_COST = 5;
    public static final int LIGHTNING_COST = 50;
    public static final int DELETE_CHUNK_COST = 100;
    public static final int CHUNK_DELETION_CHARGE_TICKS = 60;
    private static final Map<PendingChunkDeletion, Long> PENDING_CHUNK_DELETIONS = new HashMap<>();

    public static boolean strikeLightning(ServerPlayer hunter, ServerPlayer target) {
        if (target == null || target == hunter || !target.isAlive() || target.isSpectator()) {
            return false;
        }

        AngerData anger = AngerData.get(hunter.server);
        if (!anger.trySpend(LIGHTNING_COST)) {
            return false;
        }

        LightningBolt lightning = EntityType.LIGHTNING_BOLT.create(target.serverLevel());
        if (lightning == null) {
            anger.add(LIGHTNING_COST);
            return false;
        }
        lightning.moveTo(target.getX(), target.getY(), target.getZ());
        lightning.setCause(hunter);
        target.serverLevel().addFreshEntity(lightning);
        return true;
    }

    /** Starts the sky-beam animation before clearing the chunk. */
    public static boolean beginChunkDeletion(ServerPlayer hunter) {
        AngerData anger = AngerData.get(hunter.server);
        if (!anger.trySpend(DELETE_CHUNK_COST)) {
            return false;
        }

        ChunkPos chunkPos = hunter.chunkPosition();
        PendingChunkDeletion pending = new PendingChunkDeletion(
            hunter.serverLevel().dimension().location(), chunkPos.x, chunkPos.z);
        if (PENDING_CHUNK_DELETIONS.putIfAbsent(
                pending, (long) hunter.server.getTickCount() + CHUNK_DELETION_CHARGE_TICKS) != null) {
            anger.add(DELETE_CHUNK_COST);
            return false;
        }
        HunterNetwork.broadcastChunkDeletionStart(
            hunter, chunkPos.x, chunkPos.z, CHUNK_DELETION_CHARGE_TICKS);
        return true;
    }

    public static void tickChunkDeletions(MinecraftServer server) {
        long currentTick = server.getTickCount();
        Iterator<Map.Entry<PendingChunkDeletion, Long>> iterator =
            PENDING_CHUNK_DELETIONS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<PendingChunkDeletion, Long> entry = iterator.next();
            if (entry.getValue() > currentTick) {
                continue;
            }

            PendingChunkDeletion pending = entry.getKey();
            ServerLevel level = null;
            for (ServerLevel candidate : server.getAllLevels()) {
                if (candidate.dimension().location().equals(pending.dimension())) {
                    level = candidate;
                    break;
                }
            }
            if (level != null) {
                deleteChunk(level, new ChunkPos(pending.chunkX(), pending.chunkZ()));
            }
            iterator.remove();
        }
    }

    /** Clears the chunk containing the hunter immediately, without removing players. */
    public static boolean deleteCurrentChunk(ServerPlayer hunter) {
        AngerData anger = AngerData.get(hunter.server);
        if (!anger.trySpend(DELETE_CHUNK_COST)) {
            return false;
        }

        deleteChunk(hunter.serverLevel(), hunter.chunkPosition());
        return true;
    }

    private static void deleteChunk(ServerLevel level, ChunkPos chunkPos) {
        LevelChunk chunk = level.getChunk(chunkPos.x, chunkPos.z);
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight();
        BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();

        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                for (int y = minY; y < maxY; y++) {
                    if ((y & 15) == 0 && chunk.getSection(chunk.getSectionIndex(y)).hasOnlyAir()) {
                        y += 15;
                        continue;
                    }
                    blockPos.set(x, y, z);
                    if (!level.getBlockState(blockPos).isAir()) {
                        level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }

        AABB chunkBounds = new AABB(minX, minY, minZ, minX + 16, maxY, minZ + 16);
        for (Entity entity : level.getEntities((Entity) null, chunkBounds,
                entity -> !(entity instanceof ServerPlayer))) {
            entity.discard();
        }
        chunk.setUnsaved(true);
        HunterNetwork.broadcastChunkInfection(
            level.dimension().location(), chunkPos.x, chunkPos.z);
    }

    private record PendingChunkDeletion(ResourceLocation dimension, int chunkX, int chunkZ) {
    }

    public static boolean setWorldTimeOfDay(ServerPlayer hunter, long timeOfDay) {
        if (timeOfDay < 0 || timeOfDay >= 24_000) {
            throw new IllegalArgumentException("Time of day must be between 0 and 23999.");
        }

        AngerData anger = AngerData.get(hunter.server);
        if (!anger.trySpend(SET_TIME_COST)) {
            return false;
        }

        long currentDayTime = hunter.server.overworld().getDayTime();
        long currentDayStart = currentDayTime - Math.floorMod(currentDayTime, 24_000L);
        hunter.server.overworld().setDayTime(currentDayStart + timeOfDay);
        return true;
    }

    public static ServerPlayer blindNearestPlayer(ServerPlayer hunter) {
        ServerPlayer target = hunter.serverLevel().players().stream()
            .filter(p -> p != hunter)
            .filter(p -> p.distanceToSqr(hunter) <= 25.0)
            .min(Comparator.comparingDouble(p -> p.distanceToSqr(hunter)))
            .orElse(null);
        if (target == null) {
            return null;
        }

        AngerData anger = AngerData.get(hunter.server);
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
        ServerChunkCache cache = hunter.serverLevel().getChunkSource();
        cache.removeEntity(hunter);
        cache.addEntity(hunter);
    }

    static void stopTracking(ServerPlayer player) {
        player.serverLevel().getChunkSource().removeEntity(player);
    }

    static void startTracking(ServerPlayer player) {
        player.serverLevel().getChunkSource().addEntity(player);
    }

    static void enableHunterFlight(ServerPlayer hunter) {
        if (!hunter.getPersistentData().contains(PREVIOUS_MAYFLY_KEY)) {
            hunter.getPersistentData().putBoolean(PREVIOUS_MAYFLY_KEY, hunter.getAbilities().mayfly);
        }
        hunter.getAbilities().mayfly = true;
        hunter.onUpdateAbilities();
    }
}
