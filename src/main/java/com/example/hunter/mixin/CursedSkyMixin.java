package com.example.hunter.mixin;

import com.example.hunter.HunterClient;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class CursedSkyMixin {
    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void hunter$renderBlackSky(PoseStack pose, Matrix4f projection, float partialTick,
            Camera camera, boolean foggy, Runnable setupFog, CallbackInfo ci) {
        if (!HunterClient.hasCursedSky()) return;

        setupFog.run();
        // The sky is the background pass. Clear only its color, leaving depth and terrain fog intact.
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        float[] fogColor = RenderSystem.getShaderFogColor();
        RenderSystem.clearColor(fogColor[0], fogColor[1], fogColor[2], 0.0F);
        ci.cancel();
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void hunter$hideClouds(CallbackInfo ci) {
        if (HunterClient.hasCursedSky()) ci.cancel();
    }
}
