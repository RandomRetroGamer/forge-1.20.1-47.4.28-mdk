package com.example.hunter.mixin;

import com.example.hunter.HunterManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WaypointTransmitter.class)
public interface WaypointTransmitterMixin {
    // Vanilla checks this both when connecting and when validating existing markers.
    @Inject(method = "doesSourceIgnoreReceiver", at = @At("HEAD"), cancellable = true)
    private static void hunter$hideLocator(LivingEntity source, ServerPlayer receiver,
                                           CallbackInfoReturnable<Boolean> result) {
        if (HunterManager.shouldHide(source, receiver)) result.setReturnValue(true);
    }
}
