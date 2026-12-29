package com.example.hunter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.commands.Commands;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderAvatarEvent;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.mojang.math.Axis;
import net.minecraftforge.registries.RegisterEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
        if (model instanceof PlayerModel skin) {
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
    private static final KeyMapping.Category CATEGORY =
        KeyMapping.Category.register(Identifier.fromNamespaceAndPath("hunter", "controls"));
    private static final KeyMapping OPEN_MENU =
        new KeyMapping("key.hunter.open_menu", InputConstants.KEY_Z, CATEGORY);
    private static final KeyMapping GRAB_THROW =
        new KeyMapping("key.hunter.grab_throw", InputConstants.KEY_F, CATEGORY);
    private static boolean checkedBindings;
    private static boolean menuKeyLatched;

    // The first 26.4 build saved ASCII Z/F as SDL Numpad 2/Print Screen.
    // Only migrate the exact old default pair, not individual custom bindings.
    private static void migrateBindings() {
        if (OPEN_MENU.getKey().equals(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_NUMPAD2))
                && GRAB_THROW.getKey().equals(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_PRINTSCREEN))
                && OPEN_MENU.getKeyModifier() == KeyModifier.NONE
                && GRAB_THROW.getKeyModifier() == KeyModifier.NONE) {
            OPEN_MENU.setToDefault();
            GRAB_THROW.setToDefault();
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
        }
    }

    static boolean consumeMenuPress() {
        // Drain repeat events but keep taps that began and ended between ticks.
        boolean clicked = false;
        while (OPEN_MENU.consumeClick()) clicked = true;
        boolean pressed = clicked && !menuKeyLatched;
        menuKeyLatched = OPEN_MENU.isDown();
        return pressed;
    }

    private static float fogIntensity;
    private static float fogTargetIntensity;
    private static final SoundEvent FOG_SOUND = SoundEvent.createVariableRangeEvent(
        Identifier.fromNamespaceAndPath("hunter", "cursed_fog"));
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
    private static boolean stareLocked;
    private static double resistedYaw, resistedPitch;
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
    static final Set<UUID> HUNTER_PLAYERS = new HashSet<>();
    private static final SoundEvent STARE_SOUND = SoundEvent.createVariableRangeEvent(
        Identifier.fromNamespaceAndPath("hunter", "dont_look_upon_him"));
    private enum StareCue { EYES, SCREAM, WARNING }
    private static final long STARE_CUE_COOLDOWN_NANOS = 30_000_000_000L;
    private static final Map<StareCue, Long> lastStareCueTimes = new java.util.EnumMap<>(StareCue.class);
    private static StareCue stareCue;
    private static SimpleSoundInstance stareWarning;
    private static final Identifier CURSED_EYES =
        Identifier.fromNamespaceAndPath("hunter", "textures/gui/cursed_eyes.png");
    private static final List<Identifier> STARE_FRAMES = List.of(
        Identifier.fromNamespaceAndPath("hunter", "textures/gui/stare_2.png"),
        Identifier.fromNamespaceAndPath("hunter", "textures/gui/stare_3.png"),
        Identifier.fromNamespaceAndPath("hunter", "textures/gui/stare_4.png"),
        Identifier.fromNamespaceAndPath("hunter", "textures/gui/stare_5.png"));
    private static final int STARE_TICKS_PER_FRAME = 2;
    private static final int EYES_DURATION_TICKS = 10 * 20;
    private static final int EYES_FADE_OUT_TICKS = 30;
    private static int eyesTicksLeft;
    private static UUID activeEyesTarget;
    private static float eyesOpacity;
    private static float previousEyesOpacity;
    // First-person parts are drawn later, so they cannot share a pose with avatars.
    private static final MadGodModel FIRST_PERSON_MODEL =
        new MadGodModel(MadGodModel.createBodyLayer().bakeRoot());
    private static final MadGodModel HUNTER_PLAYER_MODEL =
        new MadGodModel(MadGodModel.createBodyLayer().bakeRoot());

    @Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void bakeCorruption(ModelEvent.ModifyBakingResult event) {
            CorruptedBlockModel.replace(event.getResults().blockStateModels());
        }

        @SubscribeEvent
        public static void registerEntityLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(MadGodModel.LAYER_LOCATION, MadGodModel::createBodyLayer);
            event.registerLayerDefinition(HunterZombieModel.LAYER_LOCATION, HunterZombieModel::createBodyLayer);
        }

        @SubscribeEvent
        public static void registerEntityRenderers(RegisterEvent event) {
            event.register(ClientRegistries.ENTITY_RENDERER, registry -> {
                registry.register(HunterMod.DUMMY.getId(), (EntityRendererProvider<HunterDummy>) HunterDummyRenderer::new);
                registry.register(HunterMod.TEST_PLAYER.getId(), (EntityRendererProvider<LimbTestPlayer>) LimbTestPlayerRenderer::new);
                registry.register(HunterMod.HUNTER_ZOMBIE.getId(), (EntityRendererProvider<HunterZombie>) HunterZombieRenderer::new);
            });
        }

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN_MENU);
            event.register(GRAB_THROW);
        }
    }

    @Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void onCurseInput(MovementInputUpdateEvent event) {
            var player = Minecraft.getInstance().player;
            if (player == null || player != event.getEntity() || !player.isAlive()) return;
            if (bloodQuarry == null && !MadGodLimbs.isDown(player)) return;
            var input = event.getInput();
            input.moveVector = Vec2.ZERO;
            input.keyPresses = Input.EMPTY;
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
            boolean jump = player.isInWater() || (chase && player.horizontalCollision && player.onGround());
            input.keyPresses = new Input(chase, false, false, false, jump, false, chase);
            input.moveVector = chase ? new Vec2(0, 1) : Vec2.ZERO;
            player.setSprinting(chase && player.getFoodData().getFoodLevel() > 6);
        }

        @SubscribeEvent
        public static boolean onAttack(InputEvent.InteractionKeyMappingTriggered.Attack event) {
            if (!shouldBlockInteraction()) return false;
            event.setSwingHand(false);
            return true;
        }

        @SubscribeEvent
        public static boolean onUse(InputEvent.InteractionKeyMappingTriggered.UseItem event) {
            if (!shouldBlockInteraction()) return false;
            event.setSwingHand(false);
            return true;
        }

        private static boolean shouldBlockInteraction() {
            var player = Minecraft.getInstance().player;
            return bloodQuarry != null || (player != null && MadGodLimbs.isDown(player));
        }

        @SubscribeEvent
        public static void onPlaySound(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
            if (fogTargetIntensity > 0.0F && event.getSound() != null
                    && event.getSound().getSource() == net.minecraft.sounds.SoundSource.MUSIC) {
                event.setSound(null);
            }
        }

        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent.Post event) {
            Minecraft minecraft = Minecraft.getInstance();
            if (!checkedBindings && minecraft.isGameLoadFinished()) {
                migrateBindings();
                checkedBindings = true;
            }
            boolean inGame = minecraft.player != null && minecraft.gui.screen() == null;
            while (GRAB_THROW.consumeClick()) {
                if (inGame) HunterNetwork.sendGrabThrow();
            }
            if (consumeMenuPress() && inGame) {
                minecraft.player.connection.sendCommand("hunter menu");
            }
            if (minecraft.isPaused()) return;
            MadGodBreathing.tick(minecraft, HUNTER_PLAYERS);
            MadGodScreaming.tick(minecraft, stareCue == StareCue.SCREAM ? stareIntensity : 0.0F);
            if (minecraft.player != null && minecraft.level != null && fogTargetIntensity > 0.0F) {
                minecraft.getMusicManager().stopPlaying();
                if (fogMusic == null || !minecraft.getSoundManager().isActive(fogMusic)) {
                    fogMusic = SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(FOG_SOUND));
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
            updateStareLock(minecraft);
            stareZoom = Mth.approach(stareZoom, stareIntensity, 0.04F);
            if (stareIntensity > 0.0F) {
                stareTicks++;
                previousFeedRows = feedRows;
                feedRows += (2.5D + 5.5D * stareIntensity) / 20.0D;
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

        @SubscribeEvent
        public static void registerOverlays(AddGuiOverlayLayersEvent event) {
            event.getLayeredDraw().add(Identifier.fromNamespaceAndPath("hunter", "effects"), (graphics, delta) -> {
                float partialTick = delta.getGameTimeDeltaPartialTick(false);
                onRenderCursedEyes(graphics, partialTick);
                onRenderHunterEffects(graphics);
                onRenderStareOverlay(graphics, partialTick);
            });
        }

        private static void onRenderCursedEyes(GuiGraphicsExtractor graphics, float partialTick) {
            float alpha = Mth.lerp(partialTick, previousEyesOpacity, eyesOpacity);
            if (alpha <= 0.0F) return;
            int screenWidth = graphics.guiWidth();
            int screenHeight = graphics.guiHeight();
            // Fit the supplied 933 x 740 artwork without stretching it.
            float scale = Math.min(screenWidth * 0.55F / 933, screenHeight * 0.65F / 740);
            int width = Math.round(933 * scale);
            int height = Math.round(740 * scale);
            graphics.blit(GuiPipeline.TEXTURED, CURSED_EYES, (screenWidth - width) / 2, (screenHeight - height) / 2,
                0, 0, width, height, 933, 740, 933, 740, (Math.round(alpha * 255) << 24) | 0xFFFFFF);
        }

        private static void spawnFogSnow(Minecraft minecraft, float intensity) {
            var level = minecraft.level;
            var player = minecraft.player;
            if (level == null || player == null) return;
            var random = level.getRandom();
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
            HUNTER_PLAYERS.clear();
            lastStareCueTimes.clear();
            clearStareCue(Minecraft.getInstance());
            activeEyesTarget = null;
            previousEyesOpacity = eyesOpacity = 0.0F;
            stareLocked = false;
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

        private static void onRenderHunterEffects(GuiGraphicsExtractor graphics) {
            Minecraft minecraft = Minecraft.getInstance();
            if (!showHunterEffects || minecraft.gui.hud.isHidden()) return;
            String fog = "Cursed Fog: " + (hunterFogEnabled ? "ON" : "OFF");
            String stare = "Stare: " + (hunterStareEnabled ? "ON" : "OFF");
            int right = graphics.guiWidth() - 8;
            graphics.text(minecraft.font, fog, right - minecraft.font.width(fog), 8,
                hunterFogEnabled ? 0xFF55FF55 : 0xFFAAAAAA);
            graphics.text(minecraft.font, stare, right - minecraft.font.width(stare), 20,
                hunterStareEnabled ? 0xFF55FF55 : 0xFFAAAAAA);
        }

        @SubscribeEvent
        public static boolean onRenderHand(RenderHandEvent event) {
            var player = Minecraft.getInstance().player;
            if (player == null) return false;
            var arm = player.getMainArm();
            if (event.getHand() == InteractionHand.OFF_HAND) arm = arm.getOpposite();
            return MadGodLimbs.missingArm(player, arm);
        }

        @SubscribeEvent
        public static boolean onRenderHunterArm(RenderArmEvent event) {
            var player = Minecraft.getInstance().player;
            if (player == null) return false;
            if (MadGodLimbs.missingArm(player, event.getArm())) return true;
            if (!HUNTER_PLAYERS.contains(player.getUUID())) return false;
            FIRST_PERSON_MODEL.renderFirstPersonArm(event.getArm(), event.getPoseStack(),
                event.getNodeCollector(), event.getPackedLight());
            return true;
        }

        @SubscribeEvent
        public static boolean onRenderHunterPlayer(RenderAvatarEvent.Pre event) {
            if (!(event.getState() instanceof HunterAvatarState state) || !state.hunter) return false;
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            poseStack.rotateDegrees(Axis.YP, 180.0F - state.bodyRot);
            poseStack.scale(-1.0F, -1.0F, 1.0F);
            poseStack.scale(MadGodStare.PLAYER_SCALE, MadGodStare.PLAYER_SCALE, MadGodStare.PLAYER_SCALE);
            poseStack.translate(0.0D, -MadGodStare.RENDER_ORIGIN_Y, 0.0D);
            event.getNodeCollector().submitModel(HUNTER_PLAYER_MODEL, state, poseStack,
                RenderTypes.entityCutout(MadGodModel.TEXTURE), state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            MadGodModel.renderAura(state.ageInTicks, poseStack, event.getNodeCollector());
            poseStack.popPose();
            return true;
        }

        @SubscribeEvent
        public static void onStareFov(ViewportEvent.ComputeFov event) {
            if (event.usedConfiguredFov()) {
                float zoom = Mth.lerp((float) event.getPartialTick(), previousZoom, stareZoom);
                event.setFOV(event.getFOV() * (1.0F - 0.4F * zoom));
            }
        }

        @SubscribeEvent
        public static boolean onRenderFog(ViewportEvent.RenderFog event) {
            float intensity = Mth.lerp((float) event.getPartialTick(), previousFogIntensity, fogIntensity);
            if (intensity <= 0.0F) {
                return false;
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
            return true;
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

        private static void onRenderStareOverlay(GuiGraphicsExtractor graphics, float partialTick) {
            if (stareIntensity <= 0.0F) {
                return;
            }
            Minecraft minecraft = Minecraft.getInstance();
            int width = minecraft.getWindow().getGuiScaledWidth();
            int height = minecraft.getWindow().getGuiScaledHeight();
            float alpha = Math.min(0.92F, 0.08F + stareIntensity * 0.84F);
            int frame = (stareTicks / STARE_TICKS_PER_FRAME) % STARE_FRAMES.size();
            graphics.blit(GuiPipeline.TEXTURED, STARE_FRAMES.get(frame), 0, 0, 0, 0, width, height,
                1920, 1080, 1920, 1080, (Math.round(alpha * 255) << 24) | 0xFFFFFF);

            // Each whole row introduces a new message; older messages keep their identity.
            double rows = Mth.lerp(partialTick, previousFeedRows, feedRows);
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
                float time = stareTicks + partialTick;
                float shake = 1.0F + 2.0F * stareIntensity;
                float shakeX = (float) Math.sin(time * 2.7F + message * 1.9D) * shake;
                float shakeY = (float) Math.cos(time * 3.3F + message * 2.3D) * shake;
                graphics.pose().pushMatrix();
                graphics.pose().translate(width / 2.0F + shakeX, y + shakeY);
                graphics.pose().scale(textScale, textScale);
                graphics.text(minecraft.font, boldWarning,
                    -minecraft.font.width(boldWarning) / 2, 0,
                    (textAlpha << 24) | 0x00FFD0D0, true);
                graphics.pose().popMatrix();
            }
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

    public static boolean isStareLocked() {
        Minecraft minecraft = Minecraft.getInstance();
        return stareLocked && bloodQuarry == null && stareIntensity > 0 && stareHunterId != null
            && minecraft.player != null && minecraft.level != null
            && minecraft.getCameraEntity() == minecraft.player
            && minecraft.level.getEntity(stareHunterId) instanceof LivingEntity hunter
            && hunter.isAlive() && minecraft.player.isAlive()
            && minecraft.player.distanceToSqr(hunter) <= HunterMod.STARE_RANGE * HunterMod.STARE_RANGE
            && MadGodStare.isWithinHold(minecraft.player, hunter)
            && MadGodStare.canSee(minecraft.player, MadGodStare.eyes(hunter));
    }

    public static double stareMouseScale(double yaw, double pitch) {
        if (!isStareLocked()) return 1.0D;
        // Vanilla turn inputs are 0.15 degrees per unit, after sensitivity.
        resistedYaw += yaw * 0.15D;
        resistedPitch += pitch * 0.15D;
        return MadGodStare.mouseScale(stareIntensity, Math.hypot(resistedYaw, resistedPitch));
    }

    private static void updateStareLock(Minecraft minecraft) {
        resistedYaw *= 0.86D;
        resistedPitch *= 0.86D;
        stareLocked = stareIntensity > 0 && stareHunterId != null && bloodQuarry == null
            && minecraft.player != null && minecraft.level != null && minecraft.getCameraEntity() == minecraft.player
            && minecraft.level.getEntity(stareHunterId) instanceof LivingEntity hunter
            && MadGodStare.focus(minecraft.player, hunter, stareIntensity);
        if (!stareLocked) resistedYaw = resistedPitch = 0;
    }

    static void updatePoints(int points) {
        if (Minecraft.getInstance().gui.screen() instanceof HunterScreen screen) screen.updatePoints(points);
    }

    public static void openHunterScreen(List<HunterNetwork.PlayerOption> players, UUID chosen,
            boolean visibleToEveryone, boolean auraEnabled, boolean stareAuraEnabled, int points, boolean refresh) {
        if (refresh) {
            if (Minecraft.getInstance().gui.screen() instanceof HunterScreen screen) {
                screen.updateState(players, chosen, visibleToEveryone, auraEnabled, stareAuraEnabled, points);
            }
            return;
        }
        Minecraft.getInstance().gui.setScreen(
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
        fogTargetIntensity = Math.clamp(intensity, 0.0F, 1.0F);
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
                    stareWarning = SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(STARE_SOUND));
                    minecraft.getSoundManager().play(stareWarning);
                }
                case SCREAM -> { } // The tick below starts and maintains the scream.
            }
        }
        stareIntensity = Math.max(0.0F, Math.min(1.0F, intensity));
        if (hunterId == null || !hunterId.equals(stareHunterId)) resistedYaw = resistedPitch = 0;
        stareHunterId = hunterId;
        // Camera pull runs only on client ticks, not additionally on packet arrival.
        if (stareIntensity <= 0.0F || hunterId == null) stareLocked = false;
        MadGodScreaming.tick(minecraft, stareCue == StareCue.SCREAM ? stareIntensity : 0.0F);
    }

    static float twitch(float time, float phase, float fastSpeed, float amount) {
        return Mth.sin(time * fastSpeed + phase) * amount
            + Mth.sin(time * (fastSpeed * 2.7F) + phase * 1.9F) * amount * 0.35F;
    }

    private HunterClient() {
    }
}
