package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.WorldLink;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every block change passes through the chunk; WorldLink keeps only those made during a player's action. */
@Mixin(LevelChunk.class)
public abstract class LinkRecordMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void doomercore$record(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
        BlockState before = cir.getReturnValue();
        if (before != null) WorldLink.blockChanged(((LevelChunk)(Object)this).getLevel(), pos, before, state);
    }
}
