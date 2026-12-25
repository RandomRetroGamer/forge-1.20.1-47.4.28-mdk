package com.example.hunter.mixin;

import com.example.hunter.HunterAvatarState;
import com.example.hunter.HunterClient;
import com.example.hunter.LimbTestPlayerRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The same animation path now runs for the player skin and each equipment model.
@Mixin(HumanoidModel.class)
abstract class LimbArmorMixin {
    @Unique private int hunter$hidden;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void hunter$applyLimbs(HumanoidRenderState state, CallbackInfo ci) {
        HumanoidModel<?> model = (HumanoidModel<?>)(Object)this;
        // PlayerModel already resets limbs and sleeves from the current skin flags.
        if (hunter$hidden > 0 && !(model instanceof PlayerModel)) {
            model.leftArm.visible = model.rightArm.visible = true;
            model.leftLeg.visible = model.rightLeg.visible = true;
            model.hat.visible = true;
        }
        if (hunter$hidden >= 5) model.head.visible = true;
        hunter$hidden = switch (state) {
            case HunterAvatarState snapshot -> snapshot.lost;
            case LimbTestPlayerRenderer.State target -> target.lost;
            default -> 0;
        };
        if (hunter$hidden > 0) HunterClient.hideMissingParts(model, hunter$hidden);
    }
}
