package com.example.hunter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import com.mojang.blaze3d.platform.Transparency;
import com.mojang.math.Quadrant;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** A torn, solid skin. Bake once per resource reload, not once per infected block. */
final class CorruptedBlockModel implements BlockStateModel {
    private static final int VARIANTS = 32;
    private static final ModelBaker.Interner INTERNER = new ModelBaker.Interner() {
        public Vector3fc vector(Vector3fc vector) { return vector; }
        public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo info) { return info; }
    };

    private final BlockStateModel original;
    private final List<Crust> variants = new ArrayList<>(VARIANTS);

    static void replace(Map<BlockState, BlockStateModel> models) {
        models.computeIfPresent(HunterMod.CORRUPTED_BLOCK.get().defaultBlockState(),
            (state, original) -> new CorruptedBlockModel(original));
    }

    private CorruptedBlockModel(BlockStateModel original) {
        this.original = original;
        var ink = new CuboidFace.UVs(5, 5, 7, 7);
        var material = BakedQuad.MaterialInfo.of(original.particleMaterial(), Transparency.NONE, -1, null, 0);
        for (int i = 0; i < VARIANTS; i++) variants.add(new Crust(new EnumMap<>(Direction.class), original.particleMaterial()));
        Random random = new Random(0xDE1E7EL);
        for (Direction side : Direction.values()) {
            for (Crust variant : variants) {
                List<BakedQuad> quads = new ArrayList<>();
                RimCorruption.crust(random, side == Direction.UP, (x, y, z, w, h, d) -> {
                    Vector3f a = point(side, x - w / 2, y - h / 2, z - d / 2);
                    Vector3f b = point(side, x + w / 2, y + h / 2, z + d / 2);
                    Vector3f from = new Vector3f(a).min(b);
                    Vector3f to = a.max(b);
                    for (Direction normal : Direction.values()) {
                        if (normal == side.getOpposite() && y <= h / 2) continue;
                        quads.add(FaceBakery.bakeQuad(INTERNER, from, to, ink, Quadrant.R0,
                            material, normal, BlockModelRotation.IDENTITY, null));
                    }
                });
                variant.faces.put(side, List.copyOf(quads));
            }
        }
    }

    // Local Y points out of the surface. FaceBakery takes model pixels (16 per block).
    private static Vector3f point(Direction side, float x, float y, float z) {
        return new Vector3f(x, y + 0.5F, z).rotate(side.getRotation())
            .mul(16).add(8, 8, 8).mul(2).round().mul(0.5F);
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
        original.collectParts(random, output);
        output.add(variants.get(random.nextInt(VARIANTS)));
    }

    @Override public Material.Baked particleMaterial() { return original.particleMaterial(); }
    @Override public int materialFlags() { return original.materialFlags(); }

    private record Crust(Map<Direction, List<BakedQuad>> faces, Material.Baked particleMaterial)
            implements BlockStateModelPart {
        @Override public List<BakedQuad> getQuads(Direction side) { return side == null ? List.of() : faces.get(side); }
        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public int materialFlags() { return 0; }
    }
}
