package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lava poured in the reflection turns to ice instead of flowing. Reality keeps its lava. */
@Mixin(FlowingFluid.class)
public abstract class ColdLavaMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void doomercore$freeze(ServerLevel level, BlockPos pos, BlockState block, FluidState fluid, CallbackInfo ci) {
        if (MirrorWorld.isShadow(level) && fluid.is(FluidTags.LAVA)) {
            level.setBlockAndUpdate(pos, Blocks.PACKED_ICE.defaultBlockState());
            ci.cancel();
        }
    }
}
