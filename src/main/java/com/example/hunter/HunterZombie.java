package com.example.hunter;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;

public class HunterZombie extends Zombie {
    private List<HunterZombie> horde;

    public HunterZombie(EntityType<? extends Zombie> type, Level level) { super(type, level); }

    // No vanilla retaliation, villager, golem, turtle or turtle-egg goals.
    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new ZombieAttackGoal(this, 1.0, true));
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return target instanceof ServerPlayer player && player.isAlive() && !player.isCreative()
            && !player.isSpectator() && !HunterManager.isHunter(player.getUUID()) && super.canAttack(player);
    }

    @Override
    public void setTarget(LivingEntity target) {
        super.setTarget(target != null && canAttack(target) ? target : null);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        return target instanceof ServerPlayer player && canAttack(player) && super.doHurtTarget(level, player);
    }

    void joinHorde(List<HunterZombie> group) {
        horde = group;
        group.add(this);
    }

    void dismissHorde() {
        if (horde == null) discard();
        else horde.forEach(HunterZombie::discard);
    }

    // Temporary summons must not come back from an unloaded chunk after the hunt ends.
    @Override public boolean shouldBeSaved() { return horde == null && super.shouldBeSaved(); }
    @Override protected boolean convertsInWater() { return false; }
    @Override protected boolean convertsWhenFreezing() { return false; }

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
