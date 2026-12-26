package com.example.hunter;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class AngerEvents {
    static final int ADULT_POINTS = 1;
    static final int BABY_POINTS = 2;
    static final int TAMED_POINTS = 5;
    static final int ADULT_VILLAGER_POINTS = 10;
    static final int BABY_VILLAGER_POINTS = 20;

    @SubscribeEvent
    public static void onCreatureKilled(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer)
                || killer.level().getServer().getPlayerList().getPlayer(killer.getUUID()) != killer) {
            return;
        }
        // The god killing animals shouldn't anger himself
        if (HunterManager.isHunter(killer.getUUID())) {
            return;
        }

        int points;
        if (event.getEntity() instanceof Villager villager) {
            points = villager.isBaby() ? BABY_VILLAGER_POINTS : ADULT_VILLAGER_POINTS;
        } else if (event.getEntity() instanceof Animal animal) {
            points = animal instanceof TamableAnimal tamable && tamable.isTame() ? TAMED_POINTS
                : animal.isBaby() ? BABY_POINTS
                : ADULT_POINTS;
        } else {
            return;
        }
        AngerData.get(killer.level().getServer()).addPlayerPoints(points);
    }

    @SubscribeEvent
    public static void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || player.level().isClientSide()
                || player.level().getServer().getPlayerList().getPlayer(player.getUUID()) != player
                || HunterManager.isHunter(player.getUUID())) {
            return;
        }

        ItemStack smelted = event.getSmelting();
        if (smelted.is(Items.IRON_INGOT)
                || smelted.is(Items.GOLD_INGOT)
                || smelted.is(Items.COPPER_INGOT)
                || smelted.is(Items.NETHERITE_SCRAP)) {
            AngerData.get(player.level().getServer()).addSmeltedOres(smelted.getCount());
        } else if (smelted.has(net.minecraft.core.component.DataComponents.FOOD)) {
            AngerData.get(player.level().getServer()).addCookedFood(smelted.getCount());
        }
    }

    private AngerEvents() {
    }
}
