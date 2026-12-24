package com.example.hunter;

import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

/** A single quiet proximity loop, independent of gaze, invisibility and abilities. */
final class MadGodBreathing {
    private static final double RANGE = 12.0;
    private static final float MAX_VOLUME = 0.7F;
    private static final SoundEvent SOUND = SoundEvent.createVariableRangeEvent(
        ResourceLocation.fromNamespaceAndPath("hunter", "mad_god_breathing"));
    private static BreathingLoop loop;

    static void tick(Minecraft minecraft, Set<UUID> hunters) {
        if (minecraft.level == null || minecraft.player == null) {
            clear(minecraft);
            return;
        }
        LivingEntity nearest = null;
        double distanceSquared = RANGE * RANGE;
        for (LivingEntity entity : minecraft.level.getEntitiesOfClass(LivingEntity.class,
                minecraft.player.getBoundingBox().inflate(RANGE),
                entity -> entity != minecraft.player && entity.isAlive()
                    && (entity instanceof HunterDummy || hunters.contains(entity.getUUID())))) {
            double distance = minecraft.player.distanceToSqr(entity);
            if (distance < distanceSquared) {
                nearest = entity;
                distanceSquared = distance;
            }
        }
        if (loop != null && loop.level != minecraft.level) clear(minecraft);
        float targetVolume = nearest == null ? 0.0F
            : MAX_VOLUME * (float) (1.0 - Math.sqrt(distanceSquared) / RANGE);
        if (nearest != null && (loop == null || !minecraft.getSoundManager().isActive(loop))) {
            loop = new BreathingLoop(minecraft, targetVolume);
            minecraft.getSoundManager().play(loop);
        }
        if (loop != null) {
            // Only one loop even when multiple Mad Gods are nearby, preventing volume stacking.
            loop.targetVolume = targetVolume;
        }
    }

    static void clear(Minecraft minecraft) {
        if (loop != null) minecraft.getSoundManager().stop(loop);
        loop = null;
    }

    private static final class BreathingLoop extends AbstractTickableSoundInstance {
        private final net.minecraft.client.multiplayer.ClientLevel level;
        private float targetVolume;

        BreathingLoop(Minecraft minecraft, float initialVolume) {
            super(SOUND, SoundSource.HOSTILE, RandomSource.create());
            level = minecraft.level;
            targetVolume = initialVolume;
            volume = Math.min(initialVolume, 0.05F);
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() { return true; }

        @Override
        public void tick() {
            if (Minecraft.getInstance().level != level) {
                stop();
                return;
            }
            volume = net.minecraft.util.Mth.approach(volume, targetVolume, 0.012F);
            if (targetVolume == 0.0F && volume == 0.0F) stop();
        }
    }

    private MadGodBreathing() {}
}
