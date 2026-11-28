package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.CanopySnow;
import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class CanopySnowMixin {
    @Inject(method = "tickPrecipitation", at = @At("TAIL"))
    private void doomercore$underCrowns(BlockPos column, CallbackInfo ci) {
        ServerLevel level = (ServerLevel)(Object)this;
        if (level.dimension().equals(MirrorWorld.OVERWORLD)) CanopySnow.precipitate(level, column, level.getRandom());
        if (MirrorWorld.isShadow(level)) {
            hu.samuel.doomercore.SnowCaps.precipitate(level, column, level.getRandom());
            hu.samuel.doomercore.UnderSnow.precipitate(level, column, level.getRandom());
        }
    }
}
