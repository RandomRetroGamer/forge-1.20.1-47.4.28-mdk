package com.example.hunter.mixin;

import com.example.hunter.HunterAvatarState;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
    @Inject(method = "createRenderState()Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;",
        at = @At("HEAD"), cancellable = true)
    private void hunter$create(CallbackInfoReturnable<AvatarRenderState> result) {
        result.setReturnValue(new HunterAvatarState());
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("TAIL"))
    private void hunter$capture(Avatar avatar, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        if (state instanceof HunterAvatarState snapshot) snapshot.capture(avatar);
    }
}
