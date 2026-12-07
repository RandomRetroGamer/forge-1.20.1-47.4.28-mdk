package com.example.hunter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;

public final class HunterClient {
    private static final KeyMapping OPEN_MENU =
        new KeyMapping("key.hunter.open_menu", GLFW.GLFW_KEY_Z, "key.categories.hunter");
    private static boolean menuKeyLatched;
    private static float fogIntensity;
    private static float stareIntensity;
    private static int stareTicks;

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

    private HunterClient() {
    }
}
