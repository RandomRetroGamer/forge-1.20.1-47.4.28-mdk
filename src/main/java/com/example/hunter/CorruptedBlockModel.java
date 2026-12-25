package com.example.hunter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Vector3f;

/** A torn, solid skin. Bake once per resource reload, not once per infected block. */
final class CorruptedBlockModel extends BakedModelWrapper<BakedModel> {
    private static final int VARIANTS = 32;
    private final Map<Direction, List<List<BakedQuad>>> faces = new EnumMap<>(Direction.class);

    static void replace(Map<ResourceLocation, BakedModel> models) {
        BlockState state = HunterMod.CORRUPTED_BLOCK.get().defaultBlockState();
        models.computeIfPresent(BlockModelShaper.stateToModelLocation(state),
            (id, original) -> new CorruptedBlockModel(original, id, state));
    }

    private CorruptedBlockModel(BakedModel original, ResourceLocation id, BlockState state) {
        super(original);
        FaceBakery bakery = new FaceBakery();
        // Sample just the opaque ink in the middle of the old sprite, not its square border.
        BlockElementFace ink = new BlockElementFace(null, -1, "#particle",
            new BlockFaceUV(new float[]{5, 5, 7, 7}, 0));
        Random random = new Random(0xDE1E7EL);
        for (Direction side : Direction.values()) {
            var base = original.getQuads(state, side, RandomSource.create(0), ModelData.EMPTY, null);
            List<List<BakedQuad>> variants = new ArrayList<>(VARIANTS);
            for (int i = 0; i < VARIANTS; i++) {
                List<BakedQuad> quads = new ArrayList<>(base);
                RimCorruption.crust(random, side == Direction.UP, (x, y, z, w, h, d) -> {
                    Vector3f a = point(side, x - w / 2, y - h / 2, z - d / 2);
                    Vector3f b = point(side, x + w / 2, y + h / 2, z + d / 2);
                    Vector3f from = new Vector3f(a).min(b);
                    Vector3f to = a.max(b);
                    for (Direction normal : Direction.values()) {
                        if (normal == side.getOpposite() && y <= h / 2) continue;
                        quads.add(bakery.bakeQuad(from, to, ink, original.getParticleIcon(ModelData.EMPTY),
                            normal, BlockModelRotation.X0_Y0, null, false, id));
                    }
                });
                variants.add(List.copyOf(quads));
            }
            faces.put(side, variants);
        }
    }

    // Local Y points out of the surface. FaceBakery takes model pixels (16 per block).
    private static Vector3f point(Direction side, float x, float y, float z) {
        return new Vector3f(x, y + 0.5F, z).rotate(side.getRotation())
            .mul(16).add(8, 8, 8).mul(2).round().mul(0.5F);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
            ModelData data, RenderType type) {
        // The chunk builder seeds this RNG by position and culls each entire hidden face.
        return side == null ? List.of() : faces.get(side).get(random.nextInt(VARIANTS));
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return getQuads(state, side, random, ModelData.EMPTY, null);
    }
}
