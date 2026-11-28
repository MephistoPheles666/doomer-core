package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.*;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public abstract class WinterWeatherMixin {
    @Shadow private WeatherEffectRenderer.ColumnInstance createSnowColumnInstance(RandomSource random, long ticks,
            int x, int bottomY, int topY, int z, int light, float partial) { return null; }

    /** Some columns under tree crowns carry their flakes on down to the ground, and which ones keeps changing. */
    @Redirect(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int doomercore$throughCrowns(ClientLevel level, net.minecraft.world.level.levelgen.Heightmap.Types type, int x, int z) {
        int top = level.getHeight(type, x, z);
        if (!level.dimension().equals(MirrorWorld.OVERWORLD) || !hu.samuel.doomercore.CanopySnow.letsThrough(x, z, level.getGameTime()))
            return top;
        return hu.samuel.doomercore.CanopySnow.below(level, x, top, z, level.getMinY());
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void doomercore$storm(ClientLevel level, float partial, Vec3 camera, WeatherRenderState state, CallbackInfo ci) {
        if (!level.dimension().equals(MirrorWorld.NETHER) && !level.dimension().equals(MirrorWorld.END)) return;
        ci.cancel();
        state.intensity = 1;
        state.radius = Math.min(15, Minecraft.getInstance().options.weatherRadius().get());
        int cx = Mth.floor(camera.x), cy = Mth.floor(camera.y), cz = Mth.floor(camera.z);
        RandomSource random = RandomSource.createThreadLocalInstance();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = cz-state.radius; z <= cz+state.radius; z++)
            for (int x = cx-state.radius; x <= cx+state.radius; x++) {
                if (!level.hasChunk(x>>4,z>>4) || level.getBlockState(pos.set(x,cy,z)).isSolid()) continue;
                int bottom = Math.max(level.getMinY(), cy-state.radius);
                for (int y = cy-1; y >= bottom; y--) if (level.getBlockState(pos.set(x,y,z)).isSolid()) { bottom=y+1;break; }
                int top = cy+state.radius;
                if (top <= bottom) continue;
                random.setSeed(x*x*3121L+x*45238971L ^ z*z*418711L+z*13761L);
                int light = LightCoordsUtil.getLightCoords(level,pos.set(x,cy,z));
                light = (light & 0xffff0000) | Math.max(light & 0xffff,0xa0);
                state.snowColumns.add(createSnowColumnInstance(random,level.getGameTime(),x,bottom,top,z,light,partial));
            }
    }
}
