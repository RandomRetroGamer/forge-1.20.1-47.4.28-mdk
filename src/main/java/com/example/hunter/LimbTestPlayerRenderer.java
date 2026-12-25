package com.example.hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Pose;

public final class LimbTestPlayerRenderer extends MobRenderer<LimbTestPlayer, LimbTestPlayerRenderer.State, HumanoidModel<LimbTestPlayerRenderer.State>> {
    // AvatarRenderState is always routed to the vanilla player renderer during submission.
    public static final class State extends HumanoidRenderState {
        public int lost;
    }

    LimbTestPlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM)), 0.5F);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return DefaultPlayerSkin.getDefaultSkin().body().texturePath();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(LimbTestPlayer target, State state, float partialTick) {
        super.extractRenderState(target, state, partialTick);
        state.lost = target.lost();
    }

    @Override
    protected void setupRotations(State state, PoseStack pose, float yaw, float scale) {
        super.setupRotations(state, pose, yaw, scale);
        if (state.hasPose(Pose.SWIMMING)) {
            pose.rotateDegrees(Axis.XP, -90);
            pose.translate(0, -1, 0.3);
        }
    }
}
