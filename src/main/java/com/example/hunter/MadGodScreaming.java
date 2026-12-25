package com.example.hunter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Playback follows the cursed stare, with a three-second release after looking away. */
final class MadGodScreaming {
    private static final int FADE_OUT_TICKS = 60;
    private static final SoundEvent SOUND = SoundEvent.createVariableRangeEvent(
        ResourceLocation.fromNamespaceAndPath("hunter", "mad_god_screaming"));
    private static ScreamLoop loop;

    static void tick(Minecraft minecraft, float intensity) {
        if (minecraft.level == null || minecraft.player == null || !minecraft.player.isAlive()) {
            clear(minecraft);
            return;
        }
        if (loop != null && loop.level != minecraft.level) {
            clear(minecraft);
        }
        if (loop != null && loop.isStopped()) loop = null;
        if (loop == null && intensity > 0.0F) {
            loop = new ScreamLoop(minecraft);
            minecraft.getSoundManager().play(loop);
        }
        if (loop != null) loop.staring = intensity > 0.0F;
    }

    static void clear(Minecraft minecraft) {
        if (loop != null) minecraft.getSoundManager().stop(loop);
        loop = null;
    }

    private static final class ScreamLoop extends AbstractTickableSoundInstance {
        private final net.minecraft.client.multiplayer.ClientLevel level;
        private boolean staring = true;
        private int releaseTicks;

        ScreamLoop(Minecraft minecraft) {
            super(SOUND, SoundSource.HOSTILE, RandomSource.create());
            level = minecraft.level;
            volume = 1.0F;
            looping = true;
            delay = 0;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            if (Minecraft.getInstance().level != level) {
                stop();
                return;
            }
            if (staring) {
                releaseTicks = 0;
                volume = 1.0F;
            } else {
                float remaining = Math.max(0.0F, 1.0F - ++releaseTicks / (float) FADE_OUT_TICKS);
                // Smoothstep softens both ends of the fade instead of cutting off abruptly.
                volume = remaining * remaining * (3.0F - 2.0F * remaining);
                if (releaseTicks >= FADE_OUT_TICKS) stop();
            }
        }
    }

    private MadGodScreaming() {}
}
