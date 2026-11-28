package hu.samuel.doomercore;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Using a fresh leaf on any wooden fence hangs it underneath to dry. */
public final class GreenTobaccoItem extends Item {
    public GreenTobaccoItem(Properties properties) { super(properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockState fence = level.getBlockState(context.getClickedPos());
        if (!fence.is(BlockTags.WOODEN_FENCES)) return InteractionResult.PASS;
        BlockPos below = context.getClickedPos().below();
        BlockState there = level.getBlockState(below);
        if (!there.canBeReplaced() || !there.getFluidState().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            level.setBlock(below, DoomerCore.DRYING_TOBACCO.defaultBlockState()
                    .setValue(DryingTobaccoBlock.AXIS, axis(fence, context.getHorizontalDirection())), 3);
            level.playSound(null, below, SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, .8F, 1.1F);
            context.getItemInHand().consume(1, context.getPlayer());
        }
        return InteractionResult.SUCCESS;
    }

    /** The bundle runs along the rail; a lone post takes the line across the player's view. */
    private static Direction.Axis axis(BlockState fence, Direction facing) {
        if (fence.getOptionalValue(BlockStateProperties.EAST).orElse(false)
                || fence.getOptionalValue(BlockStateProperties.WEST).orElse(false)) return Direction.Axis.X;
        if (fence.getOptionalValue(BlockStateProperties.NORTH).orElse(false)
                || fence.getOptionalValue(BlockStateProperties.SOUTH).orElse(false)) return Direction.Axis.Z;
        return facing.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
    }
}
