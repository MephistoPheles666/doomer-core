package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.UnderSnow;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What stands in snow can be aimed at where the snow is, and digging there takes as long as digging snow. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class UnderSnowMixin {
    @Inject(method = "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("RETURN"), cancellable = true)
    private void doomercore$aimAtSnow(BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        // Only a player's aim: nothing about movement or placement changes.
        if (context instanceof EntityCollisionContext aim && aim.getEntity() instanceof Player && level instanceof Level world
                && UnderSnow.lies(world, world, pos))
            cir.setReturnValue(Shapes.or(cir.getReturnValue(), UnderSnow.layer(world, pos)));
    }

    @Inject(method = "getDestroyProgress", at = @At("HEAD"), cancellable = true)
    private void doomercore$digSnow(Player player, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (!((BlockState)(Object)this).is(Blocks.SNOW) && UnderSnow.aimedAt(player, pos))
            cir.setReturnValue(Blocks.SNOW.defaultBlockState().getDestroyProgress(player, level, pos));
    }
}
