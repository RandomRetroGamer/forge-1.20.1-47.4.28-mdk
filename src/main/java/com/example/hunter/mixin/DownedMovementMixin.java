package com.example.hunter.mixin;

import com.example.hunter.MadGodLimbs;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class DownedMovementMixin {
    @Shadow public ServerPlayer player;
    @Shadow private Vec3 awaitingPositionFromClient;

    // Only restrict client movement. Grabs, server teleports, looking around and falling still work.
    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void hunter$keepDown(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (!packet.hasPosition() || !player.level().getServer().isSameThread() || awaitingPositionFromClient != null
                || !MadGodLimbs.isDown(player)) return;
        Vec3 pos = player.position();
        if (Math.abs(packet.getX(pos.x) - pos.x) > 1.0E-5
                || Math.abs(packet.getZ(pos.z) - pos.z) > 1.0E-5
                || packet.getY(pos.y) > pos.y + 1.0E-5) {
            player.teleportTo(pos.x, pos.y, pos.z);
            ci.cancel();
        }
    }
}
