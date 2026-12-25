package com.example.hunter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;

final class CorruptedBlock extends HalfTransparentBlock {
    CorruptedBlock() {
        super(Properties.of().setId(HunterMod.BLOCKS.key("corrupted_block")).strength(1.8F, 6.0F).noOcclusion());
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        // Client ambient ticks sample nearby blocks, including the walls inside the pit.
        if (random.nextInt(6) != 0) return;
        Direction face = Direction.UP;
        if (!level.isEmptyBlock(pos.above())) {
            face = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            if (!level.isEmptyBlock(pos.relative(face))) return;
        }
        ChunkCorruptionRenderer.sprout(pos.immutable(), face, random);
    }
}
