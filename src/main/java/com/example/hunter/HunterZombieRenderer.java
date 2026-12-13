package com.example.hunter;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class HunterZombieRenderer extends MobRenderer<HunterZombie, HunterZombieModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("hunter", "textures/entity/hunter_zombie.png");
    public HunterZombieRenderer(EntityRendererProvider.Context context) {
        super(context, new HunterZombieModel(context.bakeLayer(HunterZombieModel.LAYER_LOCATION)), 0.5F);
    }
    @Override public ResourceLocation getTextureLocation(HunterZombie zombie) { return TEXTURE; }
}
