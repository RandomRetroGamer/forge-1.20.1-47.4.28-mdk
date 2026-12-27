package com.example.hunter.mixin;

import com.example.hunter.HunterClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(MouseHandler.class)
abstract class StareMouseMixin {
    // Preserve vanilla sensitivity, inversion and smoothing, but resist turning.
    @ModifyArgs(method = "turnPlayer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void hunter$resistGaze(Args args) {
        double scale = HunterClient.stareMouseScale(args.get(0), args.get(1));
        args.set(0, (double) args.get(0) * scale);
        args.set(1, (double) args.get(1) * scale);
    }
}
