package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The reflection has no population of its own: its creatures are the real ones, so nothing spawns from its biomes. */
@Mixin(NaturalSpawner.class)
public abstract class NoReflectionSpawnMixin {
    @Inject(method = "spawnForChunk", at = @At("HEAD"), cancellable = true)
    private static void doomercore$noStrangers(ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnState state,
            java.util.List<?> categories, CallbackInfo ci) {
        if (MirrorWorld.isShadow(level)) ci.cancel();
    }
}
