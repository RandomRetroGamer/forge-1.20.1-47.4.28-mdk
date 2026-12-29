package com.example.hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT)
public final class ChunkCorruptionRenderer {
    private record Effect(CorruptionPattern pattern, int rimY, boolean infected, int receivedAt, int age,
                          AABB bounds, AABB floorBounds) {}

    private static final Map<ChunkPos, Effect> EFFECTS = new HashMap<>();
    private record Sprout(Direction face, int start, float x, float z, float height, float reach, boolean turn) {}
    private static final Map<BlockPos, Sprout> SPROUTS = new HashMap<>();

    static void sprout(BlockPos pos, Direction face, RandomSource random) {
        if (SPROUTS.size() >= 96 || SPROUTS.containsKey(pos)) return;
        SPROUTS.put(pos, new Sprout(face, Minecraft.getInstance().gui.hud.getGuiTicks(),
            (random.nextInt(9) - 4) / 16F, (random.nextInt(9) - 4) / 16F,
            (6 + random.nextInt(7)) / 16F, (random.nextBoolean() ? 1 : -1) * (3 + random.nextInt(5)) / 16F,
            random.nextBoolean()));
    }

    static void update(Identifier dimension, ChunkPos pos, int rimY, boolean infected, int age) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !client.level.dimension().identifier().equals(dimension)) return;
        Effect old = EFFECTS.get(pos);
        long seed = dimension.hashCode() * 0x632BE59BD9B4E019L ^ pos.x() * 341873128712L ^ pos.z() * 132897987541L;
        CorruptionPattern pattern = old == null ? new CorruptionPattern(seed) : old.pattern();
        AABB bounds = new AABB(pos.getMinBlockX() - 2, rimY - 26, pos.getMinBlockZ() - 2,
            pos.getMinBlockX() + 18, rimY + 20, pos.getMinBlockZ() + 18);
        int floor = client.level.getMinY();
        AABB floorBounds = new AABB(pos.getMinBlockX(), floor, pos.getMinBlockZ(),
            pos.getMinBlockX() + 16, floor + 2, pos.getMinBlockZ() + 16);
        EFFECTS.put(pos, new Effect(pattern, rimY, infected, client.gui.hud.getGuiTicks(), age, bounds, floorBounds));
    }

    @SubscribeEvent
    public static void unloadChunk(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) EFFECTS.remove(event.getChunk().getPos());
    }

    @SubscribeEvent
    public static void unloadLevel(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            EFFECTS.clear();
            SPROUTS.clear();
        }
    }

    // Extract immutable draw parameters on the client thread; the render thread never reads the level.
    public static void extract(LevelRenderState state) {
        if (EFFECTS.isEmpty() && SPROUTS.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        Vec3 camera = state.cameraRenderState.pos;
        float partialTick = state.worldPartialTicks;
        int tick = client.gui.hud.getGuiTicks();
        for (var entry : EFFECTS.entrySet()) {
            ChunkPos pos = entry.getKey();
            Effect effect = entry.getValue();
            double x = pos.getMiddleBlockX() - camera.x;
            double z = pos.getMiddleBlockZ() - camera.z;
            double distanceSq = x * x + z * z;
            if (distanceSq > 144 * 144) continue;

            // Stay fully raised until the server finishes, even if clearing takes many ticks.
            float age = (float) effect.age() + (tick - effect.receivedAt()) + partialTick;
            float charge = effect.infected() ? 1 : age / HunterManager.CHUNK_DELETION_CHARGE_TICKS;
            float reveal = effect.infected() ? age : 0;
            // The bottom can be in view while the entire rim is behind the camera.
            if (effect.infected() && state.cameraRenderState.cullFrustum.isVisible(effect.floorBounds())) {
                state.particlesRenderState.add((collector, view) -> {
                    PoseStack floor = new PoseStack();
                    floor.translate(x, effect.floorBounds().minY - camera.y, z);
                    collector.submitCustomGeometry(floor, RenderTypes.debugFilledBox(), (pose, vertices) ->
                        CorruptionPattern.drawEye(boxes(pose, vertices, 0xFF050207), boxes(pose, vertices, 0xFF801326),
                            boxes(pose, vertices, 0xFFFF4336), boxes(pose, vertices, 0xFFFFD59A), reveal, (tick & 4095) + partialTick));
                });
            }
            if (!state.cameraRenderState.cullFrustum.isVisible(effect.bounds())) continue;
            state.particlesRenderState.add((collector, view) -> {
                PoseStack poses = new PoseStack();
                poses.translate(x, effect.rimY() - camera.y, z);
                collector.submitCustomGeometry(poses, RenderTypes.debugFilledBox(), (pose, vertices) ->
                    effect.pattern().draw(boxes(pose, vertices, 0xFF000000), charge, reveal, (tick & 4095) + partialTick, distanceSq < 64 * 64));
            });
        }
        // Only animate nearby sampled faces, never scan the thousands of blocks in the walls.
        var iterator = SPROUTS.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            BlockPos pos = entry.getKey();
            Sprout sprout = entry.getValue();
            float age = tick - sprout.start() + partialTick;
            if (age >= RimCorruption.LIFETIME || !client.level.getBlockState(pos).is(HunterMod.CORRUPTED_BLOCK.get())
                    || !client.level.isEmptyBlock(pos.relative(sprout.face()))) {
                iterator.remove();
                continue;
            }
            state.particlesRenderState.add((collector, view) -> {
                PoseStack poses = new PoseStack();
                poses.translate(pos.getX() + 0.5 - camera.x, pos.getY() + 0.5 - camera.y, pos.getZ() + 0.5 - camera.z);
                poses.rotateAround(sprout.face().getRotation(), 0, 0, 0);
                poses.translate(sprout.x(), 0.5, sprout.z());
                if (sprout.turn()) poses.rotateDegrees(Axis.YP, 90);
                collector.submitCustomGeometry(poses, RenderTypes.debugFilledBox(), (pose, vertices) ->
                    RimCorruption.sprout(boxes(pose, vertices, 0xFF000000), age, sprout.height(), sprout.reach()));
            });
        }
    }

    // Each bit selects the high X, Y or Z corner. The debug pipeline takes six independent quads.
    private static final int[] CORNERS = {
        0, 2, 3, 1, 4, 5, 7, 6, 0, 4, 6, 2, 1, 3, 7, 5, 0, 1, 5, 4, 2, 6, 7, 3
    };

    static CorruptionPattern.Boxes boxes(PoseStack.Pose pose, VertexConsumer vertices, int color) {
        return (x, y, z, w, h, d) -> {
            for (int corner : CORNERS) {
                vertices.addVertex(pose, x + ((corner & 1) == 0 ? -w : w) / 2,
                    y + ((corner & 2) == 0 ? -h : h) / 2,
                    z + ((corner & 4) == 0 ? -d : d) / 2).setColor(color);
            }
        };
    }
}
