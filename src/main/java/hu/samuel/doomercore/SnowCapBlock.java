package hu.samuel.doomercore;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Winter snow on fences, walls, slabs, stairs, farmland, cacti, plants and the like. It takes its shape from
 * the block below, can be dug with a shovel for a snowball, and gives way to anything placed into its cell.
 */
public final class SnowCapBlock extends Block {
    public SnowCapBlock(Properties properties) { super(properties); }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        BlockPos below = pos.below();
        VoxelShape shape = Shapes.empty();
        for (AABB box : SnowCaps.boxes(level.getBlockState(below), level, below))
            shape = Shapes.or(shape, Shapes.create(box.move(0, -1, 0)));
        return shape;
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return SnowCaps.fits(level.getBlockState(pos.below()));
    }

    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
        return direction == Direction.DOWN && !SnowCaps.fits(neighbor) ? Blocks.AIR.defaultBlockState() : state;
    }
}
