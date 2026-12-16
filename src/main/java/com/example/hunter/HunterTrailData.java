package com.example.hunter;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

public final class HunterTrailData extends SavedData {
    private static final String DATA_NAME = "hunter_temporary_trail";
    private static final long TRAIL_DURATION_TICKS = 60;
    private static final long CRACK_DURATION_TICKS = 20 * 30;
    private static final BlockState TRAIL_STATE = Blocks.BLACK_CONCRETE.defaultBlockState();
    private final Map<BlockPos, RestoreEntry> temporaryBlocks = new HashMap<>();
    private final ArrayDeque<CrackTip> growingCracks = new ArrayDeque<>();

    public static HunterTrailData get(ServerLevel level) {
        return level.getDataStorage()
            .computeIfAbsent(HunterTrailData::load, HunterTrailData::new, DATA_NAME);
    }

    public static HunterTrailData load(CompoundTag tag) {
        HunterTrailData data = new HunterTrailData();
        ListTag blocks = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompound(i);
            BlockPos pos = BlockPos.of(block.getLong("pos"));
            BlockState originalState = NbtUtils.readBlockState(
                BuiltInRegistries.BLOCK.asLookup(), block.getCompound("state")
            );
            RestoreEntry entry = new RestoreEntry(originalState);
            ListTag owners = block.getList("owners", Tag.TAG_COMPOUND);
            for (int ownerIndex = 0; ownerIndex < owners.size(); ownerIndex++) {
                CompoundTag owner = owners.getCompound(ownerIndex);
                if (owner.hasUUID("id")) {
                    entry.owners.put(owner.getUUID("id"), owner.getLong("expires"));
                }
            }
            if (entry.owners.isEmpty() && block.contains("expires")) {
                entry.owners.put(new UUID(0, 0), block.getLong("expires"));
            }
            data.temporaryBlocks.put(pos, entry);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag blocks = new ListTag();
        temporaryBlocks.forEach((pos, entry) -> {
            CompoundTag block = new CompoundTag();
            block.putLong("pos", pos.asLong());
            block.put("state", NbtUtils.writeBlockState(entry.originalState));
            ListTag owners = new ListTag();
            entry.owners.forEach((ownerId, expiresAt) -> {
                CompoundTag owner = new CompoundTag();
                owner.putUUID("id", ownerId);
                owner.putLong("expires", expiresAt);
                owners.add(owner);
            });
            block.put("owners", owners);
            blocks.add(block);
        });
        tag.put("blocks", blocks);
        return tag;
    }

    public boolean blacken(ServerLevel level, BlockPos pos, UUID owner) {
        return blacken(level, pos, owner, TRAIL_DURATION_TICKS);
    }

    private boolean blacken(ServerLevel level, BlockPos pos, UUID owner, long duration) {
        if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return false;
        BlockPos immutablePos = pos.immutable();
        RestoreEntry existing = temporaryBlocks.get(immutablePos);
        if (existing != null && level.getBlockState(immutablePos).equals(TRAIL_STATE)) {
            existing.owners.put(owner, level.getGameTime() + duration);
            setDirty();
            return true;
        }
        if (existing != null) {
            temporaryBlocks.remove(immutablePos);
        }

        BlockState originalState = level.getBlockState(immutablePos);
        if (!canTemporarilyReplace(level, immutablePos, originalState)) {
            if (existing != null) {
                setDirty();
            }
            return false;
        }

        RestoreEntry entry = new RestoreEntry(originalState);
        entry.owners.put(owner, level.getGameTime() + duration);
        temporaryBlocks.put(immutablePos, entry);
        if (!level.setBlock(immutablePos, TRAIL_STATE, 3)) {
            temporaryBlocks.remove(immutablePos);
            setDirty();
            return false;
        }
        setDirty();
        return true;
    }

    public boolean startCracks(ServerLevel level, BlockPos feet) {
        UUID crackId = UUID.randomUUID(); // Independent of the hunter's walking trail.
        BlockPos origin = findSurface(level, feet, level.getMinBuildHeight());
        if (origin == null || !blacken(level, origin, crackId, CRACK_DURATION_TICKS)) return false;

        double rotation = level.random.nextDouble() * 2 * Math.PI;
        for (int arm = 0; arm < 5; arm++) {
            growingCracks.add(new CrackTip(origin, rotation + arm * 2 * Math.PI / 5,
                12 + level.random.nextInt(6), true, crackId));
        }
        return true;
    }

