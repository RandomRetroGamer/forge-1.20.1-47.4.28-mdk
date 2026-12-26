package com.example.hunter.mixin;

import com.example.hunter.ChunkCorruptionRenderer;
import com.example.hunter.HunterClient;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class CursedSkyMixin {
    @Shadow @Final private LevelRenderState levelRenderState;

    @Inject(method = "extract", at = @At("TAIL"))
    private void hunter$extract(CallbackInfo ci) {
        ChunkCorruptionRenderer.extract(levelRenderState);
        if (!HunterClient.hasCursedSky()) return;
        levelRenderState.cloudColor = 0;
        var sky = levelRenderState.skyRenderState;
        sky.skybox = DimensionType.Skybox.OVERWORLD;
        sky.skyColor = new Vector3f();
        sky.sunriseAndSunsetColor = new Vector4f();
        sky.starBrightness = sky.rainBrightness = 0;
        sky.hasSkyOccluder = false;
    }
}
