package com.example.hunter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.saveddata.SavedDataType;
import java.util.ArrayList;
import java.util.List;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.levelgen.Heightmap;

/** World-wide anger pool. Saved with the overworld, so it survives restarts. */
public class AngerData extends SavedData {
    static final SavedDataType<AngerData> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath("hunter", "hunter_anger"), AngerData::new,
        CompoundTag.CODEC.xmap(AngerData::load, data -> data.save(new CompoundTag())), null);
    private static final int ORES_PER_POINT = 5;
    private static final int COOKED_FOOD_PER_POINT = 5;
    private static final Direction[] NEIGHBORS = Direction.values();
    private int points;
    private int oreCount;
    private int cookedFoodCount;
    private final List<CompoundTag> infections = new ArrayList<>();
    private record SiteKey(String dimension, long chunk) {}
    // Chunk watches are frequent. Index the same tags used by the round-robin sweep.
    private final Map<SiteKey, CompoundTag> sitesByChunk = new HashMap<>();
    private final List<CompoundTag> deletions = new ArrayList<>();
    private int nextSite;

    public AngerData() {
    }

    public static AngerData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(TYPE);
    }

    public static AngerData load(CompoundTag tag) {
        AngerData data = new AngerData();
        data.points = Math.max(0, tag.getIntOr("points", 0));
        data.oreCount = Math.floorMod(tag.getIntOr("smeltedOreCount", 0), ORES_PER_POINT);
        data.cookedFoodCount = Math.floorMod(tag.getIntOr("cookedFoodCount", 0), COOKED_FOOD_PER_POINT);
        ListTag sites = tag.getListOrEmpty("infections");
        for (int i = 0; i < sites.size(); i++) data.addSite(sites.getCompoundOrEmpty(i).copy());
        ListTag jobs = tag.getListOrEmpty("deletions");
        for (int i = 0; i < jobs.size(); i++) data.deletions.add(jobs.getCompoundOrEmpty(i).copy());
        return data;
    }

    private CompoundTag save(CompoundTag tag) {
        tag.putInt("points", points);
        tag.putInt("smeltedOreCount", oreCount);
        tag.putInt("cookedFoodCount", cookedFoodCount);
        ListTag sites = new ListTag();
        for (CompoundTag site : infections) sites.add(site.copy());
        tag.put("infections", sites);
        ListTag jobs = new ListTag();
        for (CompoundTag job : deletions) jobs.add(job.copy());
        tag.put("deletions", jobs);
        return tag;
    }

    public int get() {
        return points;
    }

    public void add(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Cannot add a negative anger amount.");
        }
        if (amount == 0) {
            return;
        }
        points = (int) Math.min(Integer.MAX_VALUE, (long) points + amount);
        setDirty();
    }

    /** Player-earned anger feeds existing infection sites, independently of spending. */
    public void addPlayerPoints(int amount) {
        add(amount);
        if (amount <= 0) return;
        for (CompoundTag site : infections) {
            site.putLong("earned", Math.min(310L, site.getLongOr("earned", 0L) + amount));
        }
        setDirty();
    }

    private void addSite(CompoundTag site) {
        infections.add(site);
        long chunk = ChunkPos.pack(site.getIntOr("x", 0) >> 4, site.getIntOr("z", 0) >> 4);
        sitesByChunk.put(new SiteKey(site.getStringOr("dimension", ""), chunk), site);
    }

    boolean queueDeletion(ServerLevel level, ChunkPos pos, int rimY) {
        String dimension = level.dimension().identifier().toString();
        for (CompoundTag job : deletions) {
            if (job.getLongOr("chunk", 0L) == pos.pack() && dimension.equals(job.getStringOr("dimension", ""))) {
                return false;
            }
        }
        if (!trySpend(HunterManager.DELETE_CHUNK_COST)) return false;
        CompoundTag job = new CompoundTag();
        job.putString("dimension", dimension);
        job.putLong("chunk", pos.pack());
        job.putInt("rimY", rimY);
        job.putLong("due", level.getGameTime() + HunterManager.CHUNK_DELETION_CHARGE_TICKS);
        job.putInt("nextY", level.getMaxY());
        deletions.add(job);
        setDirty();
        HunterNetwork.sendChunkEffect(PacketDistributor.TRACKING_CHUNK.with(level.getChunk(pos.x(), pos.z())),
            level.dimension().identifier(), pos, rimY, false, 0);
        return true;
    }

    void syncChunkEffect(ServerLevel level, ChunkPos pos, ServerPlayer player) {
        if (deletions.isEmpty() && infections.isEmpty()) return;
        Identifier id = level.dimension().identifier();
        String dimension = id.toString();
        for (CompoundTag job : deletions) {
            if (job.getLongOr("chunk", 0L) != pos.pack() || !dimension.equals(job.getStringOr("dimension", ""))) continue;
            long age = level.getGameTime() - job.getLongOr("due", 0L) + HunterManager.CHUNK_DELETION_CHARGE_TICKS;
            HunterNetwork.sendChunkEffect(PacketDistributor.PLAYER.with(player), id, pos,
                rimHeight(level, pos, job), false, age);
            return;
        }
        CompoundTag site = sitesByChunk.get(new SiteKey(dimension, pos.pack()));
        if (site != null) {
            long age = site.contains("infectedAt") ? level.getGameTime() - site.getLongOr("infectedAt", 0L) : Integer.MAX_VALUE;
            HunterNetwork.sendChunkEffect(PacketDistributor.PLAYER.with(player), id, pos,
                rimHeight(level, pos, site), true, age);
        }
    }

    private int rimHeight(ServerLevel level, ChunkPos pos, CompoundTag tag) {
        if (tag.contains("rimY")) return tag.getIntOr("rimY", 0);
        // Old holes have no heightmap left. Sample the adjacent lip without loading chunks.
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            int x = pos.getMiddleBlockX() + dir.getStepX() * 9;
            int z = pos.getMiddleBlockZ() + dir.getStepZ() * 9;
            var neighbor = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (neighbor == null) continue;
            int y = neighbor.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1;
            if (y <= level.getMinY()) continue;
            tag.putInt("rimY", y);
            setDirty();
            return y;
        }
        return level.getSeaLevel();
    }

    // One shared budget across dimensions. Unloaded jobs resume when their chunk returns.
    void tickDeletions(MinecraftServer server) {
        if (deletions.isEmpty()) return;
        var iterator = deletions.iterator();
        while (iterator.hasNext()) {
            CompoundTag job = iterator.next();
            Identifier id = Identifier.tryParse(job.getStringOr("dimension", ""));
            if (id == null || job.getLong("chunk").isEmpty()
                    || job.getInt("nextY").isEmpty() || job.getLong("due").isEmpty()) continue;
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
            if (level == null || level.getGameTime() < job.getLongOr("due", 0L)) continue;
            ChunkPos pos = ChunkPos.unpack(job.getLongOr("chunk", 0L));
            var chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk == null) continue;
            int next = HunterManager.clearLayers(level, chunk, job.getIntOr("nextY", 0));
            if (next < level.getMinY()) {
                iterator.remove();
                int rimY = rimHeight(level, pos, job);
                startInfection(level, pos, rimY);
                HunterNetwork.sendChunkEffect(PacketDistributor.TRACKING_CHUNK.with(chunk),
                    id, pos, rimY, true, 0);
            } else job.putInt("nextY", next);
            setDirty();
            break;
        }
    }

    private void startInfection(ServerLevel level, ChunkPos pos, int rimY) {
        String dimension = level.dimension().identifier().toString();
        CompoundTag site = sitesByChunk.get(new SiteKey(dimension, pos.pack()));
        if (site == null) {
            site = new CompoundTag();
            site.putString("dimension", dimension);
            site.putInt("x", pos.getMinBlockX());
            site.putInt("z", pos.getMinBlockZ());
            addSite(site);
        }
        site.putInt("rimY", rimY);
        site.putLong("infectedAt", level.getGameTime());
    }

    /** Sweep a bounded area in small batches, growing roots first and filling behind them. */
    public void tickInfections(MinecraftServer server) {
        // Rotate between sites so one large sweep cannot starve other loaded sites.
        int count = infections.size();
        for (int checked = 0; checked < Math.min(count, 16); checked++) {
            CompoundTag site = infections.get(nextSite);
            nextSite = (nextSite + 1) % count;
            int stage = 1 + (int) (site.getLongOr("earned", 0L) / 10);
            if (site.getIntOr("rootSweepStage", 0) >= stage) continue;
            Identifier id = Identifier.tryParse(site.getStringOr("dimension", ""));
            if (id == null) continue;
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
            int originX = site.getIntOr("x", 0);
            int originZ = site.getIntOr("z", 0);
            if (level == null || !level.hasChunk(originX >> 4, originZ >> 4)) continue;
            // Snapshot the stage for this sweep, so new points don't interrupt it.
            int sweepStage = site.getIntOr("rootWorkingStage", 0);
            if (sweepStage == 0) {
                sweepStage = stage;
                site.putInt("rootWorkingStage", sweepStage);
            }
            int index = site.getIntOr("rootIndex", 0);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int side = 16 + 2 * sweepStage;
            int limit = side * side;
            long start = System.nanoTime();
            for (int processed = 0; processed < 64 && index < limit; processed++, index++) {
                if (processed > 0 && System.nanoTime() - start >= 2_000_000L) break;
                int dx = index % side - sweepStage;
                int dz = index / side - sweepStage;
                int distance = Math.max(Math.max(-dx, dx - 15), Math.max(-dz, dz - 15));
                if (distance < 1 || distance > sweepStage) continue;
                if (distance > 1 && !onRimFracture(dx, dz, distance, sweepStage)) continue;
                int worldX = originX + dx;
                int worldZ = originZ + dz;
                if (!level.hasChunk(worldX >> 4, worldZ >> 4)) continue;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, worldX, worldZ) - 1;
                if (top < level.getMinY()) continue;
                boolean clearedTree = false;
                // Trees can extend above the ground and across several columns.
                for (int y = top; y >= level.getMinY(); y--) {
                    pos.set(worldX, y, worldZ);
                    var state = level.getBlockState(pos);
                    if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) {
                        clearTree(level, pos.immutable());
                        clearedTree = true;
                    } else if (!state.isAir() && state.isCollisionShapeFullBlock(level, pos)) {
                        break;
                    }
                }
                if (clearedTree) top = level.getHeight(Heightmap.Types.WORLD_SURFACE, worldX, worldZ) - 1;
                int bottom = distance == 1 ? level.getMinY() : Math.max(level.getMinY(), top - 1);
                for (int y = top; y >= bottom; y--) {
                    pos.set(worldX, y, worldZ);
                    var state = level.getBlockState(pos);
                    if (state.is(HunterMod.CORRUPTED_BLOCK.get())) {
                        HunterTrailData.get(level).makePermanent(pos);
                    } else if (!state.isAir()
                            && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0) {
                        level.setBlock(pos, HunterMod.CORRUPTED_BLOCK.get().defaultBlockState(), 3);
                    }
                }
            }
            if (index >= limit) {
                site.putInt("rootSweepStage", sweepStage);
                site.putInt("rootWorkingStage", 0);
                index = 0;
            }
            site.putInt("rootIndex", index);
            setDirty();
            break;
        }
    }

    private static boolean onRimFracture(int x, int z, int depth, int stage) {
        boolean eastWest = Math.max(-x, x - 15) == depth;
        int along = eastWest ? z : x;
        // Mirror the two spire anchors on each face. Grow straight runs joined by
        // square elbows, with a short barb peeling off between successive turns.
        int offset = along < 8 ? 7 - along : along - 8;
        int sidePhase = (eastWest ? 2 : 0) + ((eastWest ? x : z) < 0 ? 1 : 0);
        int step = depth + sidePhase + (along < 8 ? 0 : 2);
        int center = 1 + 2 * (step / 7);
        int inner = step % 7 == 0 ? center - 2 : center;
        int outer = step % 7 == 4 ? center + 3 : center;
        int thickness = Math.min(2, (stage - depth) / 8);
        return offset >= inner - thickness && offset <= outer + thickness;
    }

    /** Remove connected natural logs and leaves without loading distant chunks. */
    private static void clearTree(ServerLevel level, BlockPos start) {
        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        pending.add(start);
        while (!pending.isEmpty() && seen.size() < 2048) {
            BlockPos current = pending.removeFirst();
            if (!seen.add(current) || !level.hasChunk(current.getX() >> 4, current.getZ() >> 4)) continue;
            var state = level.getBlockState(current);
            if ((!state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES))
                    || state.hasBlockEntity() || state.getDestroySpeed(level, current) < 0) continue;
            if (!level.setBlock(current, Blocks.AIR.defaultBlockState(), 3)) continue;
            for (Direction direction : NEIGHBORS) pending.addLast(current.relative(direction));
        }
    }

    String progress() {
        return "Anger: " + points + " | Ores: " + oreCount + "/" + ORES_PER_POINT
            + " | Cooked food: " + cookedFoodCount + "/" + COOKED_FOOD_PER_POINT;
    }

    // Mined and smelted ores share progress. Keep the original save key for existing worlds.
    public void addOres(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Cannot add a negative ore amount.");
        }
        if (amount == 0) {
            return;
        }

        long total = (long) oreCount + amount;
        int pointsEarned = (int) (total / ORES_PER_POINT);
        oreCount = (int) (total % ORES_PER_POINT);
        if (pointsEarned > 0) {
            addPlayerPoints(pointsEarned);
        } else {
            setDirty();
        }
    }

    public void addCookedFood(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Cannot add a negative cooked food amount.");
        }
        if (amount == 0) {
            return;
        }

        long total = (long) cookedFoodCount + amount;
        int pointsEarned = (int) (total / COOKED_FOOD_PER_POINT);
        cookedFoodCount = (int) (total % COOKED_FOOD_PER_POINT);
        if (pointsEarned > 0) {
            addPlayerPoints(pointsEarned);
        } else {
            setDirty();
        }
    }

    public void set(int amount) {
        points = Math.max(0, amount);
        setDirty();
    }

    /** Spends points only if there are enough. Returns true on success. */
    public boolean trySpend(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Cannot spend a negative anger amount.");
        }
        if (points < amount) {
            return false;
        }
        points -= amount;
        setDirty();
        return true;
    }
}
