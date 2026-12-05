package com.example.hunter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** World-wide anger pool. Saved with the overworld, so it survives restarts. */
public class AngerData extends SavedData {
    private static final String NAME = "hunter_anger";
    private static final int ORES_PER_POINT = 5;
    private static final int COOKED_FOOD_PER_POINT = 5;
    private int points;
    private int smeltedOreCount;
    private int cookedFoodCount;

    public AngerData() {
    }

    public static AngerData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(AngerData::load, AngerData::new, NAME);
    }

    public static AngerData load(CompoundTag tag) {
        AngerData data = new AngerData();
        data.points = tag.getInt("points");
        data.smeltedOreCount = Math.floorMod(tag.getInt("smeltedOreCount"), ORES_PER_POINT);
        data.cookedFoodCount = Math.floorMod(tag.getInt("cookedFoodCount"), COOKED_FOOD_PER_POINT);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("points", points);
        tag.putInt("smeltedOreCount", smeltedOreCount);
        tag.putInt("cookedFoodCount", cookedFoodCount);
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

    public void addSmeltedOres(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Cannot add a negative smelted ore amount.");
        }
        if (amount == 0) {
            return;
        }

        long total = (long) smeltedOreCount + amount;
        int pointsEarned = (int) (total / ORES_PER_POINT);
        smeltedOreCount = (int) (total % ORES_PER_POINT);
        if (pointsEarned > 0) {
            add(pointsEarned);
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
            add(pointsEarned);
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
