package com.example.hunter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT)
public final class ChunkCorruptionRenderer {
    private record Effect(CorruptionPattern pattern, int rimY, boolean infected, int receivedAt, int age,
                          AABB bounds) {}

    private static final Map<ChunkPos, Effect> EFFECTS = new HashMap<>();
    private record Sprout(Direction face, int start, float x, float z, float height, float reach, boolean turn) {}
    private static final Map<BlockPos, Sprout> SPROUTS = new HashMap<>();

    static void sprout(BlockPos pos, Direction face, RandomSource random) {
        if (SPROUTS.size() >= 96 || SPROUTS.containsKey(pos)) return;
        SPROUTS.put(pos, new Sprout(face, Minecraft.getInstance().gui.getGuiTicks(),
            (random.nextInt(9) - 4) / 16F, (random.nextInt(9) - 4) / 16F,
            (6 + random.nextInt(7)) / 16F, (random.nextBoolean() ? 1 : -1) * (3 + random.nextInt(5)) / 16F,
            random.nextBoolean()));
    }

    static void update(ResourceLocation dimension, ChunkPos pos, int rimY, boolean infected, int age) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !client.level.dimension().location().equals(dimension)) return;
        Effect old = EFFECTS.get(pos);
        long seed = dimension.hashCode() * 0x632BE59BD9B4E019L ^ pos.x * 341873128712L ^ pos.z * 132897987541L;
        CorruptionPattern pattern = old == null ? new CorruptionPattern(seed) : old.pattern();
        AABB bounds = new AABB(pos.getMinBlockX() - 2, rimY - 26, pos.getMinBlockZ() - 2,
            pos.getMinBlockX() + 18, rimY + 20, pos.getMinBlockZ() + 18);
        EFFECTS.put(pos, new Effect(pattern, rimY, infected, client.gui.getGuiTicks(), age, bounds));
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

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS
                || (EFFECTS.isEmpty() && SPROUTS.isEmpty())) return;
        Minecraft client = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poses = event.getPoseStack();
        var buffers = client.renderBuffers().bufferSource();
        RenderType type = RenderType.debugFilledBox();
        VertexConsumer vertices = buffers.getBuffer(type);
        CorruptionPattern.Boxes boxes = (x, y, z, w, h, d) ->
            LevelRenderer.addChainedFilledBoxVertices(poses, vertices, x - w / 2, y - h / 2, z - d / 2,
                x + w / 2, y + h / 2, z + d / 2, 0, 0, 0, 1);
        int tick = client.gui.getGuiTicks();
        for (var entry : EFFECTS.entrySet()) {
            ChunkPos pos = entry.getKey();
            Effect effect = entry.getValue();
            double x = pos.getMiddleBlockX() - camera.x;
            double z = pos.getMiddleBlockZ() - camera.z;
            double distanceSq = x * x + z * z;
            if (distanceSq > 144 * 144 || !event.getFrustum().isVisible(effect.bounds())) continue;

            // Stay fully raised until the server finishes, even if clearing takes many ticks.
            float age = (float) effect.age() + (tick - effect.receivedAt()) + event.getPartialTick();
            float charge = effect.infected() ? 1 : age / HunterManager.CHUNK_DELETION_CHARGE_TICKS;
            float reveal = effect.infected() ? age : 0;
            poses.pushPose();
            poses.translate(x, effect.rimY() - camera.y, z);
            effect.pattern().draw(boxes, charge, reveal, (tick & 4095) + event.getPartialTick(), distanceSq < 64 * 64);
            poses.popPose();
        }
        // Only animate nearby sampled faces, never scan the thousands of blocks in the walls.
        var iterator = SPROUTS.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            BlockPos pos = entry.getKey();
            Sprout sprout = entry.getValue();
            float age = tick - sprout.start() + event.getPartialTick();
            if (age >= RimCorruption.LIFETIME || !client.level.getBlockState(pos).is(HunterMod.CORRUPTED_BLOCK.get())
                    || !client.level.isEmptyBlock(pos.relative(sprout.face()))) {
                iterator.remove();
                continue;
            }
            poses.pushPose();
            poses.translate(pos.getX() + 0.5 - camera.x, pos.getY() + 0.5 - camera.y, pos.getZ() + 0.5 - camera.z);
            poses.mulPose(sprout.face().getRotation());
            poses.translate(sprout.x(), 0.5, sprout.z());
            if (sprout.turn()) poses.mulPose(Axis.YP.rotationDegrees(90));
            RimCorruption.sprout(boxes, age, sprout.height(), sprout.reach());
            poses.popPose();
        }
        buffers.endBatch(type);
    }
}
