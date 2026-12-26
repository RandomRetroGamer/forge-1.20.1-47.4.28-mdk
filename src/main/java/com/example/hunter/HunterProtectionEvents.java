package com.example.hunter;

import com.example.hunter.mixin.FoodDataAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class HunterProtectionEvents {
    @SubscribeEvent
    public static void onTargetChange(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide()
                || !(event.getEntity() instanceof Mob mob)
                || !(mob instanceof Enemy)
                || !(event.getNewTarget() instanceof ServerPlayer target)
                || !HunterManager.isHunter(target.getUUID())) {
            return;
        }

        event.setNewTarget(null);
    }

    @SubscribeEvent
    public static boolean onHunterAttacked(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide()
                || !(event.getEntity() instanceof ServerPlayer target)
                || !HunterManager.isHunter(target.getUUID())) {
            return false;
        }

        Mob attacker = getMonsterAttacker(event.getSource().getEntity());
        if (attacker == null) {
            attacker = getMonsterAttacker(event.getSource().getDirectEntity());
        }
        if (attacker != null && attacker.getTarget() == target) {
            attacker.setTarget(null);
        }
        return true;
    }

    @SubscribeEvent
    public static void onHunterTick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player() instanceof ServerPlayer player)
                || !HunterManager.isHunter(player.getUUID())) {
            return;
        }

        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(20.0F);
        ((FoodDataAccessor) player.getFoodData()).hunter$setExhaustion(0.0F);
    }

    private static Mob getMonsterAttacker(Entity entity) {
        if (entity instanceof Mob mob && mob instanceof Enemy) {
            return mob;
        }
        if (entity instanceof Projectile projectile
                && projectile.getOwner() instanceof Mob mob
                && mob instanceof Enemy) {
            return mob;
        }
        return null;
    }

    private HunterProtectionEvents() {
    }
}
