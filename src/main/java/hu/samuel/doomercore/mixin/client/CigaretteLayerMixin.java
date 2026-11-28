package hu.samuel.doomercore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import hu.samuel.doomercore.DoomerCore;
import hu.samuel.doomercore.client.*;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.*;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.joml.*;

@Mixin(PlayerItemInHandLayer.class)
public abstract class CigaretteLayerMixin extends RenderLayer<AvatarRenderState, PlayerModel> {
    protected CigaretteLayerMixin(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }
    @Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", at = @At("HEAD"), cancellable = true)
    private void doomercore$inFingers(AvatarRenderState state, ItemStackRenderState item, ItemStack stack,
            HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        CigaretteState extra = (CigaretteState)state;
        if (extra.doomercore$holdsBeer(arm) && !extra.doomercore$bottle().isEmpty()) {
            ci.cancel();
            doomercore$bottle(state, extra, arm, pose, collector, light);
            return;
        }
        if (!stack.is(DoomerCore.LIT_CIGARETTE) && !stack.is(DoomerCore.CIGARETTE)) return;
        boolean spare = arm == state.mainArm;
        var cigarette = spare ? extra.doomercore$handCigarette() : extra.doomercore$mouthItem();
        if (cigarette.isEmpty()) return;
        float burn = spare ? -1 : DoomerClient.burn(state.id, 0);
        float reach = burn < 0 || extra.doomercore$drinkArm() != null ? 0 : SmokingAnimation.reach(burn);
        float length = spare ? extra.doomercore$handCigaretteLength() : extra.doomercore$cigaretteLength();
        ci.cancel();
        int side = arm == HumanoidArm.LEFT ? 1 : -1;
        PoseStack hand = new PoseStack();
        getParentModel().translateToHand(state, arm, hand);
        PoseStack head = new PoseStack();
        getParentModel().root().translateAndRotate(head);
        getParentModel().head.translateAndRotate(head);
        // The position always comes from the hand, so the cigarette can never drift away from it.
        Vector3f position = hand.last().pose().transformPosition(CigaretteGrip.hand(side, reach, length).div(16));
        Vector3f up = new Vector3f(0, 1, 0);
        Quaternionf carried = hand.last().pose().getNormalizedRotation(new Quaternionf())
                .mul(new Quaternionf().rotationTo(up, CigaretteGrip.carryAxis()));
        Quaternionf smoking = head.last().pose().getNormalizedRotation(new Quaternionf())
                .mul(new Quaternionf().rotationTo(up, CigaretteGrip.mouthAxis(side)));
        Quaternionf rotation = carried.slerp(smoking, reach);
        position.add(rotation.transform(new Vector3f(up))
                .mul((.5F - CigaretteGrip.behind(reach, length)) * CigaretteGrip.LENGTH / 16));
        // The item model is 14 units long; its cross section is widened to stay visible at a distance.
        float scale = CigaretteGrip.LENGTH / 14;
        pose.pushPose();
        pose.mulPose(new Matrix4f().translationRotateScale(position, rotation, new Vector3f(scale * 2.2F, scale, scale * 2.2F)));
        cigarette.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
    }

    /** Held by the fist all the way: upright while carried, turning bottom-up on its way to the lips. */
    @Unique private void doomercore$bottle(AvatarRenderState state, CigaretteState extra, HumanoidArm arm, PoseStack pose,
            SubmitNodeCollector collector, int light) {
        float ticks = extra.doomercore$drinkTicks();
        float reach = extra.doomercore$drinkArm() == arm ? DrinkAnimation.reach(ticks) : 0;
        int side = arm == HumanoidArm.LEFT ? 1 : -1;
        PoseStack hand = new PoseStack();
        getParentModel().translateToHand(state, arm, hand);
        PoseStack body = new PoseStack();
        getParentModel().root().translateAndRotate(body);
        PoseStack head = new PoseStack();
        getParentModel().root().translateAndRotate(head);
        getParentModel().head.translateAndRotate(head);
        Vector3f position = hand.last().pose().transformPosition(
                DrinkAnimation.carried(side).lerp(DrinkAnimation.hand(side), reach).div(16));
        Vector3f up = new Vector3f(0, 1, 0);
        // Carried, the bottle stays upright whatever the arm does; in the model -y is up.
        Quaternionf upright = body.last().pose().getNormalizedRotation(new Quaternionf())
                .mul(new Quaternionf().rotationTo(up, new Vector3f(0, -1, -.1F).normalize()));
        Quaternionf drinking = head.last().pose().getNormalizedRotation(new Quaternionf())
                .mul(new Quaternionf().rotationTo(up, DrinkAnimation.axis(side, DrinkAnimation.tip(ticks),
                        DrinkAnimation.gulp(ticks)).negate()));
        Quaternionf rotation = upright.slerp(drinking, reach);
        position.add(rotation.transform(new Vector3f(up)).mul(-DrinkAnimation.GRIP * DrinkAnimation.SIZE / 16));
        pose.pushPose();
        pose.mulPose(new Matrix4f().translationRotateScale(position, rotation, new Vector3f(DrinkAnimation.SIZE)));
        extra.doomercore$bottle().submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
    }
}
