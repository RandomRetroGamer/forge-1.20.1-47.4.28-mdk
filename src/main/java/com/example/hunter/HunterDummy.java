package com.example.hunter;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;

public class HunterDummy extends Villager {
    public HunterDummy(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }
}
