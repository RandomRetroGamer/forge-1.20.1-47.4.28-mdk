package com.example.hunter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** World-wide anger pool. Saved with the overworld, so it survives restarts. */
public class AngerData extends SavedData {
    private static final String NAME = "hunter_anger";
    private int points;

    public AngerData() {
    }

    public static AngerData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(AngerData::load, AngerData::new, NAME);
    }

    public static AngerData load(CompoundTag tag) {
        AngerData data = new AngerData();
        data.points = tag.getInt("points");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("points", points);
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
        points = Math.addExact(points, amount);
        setDirty();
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
