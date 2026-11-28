package hu.samuel.doomercore.mixin;

import com.mojang.datafixers.util.Pair;
import hu.samuel.doomercore.MirrorWorld;
import hu.samuel.doomercore.WorldLink;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.function.Predicate;

/**
 * A reflection's own generator knows a single biome. Its chunks wear the frozen form of reality's biomes, so
 * /locate biome searches reality, and both names of a biome find it: the usual one and the frozen one.
 */
@Mixin(ServerLevel.class)
public abstract class LocateBiomeMixin {
    @Inject(method = "findClosestBiome3d", at = @At("HEAD"), cancellable = true)
    private void doomercore$reality(Predicate<Holder<Biome>> wanted, BlockPos from, int radius, int across, int upwards,
            CallbackInfoReturnable<Pair<BlockPos, Holder<Biome>>> cir) {
        ServerLevel level = (ServerLevel)(Object)this;
        if (!MirrorWorld.isShadow(level)) return;
        ServerLevel real = WorldLink.partner(level);
        if (real == null) return;
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        cir.setReturnValue(real.findClosestBiome3d(biome -> wanted.test(biome) || wanted.test(MirrorWorld.frozenBiome(biomes, biome)),
                from, radius, across, upwards));
    }
}
