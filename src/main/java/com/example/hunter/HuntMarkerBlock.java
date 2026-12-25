package com.example.hunter;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

final class HuntMarkerBlock extends Block {
    HuntMarkerBlock() {
        super(Properties.of().setId(HunterMod.BLOCKS.key("hunt_marker")).strength(-1.0F, 3600000.0F).noLootTable()
            .lightLevel(state -> 15).emissiveRendering(state -> true)
            .pushReaction(PushReaction.IMMOVEABLE));
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // Scheduled ticks survive unloading and restarts, unlike active challenges.
        if (!RedBlockHunt.hasMarker(level, pos)) {
            level.removeBlock(pos, false);
        } else {
            level.scheduleTick(pos, this, 20);
        }
    }
}
