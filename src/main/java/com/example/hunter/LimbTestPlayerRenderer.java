package com.example.hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Pose;

final class LimbTestPlayerRenderer extends MobRenderer<LimbTestPlayer, PlayerModel<LimbTestPlayer>> {
    LimbTestPlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(LimbTestPlayer target) {
        return DefaultPlayerSkin.getDefaultSkin();
    }

    @Override
    public void render(LimbTestPlayer target, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        model.setAllVisible(true);
        HunterClient.hideMissingParts(model, target.lost());
        super.render(target, yaw, partialTick, pose, buffers, light);
    }

    @Override
    protected void setupRotations(LimbTestPlayer target, PoseStack pose, float age, float yaw, float partialTick) {
        super.setupRotations(target, pose, age, yaw, partialTick);
        if (target.hasPose(Pose.SWIMMING)) {
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.translate(0, -1, 0.3);
        }
    }
}
