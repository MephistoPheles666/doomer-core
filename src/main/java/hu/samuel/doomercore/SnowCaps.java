package hu.samuel.doomercore;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;

/**
 * Where a snow cap can lie on something a vanilla snow layer cannot rest on, and what it covers there.
 * The cap block stands in the cell above; its boxes reach down onto the top of the block below.
 */
public final class SnowCaps {
    public static final double THICKNESS = 2 / 16.0;
    public enum Kind {
        NONE,
        /** Follows the upward faces of the block's own shape. */
        SURFACE,
        FENCE, GATE, COMPOSTER, POTTED_CACTUS,
        /** Follows the picture of the plant; the client reads where its leaves are. */
        PLANT
    }

    public static Kind kind(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof SlabBlock) return state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM ? Kind.SURFACE : Kind.NONE;
        if (block instanceof StairBlock) return state.getValue(StairBlock.HALF) == Half.BOTTOM ? Kind.SURFACE : Kind.NONE;
        if (block instanceof FenceBlock) return Kind.FENCE;
        if (block instanceof FenceGateBlock) return Kind.GATE;
        if (block instanceof ComposterBlock) return Kind.COMPOSTER;
        if (block instanceof WallBlock || block instanceof FarmlandBlock || block instanceof PathBlock || block instanceof CactusBlock
                || block instanceof BambooStalkBlock || block instanceof BigDripleafBlock || block instanceof LilyPadBlock
                || block instanceof ChorusFlowerBlock) return Kind.SURFACE;
        if (block instanceof FlowerPotBlock pot) {
            if (pot.getPotted() == Blocks.CACTUS) return Kind.POTTED_CACTUS;
            return pot.getPotted() != Blocks.AIR && snowyPlant(pot.getPotted().defaultBlockState()) ? Kind.PLANT : Kind.NONE;
        }
        return snowyPlant(state) ? Kind.PLANT : Kind.NONE;
    }

    /** Plants with something on top for snow to settle on. Grasses, ferns, dead bushes, roots and vines have not. */
    private static boolean snowyPlant(BlockState state) {
        Block block = state.getBlock();
        if (!state.getFluidState().isEmpty()) return false;
        boolean tall = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF);
        if (tall && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.UPPER) return false;
        if (block instanceof SweetBerryBushBlock) return state.getValue(SweetBerryBushBlock.AGE) >= 2;
        return block instanceof SugarCaneBlock || block instanceof SaplingBlock || block instanceof FlowerBlock
                || block instanceof TallFlowerBlock || block instanceof MushroomBlock || block instanceof BushBlock
                || block instanceof FireflyBushBlock || block instanceof CactusFlowerBlock || block instanceof BambooSaplingBlock
                || block instanceof AzaleaBlock || block == Blocks.PITCHER_PLANT;
    }

    public static boolean fits(BlockState support) { return kind(support) != Kind.NONE; }

    /**
     * The cap's boxes in the cell of the block below, which spans 0 to 1; they begin at its upward faces.
     * For plants this is only the outline to aim at.
     */
    public static List<AABB> boxes(BlockState support, BlockGetter level, BlockPos pos) {
        List<AABB> boxes = new ArrayList<>();
        switch (kind(support)) {
            case NONE -> {}
            case SURFACE -> surfaces(boxes, support.getShape(level, pos).toAabbs());
            case FENCE -> fence(boxes, support);
            case GATE -> gate(boxes, support);
            case COMPOSTER -> {
                add(boxes, 0, 16, 0, 16, 2);
                add(boxes, 0, 16, 14, 16, 16);
                add(boxes, 0, 16, 2, 2, 14);
                add(boxes, 14, 16, 2, 16, 14);
            }
            case POTTED_CACTUS -> add(boxes, 6, 16, 6, 10, 10);
            case PLANT -> {
                var shape = support.getShape(level, pos);
                if (!shape.isEmpty()) {
                    AABB bounds = shape.bounds();
                    double x = bounds.getCenter().x, z = bounds.getCenter().z;
                    boxes.add(new AABB(x - .3, bounds.maxY, z - .3, x + .3, bounds.maxY + THICKNESS, z + .3));
                }
            }
        }
        return boxes;
    }

    /** A box in sixteenths: from x0, z0 to x1, z1, resting at height y. */
    private static void add(List<AABB> boxes, double x0, double y, double z0, double x1, double z1) {
        boxes.add(new AABB(x0 / 16, y / 16, z0 / 16, x1 / 16, y / 16 + THICKNESS, z1 / 16));
    }

    /** Every upward face of a shape that nothing taller of the same shape covers. */
    private static void surfaces(List<AABB> out, List<AABB> shape) {
        List<AABB> highest = new ArrayList<>(shape);
        highest.sort((a, b) -> Double.compare(b.maxY, a.maxY));
        for (int i = 0; i < highest.size(); i++) {
            AABB box = highest.get(i);
            List<double[]> free = new ArrayList<>();
            free.add(new double[]{box.minX, box.minZ, box.maxX, box.maxZ});
            // Earlier boxes are as tall or taller: whatever lies under them is hidden or already covered.
            for (int k = 0; k < i; k++) free = subtract(free, highest.get(k));
            for (double[] r : free) out.add(new AABB(r[0], box.maxY, r[1], r[2], box.maxY + THICKNESS, r[3]));
        }
    }

    private static List<double[]> subtract(List<double[]> rectangles, AABB hole) {
        List<double[]> left = new ArrayList<>();
        for (double[] r : rectangles) {
            double x0 = Math.max(r[0], hole.minX), z0 = Math.max(r[1], hole.minZ),
                    x1 = Math.min(r[2], hole.maxX), z1 = Math.min(r[3], hole.maxZ);
            if (x1 - x0 < 1e-5 || z1 - z0 < 1e-5) { left.add(r); continue; }
            if (x0 - r[0] > 1e-5) left.add(new double[]{r[0], r[1], x0, r[3]});
            if (r[2] - x1 > 1e-5) left.add(new double[]{x1, r[1], r[2], r[3]});
            if (z0 - r[1] > 1e-5) left.add(new double[]{x0, r[1], x1, z0});
            if (r[3] - z1 > 1e-5) left.add(new double[]{x0, z1, x1, r[3]});
        }
        return left;
    }

    /** The post, and the upper rail towards every side the fence reaches to. */
    private static void fence(List<AABB> boxes, BlockState state) {
        add(boxes, 6, 16, 6, 10, 10);
        if (state.getValue(CrossCollisionBlock.NORTH)) add(boxes, 7, 15, 0, 9, 6);
        if (state.getValue(CrossCollisionBlock.SOUTH)) add(boxes, 7, 15, 10, 9, 16);
        if (state.getValue(CrossCollisionBlock.WEST)) add(boxes, 0, 15, 7, 6, 9);
        if (state.getValue(CrossCollisionBlock.EAST)) add(boxes, 10, 15, 7, 16, 9);
    }

    /** The two end posts and the upper bars, which swing with the gate. Written for a gate facing south. */
    private static void gate(List<AABB> boxes, BlockState state) {
        double low = state.getValue(FenceGateBlock.IN_WALL) ? 3 : 0;
        Direction facing = state.getValue(FenceGateBlock.FACING);
        List<double[]> parts = new ArrayList<>(List.of(new double[]{0, 16, 7, 2, 9}, new double[]{14, 16, 7, 16, 9}));
        if (state.getValue(FenceGateBlock.OPEN)) {
            parts.add(new double[]{0, 15, 9, 2, 15});
            parts.add(new double[]{14, 15, 9, 16, 15});
        } else parts.add(new double[]{2, 15, 7, 14, 9});
        for (double[] p : parts) {
            double x0 = p[0], z0 = p[2], x1 = p[3], z1 = p[4];
            double[] turned = switch (facing) {
                case WEST -> new double[]{16 - z1, x0, 16 - z0, x1};
                case NORTH -> new double[]{16 - x1, 16 - z1, 16 - x0, 16 - z0};
                case EAST -> new double[]{z0, 16 - x1, z1, 16 - x0};
                default -> new double[]{x0, z0, x1, z1};
            };
            add(boxes, turned[0], p[1] - low, turned[1], turned[2], turned[3]);
        }
    }

    /** Falling snow slowly covers what was built or cleared, as it does elsewhere. */
    public static void precipitate(ServerLevel level, BlockPos column, RandomSource random) {
        if (random.nextInt(3) != 0) return;
        BlockPos top = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, column);
        // Without neighbour or shape updates: settling snow must never disturb what it settles on, since whatever
        // breaks here breaks in reality too.
        if (level.getBlockState(top).isAir() && level.getBrightness(LightLayer.BLOCK, top) < 10
                && fits(level.getBlockState(top.below())))
            level.setBlock(top, DoomerCore.SNOW_CAP.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
}
