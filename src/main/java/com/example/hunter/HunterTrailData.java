package com.example.hunter;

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
    private static final BlockState TRAIL_STATE = Blocks.BLACK_CONCRETE.defaultBlockState();
    private final Map<BlockPos, RestoreEntry> temporaryBlocks = new HashMap<>();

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
        BlockPos immutablePos = pos.immutable();
        RestoreEntry existing = temporaryBlocks.get(immutablePos);
        if (existing != null && level.getBlockState(immutablePos).equals(TRAIL_STATE)) {
            existing.owners.put(owner, level.getGameTime() + TRAIL_DURATION_TICKS);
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
        entry.owners.put(owner, level.getGameTime() + TRAIL_DURATION_TICKS);
        temporaryBlocks.put(immutablePos, entry);
        if (!level.setBlock(immutablePos, TRAIL_STATE, 3)) {
            temporaryBlocks.remove(immutablePos);
            setDirty();
            return false;
        }
        setDirty();
        return true;
    }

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
            if (entry.getValue().owners.isEmpty()) {
                restoreBlock(level, entry.getKey(), entry.getValue());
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
            if (entry.getValue().owners.isEmpty()) {
                restoreBlock(level, entry.getKey(), entry.getValue());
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

    private static void restoreBlock(ServerLevel level, BlockPos pos, RestoreEntry entry) {
        if (level.getBlockState(pos).equals(TRAIL_STATE)) {
            level.setBlock(pos, entry.originalState, 3);
        }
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
