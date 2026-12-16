package com.example.hunter;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class HunterDummyRenderer extends MobRenderer<HunterDummy, CreakingModel<HunterDummy>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("hunter", "textures/entity/creaking.png");

    public HunterDummyRenderer(EntityRendererProvider.Context context) {
        super(context, new CreakingModel<>(context.bakeLayer(CreakingModel.LAYER_LOCATION)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(HunterDummy entity) {
        return TEXTURE;
    }
}
