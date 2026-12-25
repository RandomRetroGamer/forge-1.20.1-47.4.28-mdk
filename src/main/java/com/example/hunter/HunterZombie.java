package com.example.hunter;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;

public class HunterZombie extends Zombie {
    public HunterZombie(EntityType<? extends Zombie> type, Level level) { super(type, level); }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel level) {
            HunterZombies.tick(this, level);
            if (isRemoved()) return;
        }
        super.tick();
    }

    @Override
    protected boolean isSunSensitive() { return false; }
}
