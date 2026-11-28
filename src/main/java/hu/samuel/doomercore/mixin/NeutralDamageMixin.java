package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.Neutrality;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class NeutralDamageMixin {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void doomercore$protect(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity victim = (LivingEntity)(Object)this;
        if (Neutrality.protect(victim, source)
                || source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) && hu.samuel.doomercore.MirrorWorld.encased(victim))
            cir.setReturnValue(false);
    }
    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void doomercore$remember(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && (Object)this instanceof net.minecraft.world.entity.Mob mob
                && source.getEntity() instanceof LivingEntity attacker) Neutrality.remember(mob, attacker);
    }
}
