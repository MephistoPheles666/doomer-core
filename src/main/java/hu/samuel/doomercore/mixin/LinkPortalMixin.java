package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.WorldLink;
import net.minecraft.world.level.portal.PortalForcer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The exit portal the game builds must exist on both sides, or returning would bury the player. */
@Mixin(PortalForcer.class)
public abstract class LinkPortalMixin {
    @Inject(method = "createPortal", at = @At("HEAD"))
    private void doomercore$begin(CallbackInfoReturnable<?> cir) { WorldLink.beginAction(); }
    @Inject(method = "createPortal", at = @At("RETURN"))
    private void doomercore$end(CallbackInfoReturnable<?> cir) { WorldLink.endAction(); }
}
