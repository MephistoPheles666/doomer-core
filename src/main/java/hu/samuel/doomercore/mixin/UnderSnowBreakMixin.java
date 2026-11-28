package hu.samuel.doomercore.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import hu.samuel.doomercore.MirrorWorld;
import hu.samuel.doomercore.UnderSnow;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Digging takes either the snow or what stands in it, never both at once. */
@Mixin(ServerPlayerGameMode.class)
public abstract class UnderSnowBreakMixin {
    @Shadow protected ServerLevel level;
    @Shadow @Final protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock")
    private boolean doomercore$oneAtATime(BlockPos pos, Operation<Boolean> original) {
        if (UnderSnow.aimedAt(player, pos)) {
            if (UnderSnow.lies(level, level, pos)) return UnderSnow.dig(player, pos);
            // Digging aimed at snow that has already gone never reaches what stood in it.
            if (MirrorWorld.isShadow(level) && UnderSnow.dug(level, pos)) return false;
        }
        BlockPos foot = UnderSnow.foot(level, pos);
        boolean snowed = UnderSnow.lies(level, level, foot);
        ServerLevel where = level;
        boolean broken = original.call(pos);
        if (broken && where.getBlockState(foot).isAir()) {
            if (snowed) UnderSnow.leaveBehind(where, foot);
            // Whatever is planted there next stands in whole snow again.
            UnderSnow.mark(where, foot, false);
        }
        return broken;
    }
}
