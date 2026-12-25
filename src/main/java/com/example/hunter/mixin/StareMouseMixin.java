package com.example.hunter.mixin;

import com.example.hunter.HunterClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class StareMouseMixin {
    // Mouse look runs between ticks. Discard turns during capture, leaving
    // cursor movement and vanilla's clearing of accumulated deltas intact.
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void hunter$holdGaze(double mouseTime, CallbackInfo ci) {
        if (HunterClient.isStareLocked()) ci.cancel();
    }
}
