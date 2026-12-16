package com.example.hunter;

import net.minecraft.world.level.block.HalfTransparentBlock;

final class CorruptedBlock extends HalfTransparentBlock {
    CorruptedBlock() {
        super(Properties.of().strength(1.8F, 6.0F).noOcclusion());
    }
}
