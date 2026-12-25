package com.example.hunter;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;

public class HunterDummy extends Villager {
    // Server-thread only. Includes dummies restored from saved chunks.
    static final Set<HunterDummy> LOADED = new HashSet<>();

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level() instanceof ServerLevel) LOADED.add(this);
    }

    @Override
    public void onRemovedFromLevel() {
        if (level() instanceof ServerLevel) LOADED.remove(this);
        super.onRemovedFromLevel();
    }

    public HunterDummy(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }
}
