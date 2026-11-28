package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class EffectClearMixin {
    @Inject(method = "removeAllEffects", at = @At("RETURN"))
    private void doomercore$milk(CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof ServerPlayer player) DoomerCore.cancel(player);
    }
}
