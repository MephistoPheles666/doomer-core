package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({IceBlock.class, SnowLayerBlock.class})
public abstract class ColdBlockMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void doomercore$stayFrozen(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (MirrorWorld.isShadow(level)) ci.cancel();
    }
}
