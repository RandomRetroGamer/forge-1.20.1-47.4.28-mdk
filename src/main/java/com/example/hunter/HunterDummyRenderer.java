package com.example.hunter;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class HunterDummyRenderer extends MobRenderer<HunterDummy, LivingEntityRenderState, MadGodModel> {

    public HunterDummyRenderer(EntityRendererProvider.Context context) {
        super(context, new MadGodModel(context.bakeLayer(MadGodModel.LAYER_LOCATION)), 0.5F);
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return MadGodModel.TEXTURE;
    }

    @Override
    public LivingEntityRenderState createRenderState() {
        return new LivingEntityRenderState();
    }
}
