package checks.background;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
public abstract class BackgroundGrabMixin {
    @Inject(method = "updateWindowMouseGrab", at = @At("HEAD"), cancellable = true)
    private void doomerchecks$noGrab(CallbackInfo ci) { ci.cancel(); }
}
