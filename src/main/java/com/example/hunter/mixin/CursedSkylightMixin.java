package com.example.hunter.mixin;

import com.example.hunter.HunterClient;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
abstract class CursedSkylightMixin {
    @Inject(method = "extract", at = @At("TAIL"))
    private void hunter$dimSkylight(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        if (state.needsUpdate) state.skyFactor = HunterClient.cursedSkylight(state.skyFactor, partialTick);
    }
}
