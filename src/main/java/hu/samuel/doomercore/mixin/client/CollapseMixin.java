package hu.samuel.doomercore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import hu.samuel.doomercore.client.BlackoutPose;
import hu.samuel.doomercore.client.Tipsiness;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Turns the whole body about the hips as a player passes out and gets up. */
@Mixin(AvatarRenderer.class)
public abstract class CollapseMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
    private void doomercore$collapse(AvatarRenderState state, PoseStack pose, float bodyRotation, float scale, CallbackInfo ci) {
        float tick = Tipsiness.blackout(state.id);
        if (tick <= 0) return;
        BlackoutPose body = BlackoutPose.at(tick);
        pose.translate(0, body.hip(), 0);
        pose.rotateDegrees(Axis.XP, body.torso());
        pose.translate(0, -BlackoutPose.STAND, 0);
    }
}