    private static BlockPos findSurface(ServerLevel level, BlockPos top, int bottomY) {
        if (!level.getWorldBorder().isWithinBounds(top)
                || level.getChunkSource().getChunkNow(top.getX() >> 4, top.getZ() >> 4) == null) return null;
        top = new BlockPos(top.getX(), Math.min(top.getY(), level.getMaxBuildHeight() - 1), top.getZ());
        bottomY = Math.max(bottomY, level.getMinBuildHeight());
        for (BlockPos pos = top; pos.getY() >= bottomY; pos = pos.below()) {
            BlockState state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty()) {
                return level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                    ? pos : null;
            }
        }
        return null;
    }

    // Take one step per tip, leaving all new tips for the next growth tick.
    public void growCracks(ServerLevel level) {
        for (int count = growingCracks.size(); count > 0; count--) {
            CrackTip tip = growingCracks.remove();
            double heading = tip.heading + (level.random.nextDouble() - 0.5) * 1.2;
            int dx = (int) Math.round(Math.cos(heading));
            int dz = (int) Math.round(Math.sin(heading));
            BlockPos next = findSurface(level, tip.pos.offset(dx, 1, dz), tip.pos.getY() - 1);
            if (next == null || !blacken(level, next, tip.owner, CRACK_DURATION_TICKS)) continue;
            if (tip.remaining > 1) {
                growingCracks.add(new CrackTip(next, heading, tip.remaining - 1, tip.main, tip.owner));
            }
            if (tip.main && tip.remaining == 9) {
                double fork = heading + (level.random.nextBoolean() ? 1.1 : -1.1);
                growingCracks.add(new CrackTip(next, fork, 6, false, tip.owner));
            }
        }
    }

    private record CrackTip(BlockPos pos, double heading, int remaining, boolean main, UUID owner) {}

    public void restoreExpired(ServerLevel level) {
        long gameTime = level.getGameTime();
        Iterator<Map.Entry<BlockPos, RestoreEntry>> iterator = temporaryBlocks.entrySet().iterator();
        boolean changed = false;
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, RestoreEntry> entry = iterator.next();
            Iterator<Long> ownerExpirations = entry.getValue().owners.values().iterator();
            while (ownerExpirations.hasNext()) {
                if (ownerExpirations.next() <= gameTime) {
                    ownerExpirations.remove();
                    changed = true;
                }
            }
            if (entry.getValue().owners.isEmpty() && restoreBlock(level, entry.getKey(), entry.getValue())) {
                iterator.remove();
                changed = true;
            }
        }
        if (changed) {
            setDirty();
        }
    }

    public void clearOwner(ServerLevel level, UUID owner) {
        Iterator<Map.Entry<BlockPos, RestoreEntry>> iterator = temporaryBlocks.entrySet().iterator();
        boolean changed = false;
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, RestoreEntry> entry = iterator.next();
            if (entry.getValue().owners.remove(owner) == null) {
                continue;
            }
            changed = true;
            if (entry.getValue().owners.isEmpty() && restoreBlock(level, entry.getKey(), entry.getValue())) {
                iterator.remove();
            }
        }
        if (changed) {
            setDirty();
        }
    }

    public static void clearHunterTrail(ServerPlayer hunter) {
        for (ServerLevel level : hunter.server.getAllLevels()) {
            get(level).clearOwner(level, hunter.getUUID());
        }
    }

    private static boolean restoreBlock(ServerLevel level, BlockPos pos, RestoreEntry entry) {
        // Keep the saved entry until the chunk returns rather than loading it for cleanup.
        if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return false;
        if (level.getBlockState(pos).equals(TRAIL_STATE)) {
            return level.setBlock(pos, entry.originalState, 3);
        }
        return true;
    }

    private static boolean canTemporarilyReplace(ServerLevel level, BlockPos pos, BlockState state) {
        return !state.isAir()
            && !state.equals(TRAIL_STATE)
            && !state.hasBlockEntity()
            && level.getBlockEntity(pos) == null
            && state.getDestroySpeed(level, pos) >= 0.0F
            && state.isSolidRender(level, pos)
            && state.getFluidState().isEmpty();
    }

    private static final class RestoreEntry {
        private final BlockState originalState;
        private final Map<UUID, Long> owners = new HashMap<>();

        private RestoreEntry(BlockState originalState) {
            this.originalState = originalState;
        }
    }

    private HunterTrailData() {
    }
}
