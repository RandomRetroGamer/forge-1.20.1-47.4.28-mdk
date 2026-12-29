package com.example.hunter;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Run with -PgameTests runClient. Stop once initial resources are baked and checked. */
@Mod.EventBusSubscriber(modid = "hunter", value = Dist.CLIENT)
public final class HunterClientSmokeTest {
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.listener.Priority.LOWEST)
    public static void check(TickEvent.ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (!client.isGameLoadFinished() || !client.isRunning()) return;

        var menu = java.util.Arrays.stream(client.options.keyMappings)
            .filter(key -> key.getName().equals("key.hunter.open_menu")).findFirst().orElseThrow();
        var z = InputConstants.getKey("key.keyboard.z");
        if (!menu.getDefaultKey().equals(z)) throw new AssertionError("Menu must default to Z");
        var grab = java.util.Arrays.stream(client.options.keyMappings)
            .filter(binding -> binding.getName().equals("key.hunter.grab_throw")).findFirst().orElseThrow();
        if (!grab.getDefaultKey().equals(InputConstants.getKey("key.keyboard.f"))) {
            throw new AssertionError("Grab must default to F");
        }
        if (menu.saveString().equals("key.keyboard.keypad.2") && grab.saveString().equals("key.keyboard.print.screen")) {
            throw new AssertionError("Old broken key bindings were not migrated");
        }
        var key = menu.getKey();
        KeyMapping.set(key, true);
        KeyMapping.click(key);
        if (!HunterClient.consumeMenuPress()) throw new AssertionError("Menu key press lost");
        KeyMapping.click(key);
        if (HunterClient.consumeMenuPress()) throw new AssertionError("Menu sent twice on repeat");
        KeyMapping.set(key, false);
        HunterClient.consumeMenuPress();
        KeyMapping.click(key);
        if (!HunterClient.consumeMenuPress()) throw new AssertionError("Short menu tap lost");

        verifySelection();
        var models = client.getModelManager().getBlockStateModelSet();
        if (!(models.get(HunterMod.CORRUPTED_BLOCK.get().defaultBlockState()) instanceof CorruptedBlockModel)) {
            throw new AssertionError("Missing corruption model");
        }
        var dispatcher = client.getEntityRenderDispatcher();
        var renderState = new EntityRenderState();
        for (var type : new net.minecraft.world.entity.EntityType<?>[] {
            HunterMod.TEST_PLAYER.get(), HunterMod.DUMMY.get(), HunterMod.HUNTER_ZOMBIE.get()
        }) {
            renderState.entityType = type;
            if (dispatcher.getRenderer(renderState) == null) throw new AssertionError("Missing renderer for " + type);
        }

        var player = dispatcher.getRenderer(new AvatarRenderState()).createRenderState();
        if (!(player instanceof HunterAvatarState snapshot)) throw new AssertionError("Missing avatar mixin");
        var model = new PlayerModel(client.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
        snapshot.lost = 4;
        model.setupAnim(snapshot);
        if (model.leftArm.visible || model.rightLeg.visible) throw new AssertionError("Missing limb visibility");
        model.setupAnim(new AvatarRenderState());
        if (!model.leftArm.visible || !model.rightLeg.visible) throw new AssertionError("Limb state leaked between players");
        com.mojang.logging.LogUtils.getLogger().info("Mad God client smoke test passed");
        client.stop();
    }

    private static void verifySelection() {
        var first = new HunterNetwork.PlayerOption(UUID.randomUUID(), "First");
        var second = new HunterNetwork.PlayerOption(UUID.randomUUID(), "Second");
        var third = new HunterNetwork.PlayerOption(UUID.randomUUID(), "Third");
        var screen = new HunterScreen(List.of(first, second, third), null, false, false, false, 0) {
            int action = -1;
            UUID selected;
            @Override void choose(int mode, UUID id) { action = mode; selected = id; }
        };
        screen.init(320, 240);
        var left = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
        screen.mouseScrolled(120, 155, 0, -1);
        screen.mouseClicked(new MouseButtonEvent(120, 155, left), false);
        if (screen.action != HunterNetwork.MODE_PLAYER || !second.id().equals(screen.selected)) {
            throw new AssertionError("Visibility selection after scrolling");
        }
        screen.mouseClicked(new MouseButtonEvent(120, 60, left), false);
        screen.updatePoints(50);
        screen.mouseClicked(new MouseButtonEvent(90, 158, left), false);
        screen.mouseClicked(new MouseButtonEvent(120, 135, left), false);
        if (screen.action != HunterNetwork.MODE_LIGHTNING || !first.id().equals(screen.selected)) {
            throw new AssertionError("Small screen target selection after points update");
        }
    }
}
