package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.Neutrality;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class NeutralMobMixin {
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void doomercore$neutral(LivingEntity target, CallbackInfo ci) {
        if (target != null && !Neutrality.canRetaliate((Mob)(Object)this, target)) ci.cancel();
    }
    @Inject(method = {"getTarget", "getTargetUnchecked"}, at = @At("RETURN"), cancellable = true)
    private void doomercore$brainTarget(CallbackInfoReturnable<LivingEntity> cir) {
        LivingEntity target = cir.getReturnValue();
        if (target != null && !Neutrality.canRetaliate((Mob)(Object)this, target)) cir.setReturnValue(null);
    }
    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void doomercore$peaceful(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (target != null && !Neutrality.canRetaliate((Mob)(Object)this, target)) cir.setReturnValue(false);
    }
    @Inject(method = "serverAiStep", at = {@At("HEAD"), @At("TAIL")})
    private void doomercore$peacefulBrain(CallbackInfo ci) {
        Mob mob = (Mob)(Object)this;
        if (!hu.samuel.doomercore.MirrorWorld.isShadow(mob.level())) return;
        var brain = mob.getBrain();
        var attack = net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET;
        if (brain.hasMemoryValue(attack)) brain.getMemory(attack).ifPresent(target -> {
            if (!Neutrality.canRetaliate(mob, target)) {
                brain.eraseMemory(attack);
                brain.eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET);
            }
        });
    }
}
