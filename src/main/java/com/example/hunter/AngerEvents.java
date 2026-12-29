package com.example.hunter;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter")
public final class AngerEvents {
    static final int ADULT_POINTS = 1;
    static final int BABY_POINTS = 2;
    static final int TAMED_POINTS = 5;
    static final int ADULT_VILLAGER_POINTS = 10;
    static final int BABY_VILLAGER_POINTS = 20;

    private static boolean earnsAnger(Entity entity) {
        return entity instanceof ServerPlayer player && !HunterManager.isHunter(player.getUUID())
            && player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == player;
    }

    @SubscribeEvent(priority = Priority.LOWEST)
    public static void onCreatureKilled(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;

        int points;
        if (event.getEntity() instanceof Villager villager) {
            Entity killer = event.getSource().getEntity();
            if (villager instanceof HunterDummy || !earnsAnger(killer != null ? killer : villager.getKillCredit())) return;
            points = villager.isBaby() ? BABY_VILLAGER_POINTS : ADULT_VILLAGER_POINTS;
        } else if (event.getEntity() instanceof Animal animal) {
            points = animal instanceof TamableAnimal tamable && tamable.isTame() ? TAMED_POINTS
                : animal.isBaby() ? BABY_POINTS
                : ADULT_POINTS;
        } else {
            return;
        }
        AngerData.get(level.getServer()).addPlayerPoints(points);
    }

    @SubscribeEvent(priority = Priority.LOWEST)
    public static void onOreMined(BlockEvent.BreakEvent event) {
        if (event.getResult().isDenied() || !(event.getState().is(BlockTags.ORES) || event.getState().is(Tags.Blocks.ORES))
                || !(event.getPlayer() instanceof ServerPlayer player) || player.preventsBlockDrops()
                || !earnsAnger(player) || !event.getState().canHarvestBlock(player.level(), event.getPos(), player)) return;
        AngerData.get(player.level().getServer()).addOres(1);
    }

    @SubscribeEvent
    public static void onEat(VanillaGameEvent event) {
        // The server emits EAT once on consumption, including cake slices, not on each use tick.
        if (event.getVanillaEvent() == GameEvent.EAT.get() && event.getCause() instanceof ServerPlayer player
                && earnsAnger(player)) {
            AngerData.get(player.level().getServer()).addPlayerPoints(1);
        }
    }

    @SubscribeEvent
    public static void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !earnsAnger(player)) {
            return;
        }

        ItemStack smelted = event.getSmelting();
        if (smelted.is(Items.IRON_INGOT)
                || smelted.is(Items.GOLD_INGOT)
                || smelted.is(Items.COPPER_INGOT)
                || smelted.is(Items.NETHERITE_SCRAP)
                || smelted.is(Items.COAL) || smelted.is(Items.DIAMOND) || smelted.is(Items.EMERALD)
                || smelted.is(Items.LAPIS_LAZULI) || smelted.is(Items.REDSTONE) || smelted.is(Items.QUARTZ)) {
            AngerData.get(player.level().getServer()).addOres(smelted.getCount());
        } else if (smelted.has(net.minecraft.core.component.DataComponents.FOOD)) {
            AngerData.get(player.level().getServer()).addCookedFood(smelted.getCount());
        }
    }

    private AngerEvents() {
    }
}
