package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.WorldLink;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EndPlatformFeature.class)
public abstract class LinkEndPlatformMixin {
    @Inject(method = "createEndPlatform", at = @At("HEAD"))
    private static void doomercore$begin(CallbackInfo ci) { WorldLink.beginAction(); }
    @Inject(method = "createEndPlatform", at = @At("RETURN"))
    private static void doomercore$end(CallbackInfo ci) { WorldLink.endAction(); }
}
