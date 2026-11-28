package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.Tipsiness;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class DownedLookMixin {
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void doomercore$passedOut(CallbackInfo ci) {
        if (Tipsiness.downed()) ci.cancel();
    }
}
