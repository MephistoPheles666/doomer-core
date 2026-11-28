package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BaseFireBlock.class)
public abstract class PortalIgnitionMixin {
    @Inject(method = "inPortalDimension", at = @At("HEAD"), cancellable = true)
    private static void doomercore$ignite(Level level, CallbackInfoReturnable<Boolean> ci) {
        if (level.dimension().equals(MirrorWorld.OVERWORLD) || level.dimension().equals(MirrorWorld.NETHER))
            ci.setReturnValue(true);
    }
}
