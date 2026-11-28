package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class HumanoidMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void doomercore$smoke(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar)) return;
        float burn = DoomerClient.burn(avatar.id, 0);
        if (burn < 0) return;
        HumanoidModel<?> model = (HumanoidModel<?>)(Object)this;
        CigaretteState extra = (CigaretteState)avatar;
        // While the other hand lifts a beer, the cigarette stays down.
        float reach = extra.doomercore$drinkArm() == null ? SmokingAnimation.reach(burn) : 0;
        boolean left = state.mainArm == HumanoidArm.RIGHT;
        int side = left ? 1 : -1;
        var off = left ? model.leftArm : model.rightArm;
        // The goal moves with the head, so the cigarette finds the lips wherever the player looks.
        Vector3f goal = new Quaternionf().rotationZYX(model.head.zRot, model.head.yRot, model.head.xRot)
                .transform(CigaretteGrip.target(side, extra.doomercore$cigaretteLength()))
                .add(model.head.x, model.head.y, model.head.z);
        Quaternionf atLips = new Quaternionf();
        float stretch = CigaretteGrip.solveArm(side, new Vector3f(off.x, off.y, off.z), goal, atLips);
        Vector3f angles = new Quaternionf().rotationZYX(left ? -.08F : .08F, 0, .06F).slerp(atLips, reach)
                .getEulerAnglesZYX(new Vector3f());
        off.xRot = angles.x;
        off.yRot = angles.y;
        off.zRot = angles.z;
        off.yScale = 1 + (stretch - 1) * reach;
        float light = SmokingAnimation.lighter(burn);
        if (light > 0 && !state.isUsingItem) {
            var main = left ? model.rightArm : model.leftArm;
            main.xRot = -1.25F * light; main.yRot = (left ? -.5F : .5F) * light;
        }
    }
    /** An arm with a beer in its hand holds it out in front, keeping its walking and hitting movements. */
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void doomercore$carryBeer(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar)) return;
        HumanoidModel<?> model = (HumanoidModel<?>)(Object)this;
        for (HumanoidArm arm : HumanoidArm.values()) {
            if (!((CigaretteState)avatar).doomercore$holdsBeer(arm)) continue;
            var limb = arm == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
            limb.xRot -= DrinkAnimation.CARRY_RAISE;
            limb.yRot += arm == HumanoidArm.LEFT ? DrinkAnimation.CARRY_TURN : -DrinkAnimation.CARRY_TURN;
        }
    }

    /** The head goes back and the drinking arm brings the bottle to the lips, wherever the head is turned. */
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void doomercore$drink(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar)) return;
        CigaretteState extra = (CigaretteState)avatar;
        HumanoidArm arm = extra.doomercore$drinkArm();
        if (arm == null) return;
        HumanoidModel<?> model = (HumanoidModel<?>)(Object)this;
        float ticks = extra.doomercore$drinkTicks(), reach = DrinkAnimation.reach(ticks),
                tip = DrinkAnimation.tip(ticks), gulp = DrinkAnimation.gulp(ticks);
        model.head.xRot -= reach * (.18F + .2F * tip + .06F * gulp);
        int side = arm == HumanoidArm.LEFT ? 1 : -1;
        var limb = arm == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
        Vector3f goal = new Quaternionf().rotationZYX(model.head.zRot, model.head.yRot, model.head.xRot)
                .transform(DrinkAnimation.target(side, tip, gulp)).add(model.head.x, model.head.y, model.head.z);
        Quaternionf atLips = new Quaternionf();
        float stretch = CigaretteGrip.solveArm(DrinkAnimation.hand(side), new Vector3f(limb.x, limb.y, limb.z), goal, atLips);
        Vector3f angles = new Quaternionf().rotationZYX(limb.zRot, limb.yRot, limb.xRot).slerp(atLips, reach)
                .getEulerAnglesZYX(new Vector3f());
        limb.xRot = angles.x;
        limb.yRot = angles.y;
        limb.zRot = angles.z;
        limb.yScale = 1 + (stretch - 1) * reach;
    }

    /** Declared after the smoking and drinking arms, so passing out has the last word on the pose. */
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void doomercore$passedOut(HumanoidRenderState state, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar) Tipsiness.pose((HumanoidModel<?>)(Object)this, avatar.id);
    }
}
