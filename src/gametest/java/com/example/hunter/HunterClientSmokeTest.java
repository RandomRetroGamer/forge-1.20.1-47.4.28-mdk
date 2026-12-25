package com.example.hunter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Run with -PgameTests runClient. Stop once initial resources are baked and checked. */
@Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT)
public final class HunterClientSmokeTest {
    @SubscribeEvent
    public static void check(TickEvent.ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (!client.isGameLoadFinished() || !client.isRunning()) return;

        var models = client.getModelManager().getBlockStateModelSet();
        if (!(models.get(HunterMod.CORRUPTED_BLOCK.get().defaultBlockState()) instanceof CorruptedBlockModel)) {
            throw new AssertionError("Missing corruption model");
        }
        var dispatcher = client.getEntityRenderDispatcher();
        var renderState = new EntityRenderState();
        for (var type : new net.minecraft.world.entity.EntityType<?>[] {
            HunterMod.TEST_PLAYER.get(), HunterMod.DUMMY.get(), HunterMod.HUNTER_ZOMBIE.get()
        }) {
            renderState.entityType = type;
            if (dispatcher.getRenderer(renderState) == null) throw new AssertionError("Missing renderer for " + type);
        }

        var player = dispatcher.getRenderer(new AvatarRenderState()).createRenderState();
        if (!(player instanceof HunterAvatarState snapshot)) throw new AssertionError("Missing avatar mixin");
        var model = new PlayerModel(client.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
        snapshot.lost = 4;
        model.setupAnim(snapshot);
        if (model.leftArm.visible || model.rightLeg.visible) throw new AssertionError("Missing limb visibility");
        model.setupAnim(new AvatarRenderState());
        if (!model.leftArm.visible || !model.rightLeg.visible) throw new AssertionError("Limb state leaked between players");
        com.mojang.logging.LogUtils.getLogger().info("Mad God client smoke test passed");
        client.stop();
    }
}
