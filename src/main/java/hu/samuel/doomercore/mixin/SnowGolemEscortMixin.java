package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.GolemEscort;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SnowGolem.class)
public abstract class SnowGolemEscortMixin extends AbstractGolem {
    private SnowGolemEscortMixin(EntityType<? extends AbstractGolem> type, Level level) { super(type, level); }

    @Inject(method = "registerGoals", at = @At("TAIL"))
    private void doomercore$escort(CallbackInfo ci) {
        GolemEscort.register((SnowGolem)(Object)this, goalSelector, targetSelector);
    }
}
