package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NetherPortalBlock.class)
public abstract class NetherTravelMixin {
    @Shadow private TeleportTransition getExitPortal(ServerLevel level, Entity entity, BlockPos entry,
            BlockPos exit, boolean toNether, WorldBorder border) { return null; }

    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void doomercore$destination(ServerLevel level, Entity entity, BlockPos entry,
            CallbackInfoReturnable<TeleportTransition> ci) {
        hu.samuel.doomercore.WorldLink.beforeNetherTravel(level, entity);
        if (!MirrorWorld.isShadow(level)) return;
        boolean toNether = !level.dimension().equals(MirrorWorld.NETHER);
        ServerLevel target = level.getServer().getLevel(toNether ? MirrorWorld.NETHER : MirrorWorld.OVERWORLD);
        if (target == null) { ci.setReturnValue(null); return; }
        double scale = DimensionType.getTeleportationScale(level.dimensionType(), target.dimensionType());
        WorldBorder border = target.getWorldBorder();
        BlockPos approximate = border.clampToBounds(entity.getX()*scale, entity.getY(), entity.getZ()*scale);
        ci.setReturnValue(getExitPortal(target, entity, entry, approximate, toNether, border));
    }
}
