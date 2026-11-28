package hu.samuel.doomercore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import hu.samuel.doomercore.DoomerCore;
import hu.samuel.doomercore.LitCigaretteItem;
import hu.samuel.doomercore.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.state.level.*;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class HandsMixin {
    @Shadow private void renderPlayerHand(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidArm arm, PlayerRenderState player) {}
    @Shadow private void swingArm(float attack, PoseStack pose, int side, HumanoidArm arm) {}
    /** One for each hand: both may hold a bottle in the same frame. */
    @Unique private final ItemStackRenderState doomercore$mainItem = new ItemStackRenderState(),
            doomercore$offItem = new ItemStackRenderState();

    @Unique private ItemStackRenderState doomercore$model(InteractionHand hand, ItemStack item) {
        var model = hand == InteractionHand.MAIN_HAND ? doomercore$mainItem : doomercore$offItem;
        model.clear();
        Minecraft mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForLiving(model, item, ItemDisplayContext.HEAD, mc.player);
        return model;
    }

    /** The cigarette pinched between the fingers, filter end in the fist, pointing up and inwards. */
    @Unique private void doomercore$cigarette(PlayerRenderState player, InteractionHand hand, ItemStack item, float attack,
            float height, PoseStack pose, SubmitNodeCollector collector, int light) {
        var avatar = player.avatarRenderState;
        if (avatar.isInvisible) return;
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? avatar.mainArm : avatar.mainArm.getOpposite();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float size = .26F;
        Vector3f axis = new Vector3f(-side * .42F, .84F, -.34F).normalize();
        Vector3f fingers = new Vector3f(side * .43F, -.285F, -.72F);
        // The fingers close a little above the filter end: 3.4 on the model's scale, whose centre is at 8.
        Vector3f center = new Vector3f(axis).mul((8 - 3.4F) / 16 * size).add(fingers);
        Quaternionf handRotation = new Quaternionf().rotateZ(side * 34 * Mth.DEG_TO_RAD).rotateX(-24 * Mth.DEG_TO_RAD);
        doomercore$inHand(player, arm, pose, collector, light, height, attack,
                new Vector3f(side * .022F, -.052F, .012F).add(fingers), handRotation, doomercore$model(hand, item),
                center, new Quaternionf().rotationTo(new Vector3f(0, 1, 0), axis), new Vector3f(size * 1.5F, size, size * 1.5F));
    }

    /**
     * Draws a fist at {@code fist} and an item with it. Taking the item out and hitting with it move the two
     * as one.
     */
    @Unique private void doomercore$inHand(PlayerRenderState player, HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector,
            int light, float height, float attack, Vector3f fist, Quaternionf handRotation, ItemStackRenderState model,
            Vector3f center, Quaternionf rotation, Vector3f size) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        Vector3f handCenter = new Vector3f(-side * .42772F, .64735F, 0).mul(.60F);
        handRotation.transform(handCenter);
        pose.pushPose();
        pose.translate(0, -.6F * height, 0);
        if (attack > 0) {
            pose.translate(side * .56F, -.52F, -.72F);
            swingArm(attack, pose, side, arm);
            pose.translate(-side * .56F, .52F, .72F);
        }
        pose.pushPose();
        pose.translate(fist.x - handCenter.x, fist.y - handCenter.y, fist.z - handCenter.z);
        pose.rotate(handRotation);
        pose.scale(.60F, .60F, .60F);
        renderPlayerHand(pose, collector, light, arm, player);
        pose.popPose();
        pose.pushPose();
        pose.translate(center.x, center.y, center.z);
        pose.rotate(rotation);
        pose.scale(size.x, size.y, size.z);
        model.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
        pose.popPose();
    }
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void doomercore$offhand(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state,
            float partial, float pitch, InteractionHand hand, float attack, ItemStack item, float height,
            PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        // Nothing is held up in front of a face that is passing out.
        if (Tipsiness.downed()) { ci.cancel(); return; }
        var self = Minecraft.getInstance().player;
        if (item.is(DoomerCore.BEER) && self != null && player.avatarRenderState != null) {
            ci.cancel();
            boolean drinking = DrinkAnimation.drinking(self, hand);
            doomercore$beer(player, hand, item, drinking ? self.getTicksUsingItem(partial) : 0, drinking ? 0 : attack,
                    height, pose, collector, light);
            return;
        }
        boolean smoked = hand == InteractionHand.OFF_HAND && item.is(DoomerCore.LIT_CIGARETTE);
        if (!smoked && (item.is(DoomerCore.CIGARETTE) || item.is(DoomerCore.LIT_CIGARETTE))
                && self != null && player.avatarRenderState != null) {
            ci.cancel();
            doomercore$cigarette(player, hand, item, attack, height, pose, collector, light);
            return;
        }
        if (!smoked) return;
        ci.cancel();
        float burn = LitCigaretteItem.smokeTime(item) + partial;
        float reach = DrinkAnimation.drinking(self) ? 0 : SmokingAnimation.reach(burn);
        if (reach < .01 || player.avatarRenderState == null || player.avatarRenderState.isInvisible) return;
        HumanoidArm arm = player.avatarRenderState.mainArm.getOpposite();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        Vector3f grip = new Vector3f(side * (.34F - .20F * reach), -.52F + .29F * reach - (1-reach)*.65F, -.62F + .16F*reach);
        Quaternionf handRotation = new Quaternionf().rotateZ((float)Math.toRadians(side * (22 - 18*reach)))
                .rotateX((float)Math.toRadians(-12 - 18*reach));
        Vector3f handCenter = new Vector3f(-side*.42772F, .64735F, 0).mul(.60F);
        handRotation.transform(handCenter);
        pose.pushPose();
        pose.translate(grip.x-handCenter.x, grip.y-handCenter.y, grip.z-handCenter.z);
        pose.rotate(handRotation);
        pose.scale(.60F,.60F,.60F);
        renderPlayerHand(pose, collector, light, arm, player);
        pose.popPose();
        var mouth = ((CigaretteState)player.avatarRenderState).doomercore$mouthItem();
        if (mouth.isEmpty()) return;
        Quaternionf cigaretteRotation = new Quaternionf().rotateZ((float)Math.toRadians(side * (32 - 24*reach)))
                .rotateX((float)Math.toRadians(-20 - 22*reach));
        Vector3f center = cigaretteRotation.transform(new Vector3f(0,.13F,0)).add(grip);
        pose.pushPose();
        pose.translate(center.x,center.y,center.z);
        pose.rotate(cigaretteRotation);
        pose.scale(.20F,.20F,.20F);
        mouth.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
    /**
     * A hand around the bottle, low at the side while carried. Drinking, it rises to just under the eyes, where
     * the neck leaves the picture at the lips, and the bottom of the bottle comes up further with each gulp.
     */
    @Unique private void doomercore$beer(PlayerRenderState player, InteractionHand hand, ItemStack item, float ticks,
            float attack, float height, PoseStack pose, SubmitNodeCollector collector, int light) {
        var avatar = player.avatarRenderState;
        if (avatar.isInvisible) return;
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? avatar.mainArm : avatar.mainArm.getOpposite();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float reach = DrinkAnimation.reach(ticks), tip = DrinkAnimation.tip(ticks), gulp = DrinkAnimation.gulp(ticks);
        float size = .42F + .04F * reach, angle = (6 + 40 * tip + 6 * gulp) * Mth.DEG_TO_RAD;
        // From the lips towards the bottom of the bottle: away from the face and upwards.
        Vector3f away = new Vector3f(side * .24F, Mth.sin(angle), -Mth.cos(angle)).normalize();
        Quaternionf upright = new Quaternionf().rotateZ(side * 10 * Mth.DEG_TO_RAD).rotateY(side * 20 * Mth.DEG_TO_RAD);
        Quaternionf rotation = upright.slerp(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(away).negate()), reach);
        Vector3f raised = new Vector3f(away).mul(DrinkAnimation.LIP / 16 * size)
                .add(0, -.3F - .016F * gulp, -.38F);
        Vector3f center = new Vector3f(side * .46F, -.235F, -.72F).lerp(raised, reach);
        // The fist closes around the lower part of the bottle, on the side nearer to the eyes.
        Vector3f grip = rotation.transform(new Vector3f(0, DrinkAnimation.GRIP / 16 * size, 0)).add(center)
                .add(new Vector3f(side * .012F, -.02F, .058F).lerp(new Vector3f(side * .055F, -.03F, .035F), reach));
        Quaternionf handRotation = new Quaternionf().rotateZ(side * (34 - 12 * reach) * Mth.DEG_TO_RAD)
                .rotateX((-24 - 8 * reach) * Mth.DEG_TO_RAD);
        doomercore$inHand(player, arm, pose, collector, light, height, attack, grip, handRotation,
                doomercore$model(hand, item), center, rotation, new Vector3f(size));
    }
    @Inject(method = "applyItemArmTransform", at = @At("TAIL"))
    private void doomercore$lighter(PoseStack pose, HumanoidArm arm, float height, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || arm != mc.player.getMainArm() || !mc.player.getMainHandItem().is(Items.FLINT_AND_STEEL)
                || !mc.player.getOffhandItem().is(DoomerCore.LIT_CIGARETTE)) return;
        float lift = SmokingAnimation.lighter(LitCigaretteItem.smokeTime(mc.player.getOffhandItem()));
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        pose.translate(-side*.55F*lift, .33F*lift, .20F*lift);
        pose.rotateDegrees(Axis.ZP, side*30*lift);
    }
}
