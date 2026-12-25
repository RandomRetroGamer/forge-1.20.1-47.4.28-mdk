package com.example.hunter;

import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;

// Snapshot gameplay data during extraction, before models and armor are submitted.
public final class HunterAvatarState extends AvatarRenderState {
    boolean hunter;
    public int lost;

    public void capture(Avatar avatar) {
        hunter = HunterClient.HUNTER_PLAYERS.contains(avatar.getUUID());
        lost = avatar instanceof Player player ? MadGodLimbs.lost(player) : 0;
        if (lost >= 1) leftHandItemState.clear();
        if (lost >= 2) rightHandItemState.clear();
    }
}
