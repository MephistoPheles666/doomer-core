package hu.samuel.doomercore.mixin;

import com.mojang.datafixers.util.Pair;
import hu.samuel.doomercore.MirrorWorld;
import hu.samuel.doomercore.WorldLink;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A reflection's own generator knows no structures: they are reality's, at the same coordinates. Every search
 * goes through here, from /locate to eyes of ender, treasure maps and dolphins.
 */
@Mixin(ChunkGenerator.class)
public abstract class StructureLookupMixin {
    @Inject(method = "findNearestMapStructure", at = @At("HEAD"), cancellable = true)
    private void doomercore$reality(ServerLevel level, HolderSet<Structure> structures, BlockPos pos, int radius, boolean skip,
            CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir) {
        if (!MirrorWorld.isShadow(level)) return;
        ServerLevel real = WorldLink.partner(level);
        if (real != null) cir.setReturnValue(real.getChunkSource().getGenerator()
                .findNearestMapStructure(real, structures, pos, radius, skip));
    }
}
