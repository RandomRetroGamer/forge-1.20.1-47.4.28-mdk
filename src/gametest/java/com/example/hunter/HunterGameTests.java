package com.example.hunter;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.waypoints.WaypointTransmitter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

@Mod.EventBusSubscriber(modid = "hunter")
public final class HunterGameTests {
    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath("hunter", "port"),
            () -> HunterGameTests::verifyPort);
    }

    private static void verifyPort(GameTestHelper test) {
        var level = test.getLevel();
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var anger = new AngerData();
        anger.addOres(9);
        anger.addCookedFood(6);
        var codec = AngerData.TYPE.codec();
        var restored = codec.parse(ops, codec.encodeStart(ops, anger).getOrThrow()).getOrThrow();
        restored.addOres(1);
        restored.addCookedFood(4);
        test.assertTrue(restored.get() == 4 && restored.trySpend(4) && !restored.trySpend(1), "Anger round trip");

        var pos = test.absolutePos(new BlockPos(0, 0, 0));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        var trail = HunterTrailData.load(new CompoundTag());
        UUID owner = UUID.randomUUID();
        test.assertTrue(trail.blacken(level, pos, owner), "Trail placement");
        var trailCodec = HunterTrailData.TYPE.codec();
        var loaded = trailCodec.parse(ops, trailCodec.encodeStart(ops, trail).getOrThrow()).getOrThrow();
        loaded.clearOwner(level, owner);
        test.assertTrue(level.getBlockState(pos).is(Blocks.STONE), "Trail ownership and restoration");

        var target = test.spawn(HunterMod.TEST_PLAYER.get(), 0, 1, 0);
        target.setLost(4);
        test.assertTrue(MadGodLimbs.isDown(target), "Limb target downed state");
        target.discard();
        var dummy = test.spawn(HunterMod.DUMMY.get(), 0, 1, 0);
        test.assertTrue(HunterDummy.LOADED.contains(dummy), "Dummy tracking");
        var viewer = test.makeMockPlayer(GameType.SURVIVAL);
        // Test in open air above the structure's invisible barrier walls.
        dummy.setPos(dummy.position().add(0, 12, 0));
        viewer.setPos(dummy.position().add(0, 0, -5));
        viewer.setYRot(175);
        viewer.setXRot(70);
        test.assertTrue(!MadGodStare.isLookingAt(viewer, dummy), "No capture before looking");
        test.assertTrue(!MadGodStare.focus(viewer, dummy, 1), "Turning away breaks the hold");
        viewer.setYRot(0);
        viewer.setXRot(0);
        test.assertTrue(MadGodStare.focus(viewer, dummy, 1), "Clear path to mask");
        test.assertTrue(MadGodStare.isLookingAt(viewer, dummy),
            "Acquire the mask");
        dummy.setPos(dummy.position().add(3, 0, 0));
        for (int i = 0; i < 5; i++) test.assertTrue(MadGodStare.focus(viewer, dummy, 1), "Maintain hold");
        test.assertTrue(viewer.getLookAngle().dot(
            MadGodStare.eyes(dummy).subtract(viewer.getEyePosition()).normalize()) > 0.99999, "Track moving mask");
        var cover = BlockPos.containing(viewer.getEyePosition().lerp(MadGodStare.eyes(dummy), 0.5));
        var original = level.getBlockState(cover);
        level.setBlockAndUpdate(cover, Blocks.STONE.defaultBlockState());
        test.assertTrue(!MadGodStare.focus(viewer, dummy, 1), "Cover releases capture");
        level.setBlockAndUpdate(cover, original);
        viewer.setPos(dummy.position().add(0, 0, 31));
        test.assertTrue(!MadGodStare.focus(viewer, dummy, 1), "Range releases capture");
        dummy.discard();
        test.assertTrue(!HunterDummy.LOADED.contains(dummy), "Dummy removal");
        verifyPlayer(test);
        test.succeed();
    }

    @SuppressWarnings("removal") // This helper provides a real play connection for packet sends.
    private static void verifyPlayer(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        var viewer = (ServerPlayer) test.makeMockServerPlayer(GameType.SURVIVAL);
        player.getAbilities().mayfly = false;
        try {
            verifyAnger(test, player);
            HunterManager.addHunter(player);
            test.assertTrue(player.getAbilities().mayfly, "Hunter flight");
            test.assertTrue(HunterManager.shouldHide(player, viewer), "Hidden from another player");
            test.assertTrue(!HunterManager.shouldHide(player, player), "Visible to self");
            viewer.setPos(player.position().add(1, 0, 0));
            test.assertTrue(WaypointTransmitter.doesSourceIgnoreReceiver(player, viewer), "Hidden on locator bar");
            HunterManager.setChosen(player, viewer.getUUID());
            test.assertTrue(!HunterManager.shouldHide(player, viewer), "Chosen viewer");
            test.assertTrue(!WaypointTransmitter.doesSourceIgnoreReceiver(player, viewer), "Chosen viewer locator");
            HunterNetwork.openMenu(player);
            HunterManager.removeHunter(player);
            test.assertTrue(!player.getAbilities().mayfly, "Flight restored on removal");
            verifyZombies(test, player, viewer);
        } finally {
            if (HunterManager.isHunter(player.getUUID())) HunterManager.removeHunter(player);
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static void verifyAnger(GameTestHelper test, ServerPlayer player) {
        var level = test.getLevel();
        var anger = AngerData.get(level.getServer());
        int before = anger.get();
        player.getAbilities().instabuild = false;
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        var ore = test.absolutePos(BlockPos.ZERO);
        for (var block : new net.minecraft.world.level.block.Block[]{
                Blocks.IRON_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.COAL_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.COPPER_ORE}) {
            level.setBlockAndUpdate(ore, block.defaultBlockState());
            test.assertTrue(player.gameMode.destroyBlock(ore), "Harvest " + block);
        }
        test.assertTrue(anger.get() == before + 1, "Five ore blocks award one point");
        net.minecraftforge.event.ForgeEventFactory.firePlayerSmeltedEvent(player, new ItemStack(Items.GOLD_INGOT, 5));
        test.assertTrue(anger.get() == before + 2, "Smelting still awards points");
        new ItemStack(Items.BREAD, 3).finishUsingItem(level, player);
        test.assertTrue(anger.get() == before + 3, "One completed meal, not the whole stack");
        var cow = test.spawn(EntityTypes.COW, 0, 1, 0);
        cow.die(player.damageSources().playerAttack(player));
        test.assertTrue(anger.get() == before + 4, "Player kill counts once");
        var calf = test.spawn(EntityTypes.COW, 0, 1, 0);
        calf.setBaby(true);
        calf.die(player.damageSources().onFire());
        test.assertTrue(anger.get() == before + 6, "Environmental animal death and baby weighting");
        anger.set(before);
    }

    private static void verifyZombies(GameTestHelper test, ServerPlayer player, ServerPlayer viewer) {
        var zombie = test.spawn(HunterMod.HUNTER_ZOMBIE.get(), 0, 1, 0);
        var other = test.spawn(HunterMod.HUNTER_ZOMBIE.get(), 0, 1, 0);
        var unrelated = test.spawn(HunterMod.HUNTER_ZOMBIE.get(), 0, 1, 0);
        var horde = new java.util.ArrayList<HunterZombie>();
        zombie.joinHorde(horde);
        other.joinHorde(horde);
        var pig = test.spawn(EntityTypes.PIG, 0, 1, 0);
        zombie.setTarget(pig);
        test.assertTrue(zombie.getTarget() == null && !zombie.doHurtTarget(test.getLevel(), pig), "Animals are safe");
        zombie.setTarget(viewer);
        test.assertTrue(zombie.getTarget() == viewer, "Survival player is a valid target");
        player.die(player.damageSources().mobAttack(zombie));
        test.assertTrue(zombie.isRemoved() && other.isRemoved() && !unrelated.isRemoved(), "Only killer's horde dismissed");
        unrelated.discard();
        pig.discard();
    }
}
