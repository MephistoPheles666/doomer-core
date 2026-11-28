package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.WorldLink;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The side of a chunk that is only watching runs nothing: no hoppers, furnaces or spawners, no pending fluid or
 * redstone ticks and no random ticks. Otherwise two copies of one machine would work side by side.
 */
@Mixin(ServerLevel.class)
public abstract class LiveSideMixin {
    @Inject(method = {"shouldTickBlocksAt(J)Z", "isPositionTickingWithEntitiesLoaded(J)Z"}, at = @At("HEAD"), cancellable = true)
    private void doomercore$watching(long chunk, CallbackInfoReturnable<Boolean> cir) {
        if (!WorldLink.live((ServerLevel)(Object)this, new ChunkPos(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))))
            cir.setReturnValue(false);
    }

    @Inject(method = "tickChunk", at = @At("HEAD"), cancellable = true)
    private void doomercore$noRandomTicks(LevelChunk chunk, int speed, CallbackInfo ci) {
        if (!WorldLink.live((ServerLevel)(Object)this, chunk.getPos())) ci.cancel();
    }
}
