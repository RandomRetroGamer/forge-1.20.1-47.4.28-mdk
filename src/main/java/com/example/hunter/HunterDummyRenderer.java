package com.example.hunter;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class HunterDummyRenderer extends MobRenderer<HunterDummy, MadGodModel<HunterDummy>> {

    public HunterDummyRenderer(EntityRendererProvider.Context context) {
        super(context, new MadGodModel<>(context.bakeLayer(MadGodModel.LAYER_LOCATION)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(HunterDummy entity) {
        return MadGodModel.TEXTURE;
    }
}
