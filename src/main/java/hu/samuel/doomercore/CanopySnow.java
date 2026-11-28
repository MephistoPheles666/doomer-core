package hu.samuel.doomercore;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Like Bedrock Edition, tree crowns let some of the snow through: on the ground and in the air. */
public final class CanopySnow {
    private static final int DEPTH = 48;

    /** Ground that can carry a snow layer, judged from the block alone. */
    public static boolean supports(BlockGetter level, BlockPos pos, BlockState ground) {
        if (ground.is(BlockTags.CANNOT_SUPPORT_SNOW_LAYER)) return false;
        return ground.is(BlockTags.SUPPORT_OVERRIDE_SNOW_LAYER) || ground.isFaceSturdy(level, pos, Direction.UP);
    }

    /** Hanging and open growth that snow falls past, although it occupies its block. */
    public static boolean veils(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof VineBlock || block instanceof GrowingPlantBlock || block instanceof ChorusPlantBlock
                || block instanceof ChorusFlowerBlock || block instanceof HangingMossBlock || block instanceof MultifaceBlock
                || block instanceof HangingRootsBlock || block instanceof MangroveRootsBlock || block instanceof DryingTobaccoBlock) return true;
        return state.is(BlockTags.CLIMBABLE) && !state.is(Blocks.LADDER) && !state.is(Blocks.SCAFFOLDING);
    }

    /**
     * Snow under hanging growth and, patchily, under crowns of a mirrored chunk. Reads only that chunk, as it
     * is still loading. Older reflections that already have crown snow pass {@code crowns = false}.
     */
    static void cover(LevelChunk chunk, boolean crowns) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            boolean crown = false, veil = false;
            for (int y = top; y > Math.max(chunk.getMinY(), top - DEPTH); y--) {
                pos.set(baseX + x, y, baseZ + z);
                BlockState state = chunk.getBlockState(pos);
                if (state.is(BlockTags.LEAVES)) { crown = true; continue; }
                if (veils(state) && state.getFluidState().isEmpty()) { veil = true; continue; }
                if (state.isAir() || state.is(BlockTags.LOGS) || state.is(Blocks.SNOW)
                        || state.canBeReplaced() && state.getFluidState().isEmpty()
                        || state.getCollisionShape(chunk, pos).isEmpty() && state.getFluidState().isEmpty()) continue;
                BlockPos above = pos.above();
                if ((veil || crowns && crown && patch(baseX + x, baseZ + z)) && chunk.getBlockState(above).isAir()) {
                    if (supports(chunk, pos, state)) chunk.setBlockState(above, Blocks.SNOW.defaultBlockState(), 0);
                    else if (SnowCaps.fits(state)) chunk.setBlockState(above, DoomerCore.SNOW_CAP.defaultBlockState(), 0);
                }
                break;
            }
        }
    }

    /** Most columns, with a few soft gaps instead of single-block noise. */
    private static boolean patch(int x, int z) {
        double fx = x / 3.0, fz = z / 3.0;
        int ix = (int)Math.floor(fx), iz = (int)Math.floor(fz);
        double tx = fx - ix, tz = fz - iz;
        double clump = (hash(ix, iz) * (1 - tx) + hash(ix + 1, iz) * tx) * (1 - tz)
                + (hash(ix, iz + 1) * (1 - tx) + hash(ix + 1, iz + 1) * tx) * tz;
        return clump * .75 + hash(x * 31, z * 17) * .25 < .72;
    }

    private static double hash(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xffff) / 65535.0;
    }

    /** First free block above the ground below a crown, or {@code top} when the column is not under leaves. */
    public static int below(BlockGetter level, int x, int top, int z, int minY) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top - 1, z);
        if (!level.getBlockState(pos).is(BlockTags.LEAVES)) return top;
        for (int y = top - 2; y > Math.max(minY, top - DEPTH); y--) {
            BlockState state = level.getBlockState(pos.setY(y));
            if (state.is(BlockTags.LEAVES) || state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty()) continue;
            return y + 1;
        }
        return top;
    }

    /** Which crown columns drip snow right now. The gaps wander every few seconds. */
    public static boolean letsThrough(int x, int z, long time) {
        long slot = (time + (long)(hash(x, z) * 100)) / 100;
        return hash(x + (int)slot * 7919, z - (int)slot * 6151) < .38;
    }

    /** Slow regrowth under crowns, called for the same random columns as vanilla precipitation. */
    public static void precipitate(ServerLevel level, BlockPos column, RandomSource random) {
        if (random.nextInt(3) != 0) return;
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        int ground = below(level, top.getX(), top.getY(), top.getZ(), level.getMinY());
        if (ground == top.getY()) return;
        BlockPos pos = new BlockPos(top.getX(), ground, top.getZ());
        if (level.getBlockState(pos).isAir() && level.getBrightness(LightLayer.BLOCK, pos) < 10
                && Blocks.SNOW.defaultBlockState().canSurvive(level, pos))
            level.setBlockAndUpdate(pos, Blocks.SNOW.defaultBlockState());
    }
}
