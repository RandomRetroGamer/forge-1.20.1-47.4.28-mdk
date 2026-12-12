package com.example.hunter.mixin;

import com.example.hunter.HunterClient;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public abstract class CursedSkylightMixin {
    @Inject(method = "getSkyDarken(F)F", at = @At("RETURN"), cancellable = true)
    private void hunter$dimSkylight(float partialTick, CallbackInfoReturnable<Float> result) {
        result.setReturnValue(HunterClient.cursedSkylight(result.getReturnValueF(), partialTick));
    }
}
