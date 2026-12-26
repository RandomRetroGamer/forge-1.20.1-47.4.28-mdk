package com.example.hunter;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;

public class HunterZombieRenderer extends MobRenderer<HunterZombie, ZombieRenderState, HunterZombieModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("hunter", "textures/entity/hunter_zombie.png");
    public HunterZombieRenderer(EntityRendererProvider.Context context) {
        super(context, new HunterZombieModel(context.bakeLayer(HunterZombieModel.LAYER_LOCATION)), 0.5F);
    }
    @Override public Identifier getTextureLocation(ZombieRenderState state) { return TEXTURE; }

    @Override
    public ZombieRenderState createRenderState() {
        return new ZombieRenderState();
    }

    @Override
    public void extractRenderState(HunterZombie zombie, ZombieRenderState state, float partialTick) {
        super.extractRenderState(zombie, state, partialTick);
        state.isAggressive = zombie.isAggressive();
    }
}
