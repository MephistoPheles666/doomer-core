package hu.samuel.doomercore.mixin;

import net.minecraft.world.level.Level;
import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EndPortalBlock.class)
public abstract class EndTravelMixin {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void doomercore$destination(ServerLevel level, Entity entity, BlockPos entry,
            CallbackInfoReturnable<TeleportTransition> ci) {
        // Bring the destination up to date with whatever was built on its other side.
        boolean shadow = MirrorWorld.isShadow(level);
        boolean leavingEnd = level.dimension().equals(shadow ? MirrorWorld.END : Level.END);
        var destination = leavingEnd ? Level.OVERWORLD : Level.END;
        ServerLevel arrival = level.getServer().getLevel(shadow ? MirrorWorld.shadowFor(destination) : destination);
        if (arrival != null) hu.samuel.doomercore.WorldLink.arrive(arrival, net.minecraft.world.level.ChunkPos.containing(
                leavingEnd ? level.getRespawnData().pos() : ServerLevel.END_SPAWN_POINT), 4);
        if (!shadow) return;
        if (level.dimension().equals(MirrorWorld.END)) {
            if (entity instanceof ServerPlayer player) {
                ci.setReturnValue(MirrorWorld.reflect(player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING)));
            } else {
                var spawn = level.getRespawnData();
                ServerLevel target = level.getServer().getLevel(MirrorWorld.shadowFor(spawn.dimension()));
                if (target == null) { ci.setReturnValue(null); return; }
                Vec3 pos = Vec3.atBottomCenterOf(entity.adjustSpawnLocation(target, spawn.pos()));
                ci.setReturnValue(new TeleportTransition(target, pos, Vec3.ZERO, spawn.yaw(), spawn.pitch(),
                        Relative.union(Relative.DELTA, Relative.ROTATION), TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET)));
            }
        } else {
            ServerLevel target = level.getServer().getLevel(MirrorWorld.END);
            if (target == null) { ci.setReturnValue(null); return; }
            Vec3 pos = Vec3.atBottomCenterOf(ServerLevel.END_SPAWN_POINT);
            target.getChunk(BlockPos.containing(pos));
            EndPlatformFeature.createEndPlatform(target, BlockPos.containing(pos).below(), true);
            if (entity instanceof ServerPlayer) pos = pos.subtract(0,1,0);
            ci.setReturnValue(new TeleportTransition(target, pos, Vec3.ZERO, Direction.WEST.toYRot(), 0,
                    Relative.union(Relative.DELTA, Set.of(Relative.X_ROT)),
                    TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET)));
        }
    }
}
