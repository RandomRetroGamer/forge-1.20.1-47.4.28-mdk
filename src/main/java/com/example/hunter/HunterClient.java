package com.example.hunter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Camera;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.commands.Commands;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.mojang.math.Axis;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.Player;

public final class HunterClient {
    static void setLostLimbs(UUID id, int count) {
        var level = Minecraft.getInstance().level;
        Player player = level == null ? null : level.getPlayerByUUID(id);
        if (player != null) MadGodLimbs.setLost(player, count);
    }

    public static void hideMissingParts(HumanoidModel<?> model, int lost) {
        if (lost >= 1) model.leftArm.visible = false;
        if (lost >= 2) model.rightArm.visible = false;
        if (lost >= 3) model.leftLeg.visible = false;
        if (lost >= 4) model.rightLeg.visible = false;
        if (lost >= 5) model.head.visible = model.hat.visible = false;
        if (model instanceof PlayerModel<?> skin) {
            if (lost >= 1) skin.leftSleeve.visible = false;
            if (lost >= 2) skin.rightSleeve.visible = false;
            if (lost >= 3) skin.leftPants.visible = false;
            if (lost >= 4) skin.rightPants.visible = false;
        }
    }

    private static final float FOG_COLOR_BLEND = 0.90F;
    private static final float FOG_NEAR_DISTANCE = 12.0F;
    private static final float FOG_FAR_DISTANCE = 60.0F;
    private static final float FOG_FAR_DISTANCE_REDUCTION = 15.0F;
    private static final int CHUNK_LINE_FADE_TICKS = 20;
    private static final KeyMapping OPEN_MENU =
        new KeyMapping("key.hunter.open_menu", GLFW.GLFW_KEY_Z, "key.categories.hunter");
    private static final KeyMapping GRAB_THROW =
        new KeyMapping("key.hunter.grab_throw", GLFW.GLFW_KEY_F, "key.categories.hunter");
    private static boolean menuKeyLatched;
    private static float fogIntensity;
    private static float fogTargetIntensity;
    private static final SoundEvent FOG_SOUND = SoundEvent.createVariableRangeEvent(
        ResourceLocation.fromNamespaceAndPath("hunter", "cursed_fog"));
    private static SimpleSoundInstance fogMusic;
    private static float previousFogIntensity;
    private static float stareIntensity;
    private static boolean showHunterEffects, hunterFogEnabled, hunterStareEnabled;

    public static void setHunterEffects(boolean hunter, boolean fog, boolean stare) {
        showHunterEffects = hunter;
        hunterFogEnabled = fog;
        hunterStareEnabled = stare;
    }
    private static float previousZoom;
    private static float stareZoom;
    private static UUID stareHunterId;
    private static UUID bloodQuarry;
    private static Vec3 bloodDestination = Vec3.ZERO;

    static void setBloodCurse(UUID quarry, Vec3 destination) {
        bloodDestination = destination;
        bloodQuarry = quarry;
        var player = Minecraft.getInstance().player;
        if (player != null) {
            if (quarry != null) player.stopUsingItem();
            else player.setSprinting(false);
        }
    }
    private static int stareTicks;
    private static final List<String> STARE_WARNINGS = List.of(
        "DON'T LOOK UPON HIM", "TURN AWAY", "DO NOT LOOK", "HE SEES YOU", "LOOK AWAY");
    private static double previousFeedRows;
    private static double feedRows;
    private static final Map<InfectedChunk, ChunkEffect> INFECTED_CHUNKS = new HashMap<>();
    private static final Set<UUID> HUNTER_PLAYERS = new HashSet<>();
    private static final SoundEvent STARE_SOUND = SoundEvent.createVariableRangeEvent(
        ResourceLocation.fromNamespaceAndPath("hunter", "dont_look_upon_him"));
    private enum StareCue { EYES, SCREAM, WARNING }
    private static final long STARE_CUE_COOLDOWN_NANOS = 30_000_000_000L;
    private static final Map<StareCue, Long> lastStareCueTimes = new java.util.EnumMap<>(StareCue.class);
    private static StareCue stareCue;
    private static SimpleSoundInstance stareWarning;
    private static final ResourceLocation CURSED_EYES =
        ResourceLocation.fromNamespaceAndPath("hunter", "textures/gui/cursed_eyes.png");
    private static final List<ResourceLocation> STARE_FRAMES = List.of(
        ResourceLocation.fromNamespaceAndPath("hunter", "textures/gui/stare_2.png"),
        ResourceLocation.fromNamespaceAndPath("hunter", "textures/gui/stare_3.png"),
        ResourceLocation.fromNamespaceAndPath("hunter", "textures/gui/stare_4.png"),
        ResourceLocation.fromNamespaceAndPath("hunter", "textures/gui/stare_5.png"));
    private static final int STARE_TICKS_PER_FRAME = 2;
    private static final int EYES_DURATION_TICKS = 10 * 20;
    private static final int EYES_FADE_OUT_TICKS = 30;
    private static int eyesTicksLeft;
    private static UUID activeEyesTarget;
    private static float eyesOpacity;
    private static float previousEyesOpacity;
    private static final MadGodModel<Player> HUNTER_PLAYER_MODEL =
        new MadGodModel<>(MadGodModel.createBodyLayer().bakeRoot());

