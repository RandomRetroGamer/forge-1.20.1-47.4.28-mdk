package com.example.hunter;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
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
        anger.addSmeltedOres(9);
        anger.addCookedFood(6);
        var codec = AngerData.TYPE.codec();
        var restored = codec.parse(ops, codec.encodeStart(ops, anger).getOrThrow()).getOrThrow();
        restored.addSmeltedOres(1);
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
        test.assertTrue(MadGodStare.focus(viewer, dummy), "Clear path to mask");
        test.assertTrue(MadGodStare.isLookingAt(viewer, dummy),
            "Recover a large turn after capture");
        dummy.setPos(dummy.position().add(3, 0, 0));
        test.assertTrue(MadGodStare.focus(viewer, dummy) && viewer.getLookAngle().dot(
            MadGodStare.eyes(dummy).subtract(viewer.getEyePosition()).normalize()) > 0.99999, "Track moving mask");
        var cover = BlockPos.containing(viewer.getEyePosition().lerp(MadGodStare.eyes(dummy), 0.5));
        var original = level.getBlockState(cover);
        level.setBlockAndUpdate(cover, Blocks.STONE.defaultBlockState());
        test.assertTrue(!MadGodStare.focus(viewer, dummy), "Cover releases capture");
        level.setBlockAndUpdate(cover, original);
        viewer.setPos(dummy.position().add(0, 0, 31));
        test.assertTrue(!MadGodStare.focus(viewer, dummy), "Range releases capture");
        dummy.discard();
        test.assertTrue(!HunterDummy.LOADED.contains(dummy), "Dummy removal");
        test.spawn(HunterMod.HUNTER_ZOMBIE.get(), 0, 1, 0).discard();
        verifyPlayer(test);
        test.succeed();
    }

    @SuppressWarnings("removal") // This helper provides a real play connection for packet sends.
    private static void verifyPlayer(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        var viewer = (ServerPlayer) test.makeMockServerPlayer(GameType.SURVIVAL);
        player.getAbilities().mayfly = false;
        try {
            HunterManager.addHunter(player);
            test.assertTrue(player.getAbilities().mayfly, "Hunter flight");
            test.assertTrue(HunterManager.shouldHide(player, viewer), "Hidden from another player");
            test.assertTrue(!HunterManager.shouldHide(player, player), "Visible to self");
            HunterManager.setChosen(player, viewer.getUUID());
            test.assertTrue(!HunterManager.shouldHide(player, viewer), "Chosen viewer");
            HunterNetwork.openMenu(player);
            HunterManager.removeHunter(player);
            test.assertTrue(!player.getAbilities().mayfly, "Flight restored on removal");
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }
}
