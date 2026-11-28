package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.WorldLink;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerExplosion.class)
public abstract class LinkExplosionMixin {
    @Inject(method = "explode", at = @At("HEAD"))
    private void doomercore$begin(CallbackInfoReturnable<Integer> cir) { WorldLink.beginAction(); }
    @Inject(method = "explode", at = @At("RETURN"))
    private void doomercore$end(CallbackInfoReturnable<Integer> cir) { WorldLink.endAction(); }
}
