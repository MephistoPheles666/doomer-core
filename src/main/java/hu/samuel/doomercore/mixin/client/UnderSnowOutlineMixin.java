package hu.samuel.doomercore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import hu.samuel.doomercore.UnderSnow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The outline shows only the part that would be dug, as if the snow and what stands in it were two blocks. */
@Mixin(LevelExtractor.class)
public abstract class UnderSnowOutlineMixin {
    @WrapOperation(method = "extractBlockOutline", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape doomercore$onePart(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
            Operation<VoxelShape> original) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)
                || !UnderSnow.lies(mc.level, mc.level, pos)) return original.call(state, level, pos, context);
        if (UnderSnow.aims(mc.level, hit)) return UnderSnow.layer(mc.level, pos);
        // Asked without a player, a block answers with its own shape alone.
        return original.call(state, level, pos, CollisionContext.empty());
    }
}