    @Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerEntityLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(MadGodModel.LAYER_LOCATION, MadGodModel::createBodyLayer);
            event.registerLayerDefinition(HunterZombieModel.LAYER_LOCATION, HunterZombieModel::createBodyLayer);
        }

        @SubscribeEvent
        public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(HunterMod.DUMMY.get(), HunterDummyRenderer::new);
            event.registerEntityRenderer(HunterMod.TEST_PLAYER.get(), LimbTestPlayerRenderer::new);
            event.registerEntityRenderer(HunterMod.HUNTER_ZOMBIE.get(), HunterZombieRenderer::new);
        }

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN_MENU);
            event.register(GRAB_THROW);
        }
    }

    @Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void onCurseInput(MovementInputUpdateEvent event) {
            var player = Minecraft.getInstance().player;
            if (player == null || player != event.getEntity() || !player.isAlive()) return;
            if (bloodQuarry == null && !MadGodLimbs.isDown(player)) return;
            var input = event.getInput();
            input.leftImpulse = input.forwardImpulse = 0;
            input.up = input.down = input.left = input.right = input.shiftKeyDown = input.jumping = false;
            if (MadGodLimbs.isDown(player)) return;
            Player quarry = player.level().getPlayerByUUID(bloodQuarry);
            if (quarry != null) {
                if (!quarry.isAlive()) return;
                bloodDestination = quarry.getEyePosition();
            }

            Vec3 delta = bloodDestination.subtract(player.getEyePosition());
            double horizontal = delta.horizontalDistance();
            float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            float pitch = (float) Math.toDegrees(Math.atan2(-delta.y, horizontal));
            player.setYRot(player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()));
            player.setXRot(pitch);
            boolean chase = horizontal > 1.5 || (quarry != null && !player.hasLineOfSight(quarry));
            input.up = chase;
            input.forwardImpulse = chase ? 1.0F : 0.0F;
            input.jumping = player.isInWater() || (chase && player.horizontalCollision && player.onGround());
            player.setSprinting(chase && player.getFoodData().getFoodLevel() > 6);
        }

        @SubscribeEvent
        public static void onCurseInteraction(InputEvent.InteractionKeyMappingTriggered event) {
            var player = Minecraft.getInstance().player;
            if ((bloodQuarry != null || (player != null && MadGodLimbs.isDown(player)))
                    && (event.isAttack() || event.isUseItem())) {
                event.setSwingHand(false);
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onPlaySound(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
            if (fogTargetIntensity > 0.0F && event.getSound() != null
                    && event.getSound().getSource() == net.minecraft.sounds.SoundSource.MUSIC) {
                event.setSound(null);
            }
        }

        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            while (GRAB_THROW.consumeClick()) {
                if (Minecraft.getInstance().player != null && Minecraft.getInstance().screen == null) {
                    HunterNetwork.sendGrabThrow();
                }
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
            if (Minecraft.getInstance().isPaused()) {
                return;
            }
            Minecraft minecraft = Minecraft.getInstance();
            MadGodBreathing.tick(minecraft, HUNTER_PLAYERS);
            MadGodScreaming.tick(minecraft, stareCue == StareCue.SCREAM ? stareIntensity : 0.0F);
            if (minecraft.player != null && minecraft.level != null && fogTargetIntensity > 0.0F) {
                minecraft.getMusicManager().stopPlaying();
                if (fogMusic == null || !minecraft.getSoundManager().isActive(fogMusic)) {
                    fogMusic = SimpleSoundInstance.forUI(FOG_SOUND, 1.0F);
                    minecraft.getSoundManager().play(fogMusic);
                }
            } else if (fogMusic != null) {
                minecraft.getSoundManager().stop(fogMusic);
                fogMusic = null;
            }
            previousFogIntensity = fogIntensity;
            tickCursedEyes(Minecraft.getInstance());
            fogIntensity = Mth.lerp(0.18F, fogIntensity, fogTargetIntensity);
            if (Math.abs(fogIntensity - fogTargetIntensity) < 0.0001F) {
                fogIntensity = fogTargetIntensity;
            }
            if (fogTargetIntensity > 0.0F) {
                spawnFogSnow(Minecraft.getInstance(), fogIntensity);
            }
            previousZoom = stareZoom;
            stareZoom = Mth.approach(stareZoom, stareIntensity, 0.04F);
            if (stareIntensity > 0.0F) {
                stareTicks++;
                previousFeedRows = feedRows;
                feedRows += (2.5D + 5.5D * stareIntensity) / 20.0D;
                if (bloodQuarry == null) applyStareAimAssist();
            } else {
                stareTicks = 0;
                previousFeedRows = feedRows = 0.0D;
            }
        }

        private static void tickCursedEyes(Minecraft minecraft) {
            var player = minecraft.player;
            if (player == null || minecraft.level == null) return;
            previousEyesOpacity = eyesOpacity;
            if (eyesTicksLeft > 0 || player.tickCount % 5 == 0) {
                UUID target = findEyesTarget(minecraft);
                if (eyesTicksLeft > 0 && activeEyesTarget != null && !activeEyesTarget.equals(target)) {
                    eyesTicksLeft = Math.min(eyesTicksLeft, EYES_FADE_OUT_TICKS);
                }
            }
            if (eyesTicksLeft > 0) {
                if (eyesTicksLeft <= EYES_FADE_OUT_TICKS) {
                    // Fade from the current opacity, even if the player turned away mid-fade-in.
                    eyesOpacity *= (eyesTicksLeft - 1.0F) / eyesTicksLeft;
                } else {
                    eyesOpacity = Math.min(1.0F, eyesOpacity + 0.05F);
                }
                eyesTicksLeft--;

            }
        }

        private static UUID findEyesTarget(Minecraft minecraft) {
            var player = minecraft.player;
            if (player == null || minecraft.level == null) return null;
            Entity closest = null;
            double closestDistance = HunterMod.STARE_RANGE * HunterMod.STARE_RANGE;
            if (player.isAlive() && minecraft.getCameraEntity() == player) {
                for (var hunter : minecraft.level.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(HunterMod.STARE_RANGE),
                        entity -> entity != player && (entity instanceof HunterDummy || HUNTER_PLAYERS.contains(entity.getUUID())))) {
                    double distance = player.distanceToSqr(hunter);
                    if (distance <= closestDistance && hunter.isAlive() && !hunter.isInvisibleTo(player)
                            && MadGodStare.isLookingAt(player, hunter)) {
                        closest = hunter;
                        closestDistance = distance;
                    }
                }
            }
            return closest == null ? null : closest.getUUID();
        }

        private static void showCursedEyes(UUID target) {
            activeEyesTarget = target;
            previousEyesOpacity = eyesOpacity = 0.0F;
            eyesTicksLeft = target == null ? 3 * 20 : EYES_DURATION_TICKS;
        }

        @SubscribeEvent
        public static void registerEyesPreview(RegisterClientCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("hunter")
                .then(Commands.literal("test")
                    .then(Commands.literal("cursedeyes").executes(context -> {
                        clearStareCue(Minecraft.getInstance());
                        stareCue = StareCue.EYES;
                        showCursedEyes(findEyesTarget(Minecraft.getInstance()));
                        return 1;
                    }))));
        }

        // Draw and flush the eyes before the normal-priority red stare overlay.
        @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
        public static void onRenderCursedEyes(RenderGuiEvent.Post event) {
            float alpha = Mth.lerp(event.getPartialTick(), previousEyesOpacity, eyesOpacity);
            if (alpha <= 0.0F) return;
            GuiGraphics graphics = event.getGuiGraphics();
            int screenWidth = graphics.guiWidth();
            int screenHeight = graphics.guiHeight();
            // Fit the supplied 933 x 740 artwork without stretching it.
            float scale = Math.min(screenWidth * 0.55F / 933, screenHeight * 0.65F / 740);
            int width = Math.round(933 * scale);
            int height = Math.round(740 * scale);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            graphics.setColor(1, 1, 1, alpha);
            graphics.blit(CURSED_EYES, (screenWidth - width) / 2, (screenHeight - height) / 2,
                width, height, 0, 0, 933, 740, 933, 740);
            graphics.flush();
            graphics.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }

        private static void spawnFogSnow(Minecraft minecraft, float intensity) {
            var level = minecraft.level;
            var player = minecraft.player;
            if (level == null || player == null) return;
            var random = level.random;
            int flakes = Mth.floor(6 * intensity + random.nextFloat());
            for (int i = 0; i < flakes; i++) {
                double x = player.getX() + (random.nextDouble() - 0.5) * 14;
                double y = player.getY() + 1 + random.nextDouble() * 5;
                double z = player.getZ() + (random.nextDouble() - 0.5) * 14;
                if (level.isEmptyBlock(BlockPos.containing(x, y, z))) {
                    level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, 0.01, -0.06, 0.0);
                }
            }
        }

        @SubscribeEvent
        public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            MadGodBreathing.clear(Minecraft.getInstance());
            MadGodScreaming.clear(Minecraft.getInstance());
            bloodQuarry = null;
            bloodDestination = Vec3.ZERO;
            showHunterEffects = hunterFogEnabled = hunterStareEnabled = false;
            INFECTED_CHUNKS.clear();
            HUNTER_PLAYERS.clear();
            lastStareCueTimes.clear();
            clearStareCue(Minecraft.getInstance());
            activeEyesTarget = null;
            previousEyesOpacity = eyesOpacity = 0.0F;
            stareHunterId = null;
            stareIntensity = 0.0F;
            fogIntensity = fogTargetIntensity = previousFogIntensity = 0.0F;
            if (fogMusic != null) {
                Minecraft.getInstance().getSoundManager().stop(fogMusic);
                fogMusic = null;
            }
            previousZoom = stareZoom = 0.0F;
            previousFeedRows = feedRows = 0.0D;
        }

        @SubscribeEvent
        public static void onRenderHunterEffects(RenderGuiEvent.Post event) {
            Minecraft minecraft = Minecraft.getInstance();
            if (!showHunterEffects || minecraft.options.hideGui) return;
            String fog = "Cursed Fog: " + (hunterFogEnabled ? "ON" : "OFF");
            String stare = "Stare: " + (hunterStareEnabled ? "ON" : "OFF");
            int right = event.getGuiGraphics().guiWidth() - 8;
            event.getGuiGraphics().drawString(minecraft.font, fog, right - minecraft.font.width(fog), 8,
                hunterFogEnabled ? 0x55FF55 : 0xAAAAAA);
            event.getGuiGraphics().drawString(minecraft.font, stare, right - minecraft.font.width(stare), 20,
                hunterStareEnabled ? 0x55FF55 : 0xAAAAAA);
        }

        @SubscribeEvent
        public static void onRenderHand(RenderHandEvent event) {
            var player = Minecraft.getInstance().player;
            if (player == null) return;
            var arm = player.getMainArm();
            if (event.getHand() == InteractionHand.OFF_HAND) arm = arm.getOpposite();
            if (MadGodLimbs.missingArm(player, arm)) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onRenderHunterArm(RenderArmEvent event) {
            if (MadGodLimbs.missingArm(event.getPlayer(), event.getArm())) {
                event.setCanceled(true);
                return;
            }
            if (!HUNTER_PLAYERS.contains(event.getPlayer().getUUID())) return;

            VertexConsumer buffer = event.getMultiBufferSource()
                .getBuffer(RenderType.entityCutoutNoCull(MadGodModel.TEXTURE));
            HUNTER_PLAYER_MODEL.renderFirstPersonArm(event.getArm(), event.getPoseStack(),
                buffer, event.getPackedLight());
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onRenderHunterPlayer(RenderPlayerEvent.Pre event) {
            Player player = event.getEntity();
            if (!HUNTER_PLAYERS.contains(player.getUUID())) {
                // PlayerRenderer resets visibility from the skin settings before each Pre event.
                hideMissingParts(event.getRenderer().getModel(), MadGodLimbs.lost(player));
                return;
            }

            event.setCanceled(true);

            PoseStack poseStack = event.getPoseStack();
            float partialTick = event.getPartialTick();
            float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
            float headYaw = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
            float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
            float headPitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
            float limbSwingAmount = player.walkAnimation.speed(partialTick);
            float limbSwing = player.walkAnimation.position(partialTick);

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
            poseStack.scale(-1.0F, -1.0F, 1.0F);
            poseStack.scale(MadGodStare.PLAYER_SCALE, MadGodStare.PLAYER_SCALE, MadGodStare.PLAYER_SCALE);
            poseStack.translate(0.0D, -MadGodStare.RENDER_ORIGIN_Y, 0.0D);

            HUNTER_PLAYER_MODEL.setupAnim(player, limbSwing, limbSwingAmount,
                player.tickCount + partialTick, netHeadYaw, headPitch);
            VertexConsumer vertexConsumer = event.getMultiBufferSource()
                .getBuffer(RenderType.entityCutoutNoCull(MadGodModel.TEXTURE));
            HUNTER_PLAYER_MODEL.renderToBuffer(poseStack, vertexConsumer,
                event.getPackedLight(), OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
            poseStack.popPose();
        }

        @SubscribeEvent
        public static void onStareFov(ViewportEvent.ComputeFov event) {
            if (event.usedConfiguredFov()) {
                float zoom = Mth.lerp((float) event.getPartialTick(), previousZoom, stareZoom);
                event.setFOV(event.getFOV() * (1.0D - 0.4D * zoom));
            }
        }

        @SubscribeEvent
        public static void onRenderFog(ViewportEvent.RenderFog event) {
            float intensity = Mth.lerp((float) event.getPartialTick(), previousFogIntensity, fogIntensity);
            if (intensity <= 0.0F) {
                return;
            }
            float vanillaNear = event.getNearPlaneDistance();
            float vanillaFar = event.getFarPlaneDistance();
            float targetFar = Math.min(vanillaFar,
                FOG_FAR_DISTANCE - FOG_FAR_DISTANCE_REDUCTION * intensity);
            float targetNear = Math.min(vanillaNear, Math.min(FOG_NEAR_DISTANCE, targetFar));
            event.setNearPlaneDistance(Mth.lerp(intensity, vanillaNear, targetNear));
            event.setFarPlaneDistance(Mth.lerp(intensity, vanillaFar, targetFar));
            // Forge only applies changed plane distances when this event is
            // canceled; otherwise vanilla keeps its original fog settings.
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFogColor(ViewportEvent.ComputeFogColor event) {
            float intensity = Mth.lerp((float) event.getPartialTick(), previousFogIntensity, fogIntensity);
            if (intensity <= 0.0F) {
                return;
            }
            float blend = FOG_COLOR_BLEND * intensity;
            event.setRed(Mth.lerp(blend, event.getRed(), 0.72F));
            event.setGreen(Mth.lerp(blend, event.getGreen(), 0.01F));
            event.setBlue(Mth.lerp(blend, event.getBlue(), 0.0F));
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
            float alpha = Math.min(0.92F, 0.08F + stareIntensity * 0.84F);
            int frame = (stareTicks / STARE_TICKS_PER_FRAME) % STARE_FRAMES.size();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            graphics.setColor(1, 1, 1, alpha);
            graphics.blit(STARE_FRAMES.get(frame), 0, 0, width, height, 0, 0, 1920, 1080, 1920, 1080);
            graphics.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();

            // Each whole row introduces a new message; older messages keep their identity.
            double rows = Mth.lerp(event.getPartialTick(), previousFeedRows, feedRows);
            long newest = (long) rows;
            float textScale = 1.4F;
            int spacing = (int) (minecraft.font.lineHeight * textScale) + 7;
            int top = height / 4;
            int bottom = height * 3 / 4;
            int y = top + (int) ((rows - newest) * spacing);
            for (long message = newest; message >= 0 && y < bottom; message--, y += spacing) {
                String warning = STARE_WARNINGS.get((int) (message % STARE_WARNINGS.size()));
                Component boldWarning = Component.literal(warning).withStyle(ChatFormatting.BOLD);
                int textAlpha = 255 - 100 * (y - top) / Math.max(1, bottom - top);
                float time = stareTicks + event.getPartialTick();
                float shake = 1.0F + 2.0F * stareIntensity;
                float shakeX = (float) Math.sin(time * 2.7F + message * 1.9D) * shake;
                float shakeY = (float) Math.cos(time * 3.3F + message * 2.3D) * shake;
                graphics.pose().pushPose();
                graphics.pose().translate(width / 2.0F + shakeX, y + shakeY, 0.0F);
                graphics.pose().scale(textScale, textScale, 1.0F);
                graphics.drawString(minecraft.font, boldWarning,
                    -minecraft.font.width(boldWarning) / 2, 0,
                    (textAlpha << 24) | 0x00FFD0D0, true);
                graphics.pose().popPose();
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
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

            int minBuildHeight = minecraft.level.getMinBuildHeight();
            int maxBuildHeight = minecraft.level.getMaxBuildHeight();
            ResourceLocation dimension = minecraft.level.dimension().location();
            long gameTime = minecraft.level.getGameTime();
            Iterator<Map.Entry<InfectedChunk, ChunkEffect>> effects = INFECTED_CHUNKS.entrySet().iterator();
            while (effects.hasNext()) {
                Map.Entry<InfectedChunk, ChunkEffect> entry = effects.next();
                InfectedChunk infected = entry.getKey();
                ChunkEffect effect = entry.getValue();
                long elapsed = gameTime - effect.startTick();
                if (!dimension.equals(infected.dimension()) || elapsed >= effect.chargeTicks() + CHUNK_LINE_FADE_TICKS) {
                    effects.remove();
                    continue;
                }

                double centerX = infected.chunkX() * 16.0D + 8.0D;
                double centerZ = infected.chunkZ() * 16.0D + 8.0D;
                if (Math.abs(centerX - cameraPosition.x) > 144.0D
                        || Math.abs(centerZ - cameraPosition.z) > 144.0D
                        || !event.getFrustum().isVisible(new net.minecraft.world.phys.AABB(
                            centerX - 16, minBuildHeight - 4, centerZ - 16,
                            centerX + 16, maxBuildHeight + 4, centerZ + 16))) {
                    continue;
                }

                if (effect.chargeTicks() > 0) {
                    float progress = Math.max(0.0F,
                        Math.min(1.0F, (elapsed + event.getPartialTick()) / effect.chargeTicks()));
                    drawRisingLines(poseStack, buffer.getBuffer(RenderType.lines()), effect.pattern().segments(),
                        infected.chunkX(), infected.chunkZ(), minBuildHeight, maxBuildHeight, progress, 1.0F);
                    continue;
                }

                float age = elapsed + event.getPartialTick();
                float remaining = Mth.clamp(1.0F - age / CHUNK_LINE_FADE_TICKS, 0.0F, 1.0F);
                if (remaining > 0.0F) {
                    drawRisingLines(poseStack, buffer.getBuffer(RenderType.lines()), effect.pattern().segments(),
                        infected.chunkX(), infected.chunkZ(), minBuildHeight, maxBuildHeight, 1.0F, remaining);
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

        private static void applyStareAimAssist() {
            Minecraft minecraft = Minecraft.getInstance();
            if (stareHunterId == null || minecraft.player == null || minecraft.level == null) {
                return;
            }

            LivingEntity hunter = minecraft.level.getEntitiesOfClass(
                LivingEntity.class, minecraft.player.getBoundingBox().inflate(32.0D),
                entity -> stareHunterId.equals(entity.getUUID()))
                .stream().findFirst().orElse(null);
            if (hunter == null || minecraft.getCameraEntity() != minecraft.player
                    || !minecraft.player.isAlive()) {
                return;
            }

            Vec3 aimPoint = MadGodStare.eyes(hunter);
            if (!MadGodStare.canSee(minecraft.player, aimPoint)) return;
            Vec3 toHunter = aimPoint.subtract(minecraft.player.getEyePosition());
            double horizontalDistance = Math.sqrt(toHunter.x * toHunter.x + toHunter.z * toHunter.z);
            if (toHunter.lengthSqr() == 0.0D) {
                return;
            }

            float targetYaw = (float) Math.toDegrees(Math.atan2(-toHunter.x, toHunter.z));
            float targetPitch = (float) Math.toDegrees(Math.atan2(-toHunter.y, horizontalDistance));
            float yawDifference = Mth.wrapDegrees(targetYaw - minecraft.player.getYRot());
            float pitchDifference = targetPitch - minecraft.player.getXRot();
            if ((Math.abs(yawDifference) > 35.0F || Math.abs(pitchDifference) > 25.0F)
                    && !MadGodStare.isLookingAt(minecraft.player, hunter)) {
                return;
            }

            float assistStrength = 0.25F + stareIntensity * 0.35F;
            float maxStep = 3.0F + stareIntensity * 5.0F;
            minecraft.player.setYRot(minecraft.player.getYRot()
                + Mth.clamp(yawDifference * assistStrength, -maxStep, maxStep));
            minecraft.player.setXRot(minecraft.player.getXRot()
                + Mth.clamp(pitchDifference * assistStrength, -maxStep, maxStep));
        }
    }

    public static void openHunterScreen(List<HunterNetwork.PlayerOption> players, UUID chosen,
            boolean visibleToEveryone, boolean auraEnabled, boolean stareAuraEnabled, int points, boolean refresh) {
        if (refresh) {
            if (Minecraft.getInstance().screen instanceof HunterScreen screen) {
                screen.updateState(players, chosen, visibleToEveryone, auraEnabled, stareAuraEnabled, points);
            }
            return;
        }
        Minecraft.getInstance().setScreen(
            new HunterScreen(players, chosen, visibleToEveryone, auraEnabled, stareAuraEnabled, points));
    }

    public static void setAuraEnabled(UUID hunterId, boolean enabled) {
        // Aura state is sent with the menu data; this hook keeps the client packet API extensible.
    }

    public static void setHunterAppearance(UUID playerId, boolean isHunter) {
        if (isHunter) {
            HUNTER_PLAYERS.add(playerId);
        } else {
            HUNTER_PLAYERS.remove(playerId);
        }
    }

    public static boolean hasCursedSky() {
        return fogTargetIntensity > 0.0F;
    }

    public static float cursedSkylight(float vanillaBrightness, float partialTick) {
        float intensity = Mth.lerp(partialTick, previousFogIntensity, fogIntensity);
        // Vanilla's midnight skylight is 0.2; never brighten a darker environment.
        return Mth.lerp(intensity, vanillaBrightness, Math.min(vanillaBrightness, 0.2F));
    }

    public static void setFogIntensity(float intensity) {
        fogTargetIntensity = Mth.clamp(intensity, 0.0F, 1.0F);
    }

    private static void clearStareCue(Minecraft minecraft) {
        MadGodScreaming.clear(minecraft);
        if (stareWarning != null) minecraft.getSoundManager().stop(stareWarning);
        stareWarning = null;
        stareCue = null;
        eyesTicksLeft = 0;
        previousEyesOpacity = eyesOpacity = 0.0F;
        activeEyesTarget = null;
    }

    public static void setStareState(float intensity, UUID hunterId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (intensity > 0.0F && hunterId != null
                && (stareIntensity <= 0.0F || !hunterId.equals(stareHunterId))
                && minecraft.player != null && minecraft.level != null) {
            // Pick once per encounter. Clear lingering cues before starting a new one.
            clearStareCue(minecraft);
            long now = System.nanoTime();
            List<StareCue> available = new ArrayList<>();
            for (StareCue cue : StareCue.values()) {
                Long lastPlayed = lastStareCueTimes.get(cue);
                if (lastPlayed == null || now - lastPlayed >= STARE_CUE_COOLDOWN_NANOS) {
                    available.add(cue);
                }
            }
            if (!available.isEmpty()) {
                stareCue = available.get(minecraft.player.getRandom().nextInt(available.size()));
                lastStareCueTimes.put(stareCue, now);
            }
            if (stareCue != null) switch (stareCue) {
                case EYES -> ForgeBus.showCursedEyes(hunterId);
                case WARNING -> {
                    stareWarning = SimpleSoundInstance.forUI(STARE_SOUND, 1.0F);
                    minecraft.getSoundManager().play(stareWarning);
                }
                case SCREAM -> { } // The tick below starts and maintains the scream.
            }
        }
        stareIntensity = Math.max(0.0F, Math.min(1.0F, intensity));
        stareHunterId = hunterId;
        MadGodScreaming.tick(minecraft, stareCue == StareCue.SCREAM ? stareIntensity : 0.0F);
    }
    public static void startChunkDeletion(ResourceLocation dimension, int chunkX, int chunkZ,
            int durationTicks) {
        InfectedChunk chunk = new InfectedChunk(dimension, chunkX, chunkZ);
        long startTick = clientGameTime();
        INFECTED_CHUNKS.put(chunk, new ChunkEffect(
            InfectionPattern.create(chunk), startTick, Math.max(1, durationTicks)));
    }

    public static void addInfectedChunk(ResourceLocation dimension, int chunkX, int chunkZ) {
        InfectedChunk chunk = new InfectedChunk(dimension, chunkX, chunkZ);
        ChunkEffect previous = INFECTED_CHUNKS.get(chunk);
        INFECTED_CHUNKS.put(chunk, new ChunkEffect(
            previous == null ? InfectionPattern.create(chunk) : previous.pattern(), clientGameTime(), 0));
    }

    private static long clientGameTime() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0L : minecraft.level.getGameTime();
    }

    private static void drawRisingLines(PoseStack poseStack, VertexConsumer lines,
            List<Segment> segments, int chunkX, int chunkZ, int minBuildHeight,
            int maxBuildHeight, float progress, float opacity) {
        float height = maxBuildHeight - minBuildHeight;
        int alpha = Math.round(255.0F * Mth.clamp(opacity, 0.0F, 1.0F));
        for (Segment segment : segments) {
            Point start = segment.start();
            Point end = segment.end();
            // Reveal the actual crooked segments below the rising front.
            // Clipping (rather than stretching) preserves connected branches.
            if (start.y() > progress && end.y() > progress) continue;
            if (start.y() > progress || end.y() > progress) {
                float t = (progress - start.y()) / (end.y() - start.y());
                Point clipped = new Point(Mth.lerp(t, start.x(), end.x()), progress,
                    Mth.lerp(t, start.z(), end.z()));
                if (start.y() > progress) start = clipped;
                else end = clipped;
            }
            drawLine(poseStack, lines,
                chunkX * 16.0F + start.x(), minBuildHeight + height * start.y(),
                chunkZ * 16.0F + start.z(),
                chunkX * 16.0F + end.x(), minBuildHeight + height * end.y(),
                chunkZ * 16.0F + end.z(), 0, 0, 0, alpha);
        }
    }

    private static void drawLine(PoseStack poseStack, VertexConsumer lines,
            float startX, float startY, float startZ, float endX, float endY, float endZ,
            int red, int green, int blue, int alpha) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normal = pose.normal();
        // The lines shader uses this direction to expand the segment in screen space.
        float dx = endX - startX;
        float dy = endY - startY;
        float dz = endZ - startZ;
        float length = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-6F) return;
        lines.vertex(matrix, startX, startY, startZ)
            .color(red, green, blue, alpha)
            .normal(normal, dx / length, dy / length, dz / length)
            .endVertex();
        lines.vertex(matrix, endX, endY, endZ)
            .color(red, green, blue, alpha)
            .normal(normal, dx / length, dy / length, dz / length)
            .endVertex();
    }

    static float twitch(float time, float phase, float fastSpeed, float amount) {
        return Mth.sin(time * fastSpeed + phase) * amount
            + Mth.sin(time * (fastSpeed * 2.7F) + phase * 1.9F) * amount * 0.35F;
    }

    private record InfectedChunk(ResourceLocation dimension, int chunkX, int chunkZ) {
    }

    private record ChunkEffect(InfectionPattern pattern, long startTick, int chargeTicks) {
    }

    private record Point(float x, float y, float z) {
    }

    private record Segment(Point start, Point end) {
    }

    private record InfectionPattern(List<Segment> segments) {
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

