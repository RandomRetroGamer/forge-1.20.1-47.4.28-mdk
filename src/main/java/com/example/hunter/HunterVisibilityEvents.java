package com.example.hunter;

import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HunterVisibilityEvents {
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer hunter)
                || !(event.getEntity() instanceof ServerPlayer viewer)) {
            return;
        }
        if (HunterManager.shouldHide(hunter, viewer)) {
            viewer.connection.send(new ClientboundRemoveEntitiesPacket(hunter.getId()));
        }
    }

    private HunterVisibilityEvents() {
    }
}