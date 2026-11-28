package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.BlackoutPose;
import hu.samuel.doomercore.client.DrinkAnimation;
import hu.samuel.doomercore.client.Tipsiness;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The unsteady view of a drunk player, and the first person fall to the ground and back. */
@Mixin(Camera.class)
public abstract class CameraBoozeMixin {
    @Shadow @Final private static Vector3fc UP;
    @Shadow @Final private static Vector3fc LEFT;
    @Shadow @Final private Vector3f up;
    @Shadow @Final private Vector3f left;
    @Shadow @Final private Quaternionf rotation;
    @Shadow private float xRot;
    @Shadow private float yRot;
    @Shadow private Vec3 position;
    @Shadow private Entity entity;
    @Shadow private boolean detached;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void doomercore$unsteady(float partial, CallbackInfo ci) {
        if (entity == null || entity != Minecraft.getInstance().player) return;
        Vector3f sway = Tipsiness.sway(partial);
        float tick = detached ? 0 : Tipsiness.blackout(entity.getId()), pitch = xRot, roll = sway.z;
        if (tick > 0) {
            BlackoutPose pose = BlackoutPose.at(tick);
            float lie = pose.lying();
            pitch = Mth.lerp(lie * lie * (3 - 2 * lie), pitch, -68) + Math.max(0, -pose.torso()) * .9F;
            roll += 15 * Mth.sin(lie * Mth.HALF_PI) + (tick < 44 ? Mth.sin(tick * .22F) * 5 * (1 - lie) : 0);
            setPosition(position.add(0, (pose.eyeHeight() - 1.62F) * entity.getEyeHeight() / 1.62F, 0));
        }
        // Drinking tips the head back a little, and a little more with each gulp.
        if (tick <= 0 && !detached && DrinkAnimation.drinking(Minecraft.getInstance().player)) {
            float ticks = Minecraft.getInstance().player.getTicksUsingItem(partial);
            pitch -= DrinkAnimation.reach(ticks) * (3 + 3 * DrinkAnimation.tip(ticks) + 1.5F * DrinkAnimation.gulp(ticks));
        }
        if (tick <= 0 && sway.lengthSquared() == 0 && pitch == xRot) return;
        setRotation(yRot + sway.x, Mth.clamp(pitch + sway.y, -90, 90));
        rotation.rotateZ(roll * Mth.DEG_TO_RAD);
        UP.rotate(rotation, up);
        LEFT.rotate(rotation, left);
    }

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void doomercore$queasy(float partial, CallbackInfoReturnable<Float> cir) {
        float breathing = Tipsiness.breathing(partial);
        if (breathing != 1) cir.setReturnValue(cir.getReturnValueF() * breathing);
    }
}
