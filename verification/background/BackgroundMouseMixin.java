package checks.background;

import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The user keeps working during tests, so the real cursor is never grabbed or moved. */
@Mixin(InputConstants.class)
public abstract class BackgroundMouseMixin {
    @Inject(method = {"grabMouse", "releaseMouse"}, at = @At("HEAD"), cancellable = true)
    private static void doomerchecks$leaveCursor(CallbackInfo ci) { ci.cancel(); }
}
