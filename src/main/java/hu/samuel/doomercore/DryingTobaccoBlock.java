package hu.samuel.doomercore;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Tobacco leaves hung under a wooden fence. They cure from green to brown over a few minutes. */
public final class DryingTobaccoBlock extends Block {
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    private static final VoxelShape SHAPE = Block.box(1, 3, 1, 15, 16, 15);

    public DryingTobaccoBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AGE, 0).setValue(AXIS, Direction.Axis.X));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(AGE, AXIS); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.above()).is(BlockTags.WOODEN_FENCES);
    }
    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighbour, BlockState neighbourState, RandomSource random) {
        return direction == Direction.UP && !neighbourState.is(BlockTags.WOODEN_FENCES) ? Blocks.AIR.defaultBlockState() : state;
    }
    @Override protected boolean isRandomlyTicking(BlockState state) { return state.getValue(AGE) < 3; }
    @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(AGE) < 3 && random.nextInt(2) == 0) level.setBlock(pos, state.setValue(AGE, state.getValue(AGE) + 1), 2);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(AGE) < 3) return InteractionResult.PASS;
        if (level instanceof ServerLevel) {
            ItemStack dried = new ItemStack(DoomerCore.TOBACCO);
            level.removeBlock(pos, false);
            if (!player.getInventory().add(dried)) Block.popResource(level, pos, dried);
            level.playSound(null, pos, SoundEvents.CROP_BREAK, SoundSource.BLOCKS, .8F, .9F);
        }
        return InteractionResult.SUCCESS;
    }
}
