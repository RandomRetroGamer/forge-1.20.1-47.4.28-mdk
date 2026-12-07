package com.example.hunter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class HunterClient {
    private static final KeyMapping OPEN_MENU =
        new KeyMapping("key.hunter.open_menu", GLFW.GLFW_KEY_Z, "key.categories.hunter");
    private static boolean menuKeyLatched;
    private static float fogIntensity;
    private static float stareIntensity;
    private static int stareTicks;
    private static final Map<InfectedChunk, InfectionPattern> INFECTED_CHUNKS = new HashMap<>();

    @Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN_MENU);
        }
    }

    @Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }

            // Only send one command for each physical key press.  The menu closes
            // after an ability, and consuming repeated key events here could spam
            // /hunter menu until the server kicks the hunter.
            if (OPEN_MENU.isDown() && !menuKeyLatched) {
                menuKeyLatched = true;
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.player != null) {
                    minecraft.player.connection.sendCommand("hunter menu");
                }
            } else if (!OPEN_MENU.isDown()) {
                menuKeyLatched = false;
            }
            if (stareIntensity > 0.0F) {
                stareTicks++;
            } else {
                stareTicks = 0;
            }
        }

        @SubscribeEvent
        public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            INFECTED_CHUNKS.clear();
        }

        @SubscribeEvent
        public static void onRenderFog(ViewportEvent.RenderFog event) {
            if (fogIntensity <= 0.0F) {
                return;
            }
            // Keep the fog close enough to feel dense. At full intensity it
            // should hide terrain after roughly six blocks; at the minimum
            // active intensity it still fades out before the normal horizon.
            // This affects world geometry, not just the horizon color.
            float farDistance = 40.0F - 10.0F * fogIntensity;
            event.setNearPlaneDistance(10.0F);
            event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), farDistance));
            // Forge only applies changed plane distances when this event is
            // canceled; otherwise vanilla keeps its original fog settings.
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFogColor(ViewportEvent.ComputeFogColor event) {
            if (fogIntensity <= 0.0F) {
                return;
            }
            float blend = fogIntensity;
            event.setRed(event.getRed() * (1.0F - blend) + blend);
            event.setGreen(event.getGreen() * (1.0F - blend) + blend);
            event.setBlue(event.getBlue() * (1.0F - blend) + blend);
        }

        @SubscribeEvent
        public static void onRenderStareOverlay(RenderGuiEvent.Post event) {
            if (stareIntensity <= 0.0F) {
                return;
            }
            Minecraft minecraft = Minecraft.getInstance();
            GuiGraphics graphics = event.getGuiGraphics();
            int width = minecraft.getWindow().getGuiScaledWidth();
            int height = minecraft.getWindow().getGuiScaledHeight();
            int alpha = (int) (Math.min(0.92F, 0.08F + stareIntensity * 0.84F) * 255.0F);
            graphics.fill(0, 0, width, height, (alpha << 24) | 0x00A00000);

            int lineCount = Math.min(12, 1 + (int) (stareIntensity * 11.0F));
            int lineSpacing = 24 + (int) (stareIntensity * 12.0F);
            int scroll = (stareTicks * (4 + (int) (stareIntensity * 5.0F))) % lineSpacing;
            for (int line = 0; line < lineCount; line++) {
                int y = height / 5 + line * lineSpacing - scroll;
                if (y > 4 && y < height - 4) {
                    String warning = line % 3 == 0
                        ? "DON'T LOOK UPON HIM"
                        : line % 3 == 1 ? "TURN AWAY" : "DO NOT LOOK";
                    float textScale = 1.0F + stareIntensity * 0.65F + line * 0.025F;
                    int textAlpha = Math.max(110, 255 - line * 8);
                    graphics.pose().pushPose();
                    graphics.pose().translate(width / 2.0F, y, 0.0F);
                    graphics.pose().scale(textScale, textScale, 1.0F);
                    graphics.drawString(minecraft.font, warning,
                        -minecraft.font.width(warning) / 2, 0,
                        (textAlpha << 24) | 0x00FFD0D0, false);
                    graphics.pose().popPose();
                }
            }
        }

        @SubscribeEvent
        public static void onRenderChunkInfection(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                    || INFECTED_CHUNKS.isEmpty()) {
                return;
            }

            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
                return;
            }

            Camera camera = event.getCamera();
            Vec3 cameraPosition = camera.getPosition();
            MultiBufferSource.BufferSource buffer = minecraft.renderBuffers().bufferSource();
            VertexConsumer blackLines = buffer.getBuffer(RenderType.lines());
            VertexConsumer whiteLines = buffer.getBuffer(RenderType.lines());
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

            int minBuildHeight = minecraft.level.getMinBuildHeight();
            int maxBuildHeight = minecraft.level.getMaxBuildHeight();
            ResourceLocation dimension = minecraft.level.dimension().location();
            for (Map.Entry<InfectedChunk, InfectionPattern> entry : INFECTED_CHUNKS.entrySet()) {
                InfectedChunk infected = entry.getKey();
                if (!dimension.equals(infected.dimension())) {
                    continue;
                }

                double centerX = infected.chunkX() * 16.0D + 8.0D;
                double centerZ = infected.chunkZ() * 16.0D + 8.0D;
                if (Math.abs(centerX - cameraPosition.x) > 144.0D
                        || Math.abs(centerZ - cameraPosition.z) > 144.0D) {
                    continue;
                }

                for (Segment segment : entry.getValue().segments()) {
                    drawSegment(poseStack, blackLines, segment, infected.chunkX(), infected.chunkZ(),
                        minBuildHeight, maxBuildHeight, 0, 0, 0, 0.0F);
                    // Offset the highlight slightly so the white wire remains
                    // visible beside the black wire instead of z-fighting.
                    drawSegment(poseStack, whiteLines, segment, infected.chunkX(), infected.chunkZ(),
                        minBuildHeight, maxBuildHeight, 255, 255, 255, 0.045F);
                }
            }
            poseStack.popPose();
            buffer.endBatch(RenderType.lines());
        }

        @SubscribeEvent
        public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
            if (stareIntensity <= 0.0F) {
                return;
            }
            float shake = stareIntensity * 0.35F;
            float wave = (float) Math.sin(stareTicks * 0.9F);
            event.setYaw(event.getYaw() + wave * shake);
            event.setPitch(event.getPitch() + (float) Math.cos(stareTicks * 1.1F) * shake);
        }
    }

    public static void openHunterScreen(List<HunterNetwork.PlayerOption> players, UUID chosen,
            boolean visibleToEveryone, boolean auraEnabled, boolean stareAuraEnabled, int points) {
        Minecraft.getInstance().setScreen(
            new HunterScreen(players, chosen, visibleToEveryone, auraEnabled, stareAuraEnabled, points));
    }

    public static void setAuraEnabled(UUID hunterId, boolean enabled) {
        // Aura state is sent with the menu data; this hook keeps the client packet API extensible.
    }

    public static void setFogIntensity(float intensity) {
        fogIntensity = Math.max(0.0F, Math.min(1.0F, intensity));
    }

    public static void setStareIntensity(float intensity) {
        stareIntensity = Math.max(0.0F, Math.min(1.0F, intensity));
    }

    public static void addInfectedChunk(ResourceLocation dimension, int chunkX, int chunkZ) {
        InfectedChunk chunk = new InfectedChunk(dimension, chunkX, chunkZ);
        INFECTED_CHUNKS.computeIfAbsent(chunk, InfectionPattern::create);
    }

    private static void drawSegment(PoseStack poseStack, VertexConsumer lines, Segment segment,
            int chunkX, int chunkZ, int minBuildHeight, int maxBuildHeight,
            int red, int green, int blue, float offset) {
        Point start = segment.start();
        Point end = segment.end();
        float startX = chunkX * 16.0F + start.x() + offset;
        float startY = minBuildHeight + (maxBuildHeight - minBuildHeight) * start.y() + offset;
        float startZ = chunkZ * 16.0F + start.z() + offset;
        float endX = chunkX * 16.0F + end.x() + offset;
        float endY = minBuildHeight + (maxBuildHeight - minBuildHeight) * end.y() + offset;
        float endZ = chunkZ * 16.0F + end.z() + offset;

        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normal = pose.normal();
        lines.vertex(matrix, startX, startY, startZ)
            .color(red, green, blue, 255)
            .normal(normal, 0.0F, 1.0F, 0.0F)
            .endVertex();
        lines.vertex(matrix, endX, endY, endZ)
            .color(red, green, blue, 255)
            .normal(normal, 0.0F, 1.0F, 0.0F)
            .endVertex();
    }

    private record InfectedChunk(ResourceLocation dimension, int chunkX, int chunkZ) {
    }

    private record Point(float x, float y, float z) {
    }

    private record Segment(Point start, Point end) {
    }

    private static final class InfectionPattern {
        private final List<Segment> segments;

        private InfectionPattern(List<Segment> segments) {
            this.segments = segments;
        }

        private List<Segment> segments() {
            return segments;
        }

        private static InfectionPattern create(InfectedChunk chunk) {
            long seed = 0x9E3779B97F4A7C15L;
            seed ^= chunk.dimension().hashCode() * 0x632BE59BD9B4E019L;
            seed ^= ((long) chunk.chunkX() * 341873128712L);
            seed ^= ((long) chunk.chunkZ() * 132897987541L);
            Random random = new Random(seed);
            List<Segment> segments = new ArrayList<>();

            // Four tall, crooked veins make the empty chunk read as an infected
            // hole instead of a perfectly clean square. They run most of the
            // build height and are backed by smaller branching web pieces.
            for (int side = 0; side < 4; side++) {
                Point previous = edgePoint(side, 0.0F, random, true);
                int edgeJoints = 9 + random.nextInt(5);
                for (int joint = 1; joint <= edgeJoints; joint++) {
                    float height = joint / (float) edgeJoints;
                    Point next = edgePoint(side, height, random, true);
                    segments.add(new Segment(previous, next));
                    previous = next;
                }

                int webBands = 3 + random.nextInt(4);
                for (int band = 0; band < webBands; band++) {
                    float height = 0.06F + random.nextFloat() * 0.88F;
                    int bandJoints = 3 + random.nextInt(4);
                    Point bandStart = edgePointAt(side, height, 0.0F, random, true);
                    for (int joint = 1; joint <= bandJoints; joint++) {
                        float along = joint / (float) bandJoints;
                        Point bandEnd = edgePointAt(side,
                            clamp(height + (random.nextFloat() - 0.5F) * 0.05F, 0.02F, 0.98F),
                            along, random, true);
                        segments.add(new Segment(bandStart, bandEnd));
                        bandStart = bandEnd;
                    }
                }

                int branchCount = 7 + random.nextInt(6);
                for (int branch = 0; branch < branchCount; branch++) {
                    addBranch(segments, side, random);
                }

                // Keep the upper silhouette unchanged, but make the bottom
                // look like a tangled nest of infected wires.
                addBottomChaos(segments, side, random);
            }

            // A few long pieces cross the corners and give the outline a
            // spiderweb-like silhouette when viewed from above or below.
            for (int piece = 0; piece < 8; piece++) {
                int side = random.nextInt(4);
                Point previous = edgePointAt(side, 0.08F + random.nextFloat() * 0.84F,
                    random.nextFloat(), random, false);
                int joints = 2 + random.nextInt(3);
                for (int joint = 0; joint < joints; joint++) {
                    Point next = new Point(
                        clamp(previous.x() + (random.nextFloat() - 0.5F) * 7.0F, -1.5F, 17.5F),
                        clamp(previous.y() + (random.nextFloat() - 0.5F) * 0.12F, 0.02F, 0.98F),
                        clamp(previous.z() + (random.nextFloat() - 0.5F) * 7.0F, -1.5F, 17.5F));
                    segments.add(new Segment(previous, next));
                    previous = next;
                }
            }
            return new InfectionPattern(segments);
        }

        private static void addBranch(List<Segment> segments, int side, Random random) {
            Point previous = edgePointAt(side, 0.08F + random.nextFloat() * 0.84F,
                random.nextFloat(), random, false);
            float inwardX = side == 0 ? 1.0F : side == 1 ? -1.0F : 0.0F;
            float inwardZ = side == 2 ? 1.0F : side == 3 ? -1.0F : 0.0F;
            int joints = 2 + random.nextInt(3);
            for (int joint = 0; joint < joints; joint++) {
                float length = 1.5F + random.nextFloat() * 3.5F;
                Point next = new Point(
                    clamp(previous.x() + inwardX * length + (random.nextFloat() - 0.5F) * 2.5F,
                        -1.5F, 17.5F),
                    clamp(previous.y() + (random.nextFloat() - 0.5F) * 0.08F, 0.02F, 0.98F),
                    clamp(previous.z() + inwardZ * length + (random.nextFloat() - 0.5F) * 2.5F,
                        -1.5F, 17.5F));
                segments.add(new Segment(previous, next));
                previous = next;
            }
        }

        private static void addBottomChaos(List<Segment> segments, int side, Random random) {
            int tendrilCount = 5 + random.nextInt(5);
            float inwardX = side == 0 ? 1.0F : side == 1 ? -1.0F : 0.0F;
            float inwardZ = side == 2 ? 1.0F : side == 3 ? -1.0F : 0.0F;

            for (int tendril = 0; tendril < tendrilCount; tendril++) {
                Point previous = edgePointAt(side, 0.015F + random.nextFloat() * 0.10F,
                    random.nextFloat(), random, true);
                int joints = 3 + random.nextInt(5);
                for (int joint = 0; joint < joints; joint++) {
                    float length = 1.0F + random.nextFloat() * 4.5F;
                    Point next = new Point(
                        clamp(previous.x() + inwardX * length
                            + (random.nextFloat() - 0.5F) * 4.5F, -1.5F, 17.5F),
                        clamp(previous.y() + (random.nextFloat() - 0.5F) * 0.07F, 0.01F, 0.22F),
                        clamp(previous.z() + inwardZ * length
                            + (random.nextFloat() - 0.5F) * 4.5F, -1.5F, 17.5F));
                    segments.add(new Segment(previous, next));

                    // Short side forks make the lower wires overlap instead
                    // of reading as evenly spaced spokes.
                    if (random.nextFloat() < 0.55F) {
                        Point fork = new Point(
                            clamp(previous.x() + (random.nextFloat() - 0.5F) * 6.0F,
                                -1.5F, 17.5F),
                            clamp(previous.y() + (random.nextFloat() - 0.5F) * 0.08F,
                                0.01F, 0.22F),
                            clamp(previous.z() + (random.nextFloat() - 0.5F) * 6.0F,
                                -1.5F, 17.5F));
                        segments.add(new Segment(previous, fork));
                    }
                    previous = next;
                }
            }
        }

        private static Point edgePoint(int side, float height, Random random, boolean dramatic) {
            float along = (random.nextFloat() - 0.5F) * (dramatic ? 2.0F : 1.0F);
            return edgePointAt(side, height, 0.5F + along / 16.0F, random, dramatic);
        }

        private static Point edgePointAt(int side, float height, float along,
                Random random, boolean dramatic) {
            float offset = (random.nextFloat() - 0.5F) * (dramatic ? 2.4F : 1.2F);
            float tangentJitter = (random.nextFloat() - 0.5F) * (dramatic ? 1.2F : 0.6F);
            float tangent = clamp(along * 16.0F + tangentJitter, -1.5F, 17.5F);
            return switch (side) {
                case 0 -> new Point(offset, height, tangent);
                case 1 -> new Point(16.0F + offset, height, tangent);
                case 2 -> new Point(tangent, height, offset);
                default -> new Point(tangent, height, 16.0F + offset);
            };
        }

        private static float clamp(float value, float min, float max) {
            return Math.max(min, Math.min(max, value));
        }
    }

    private HunterClient() {
    }
}
