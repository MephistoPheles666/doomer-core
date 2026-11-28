package panorama;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.Random;

/** Block placement helpers. Coordinates are relative to the scene origin; y=0 is the ground block. */
final class Build {
    final ServerLevel level;
    final BlockPos origin;
    final Random random;

    Build(ServerLevel level, BlockPos origin, long seed) {
        this.level = level; this.origin = origin; this.random = new Random(seed);
    }

    static BlockState block(String name) {
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name));
        if (block == Blocks.AIR && !name.equals("air")) throw new IllegalArgumentException("Unknown block " + name);
        return block.defaultBlockState();
    }

    BlockPos at(int x, int y, int z) { return origin.offset(x, y, z); }

    void set(int x, int y, int z, BlockState state) {
        BlockPos pos = at(x, y, z);
        level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), 3);
    }
    void set(int x, int y, int z, String name) { set(x, y, z, block(name)); }

    /** Fast placement for solid bulk blocks. */
    void put(int x, int y, int z, BlockState state) { level.setBlock(at(x, y, z), state, 2 | 16); }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, String name) {
        BlockState state = block(name);
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, state);
    }

    static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, T value) {
        return state.setValue(property, value);
    }

    BlockState stairs(String name, Direction facing) {
        return with(block(name), BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    BlockState lantern(String name, boolean hanging) {
        return with(block(name), BlockStateProperties.HANGING, hanging);
    }

    /** A level, tidy plain that blends into the surrounding terrain. */
    void flatten(int radius, int clear) {
        BlockState air = block("air"), grass = block("grass_block"), dirt = block("dirt");
        int blend = 10;
        for (int x = -radius - blend; x <= radius + blend; x++) for (int z = -radius - blend; z <= radius + blend; z++) {
            double distance = Math.max(0, Math.hypot(x, z) - radius);
            if (distance > blend) continue;
            int natural = level.getHeight(Heightmap.Types.OCEAN_FLOOR, origin.getX() + x, origin.getZ() + z) - 1 - origin.getY();
            int target = (int)Math.round(natural * Math.min(1, distance / blend));
            for (int y = target + 1; y <= clear; y++) put(x, y, z, air);
            for (int y = Math.min(target - 3, natural); y < target; y++) put(x, y, z, dirt);
            put(x, target, z, grass);
        }
    }

    /** Snow on every sturdy surface, as the reflection does for natural terrain. */
    void snow(int radius) {
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            BlockPos top = new BlockPos(origin.getX() + x,
                    level.getHeight(Heightmap.Types.MOTION_BLOCKING, origin.getX() + x, origin.getZ() + z), origin.getZ() + z);
            BlockState below = level.getBlockState(top.below());
            if (!level.getBlockState(top).isAir() || below.getLightEmission() > 0 || below.is(Blocks.ICE)
                    || below.is(Blocks.PACKED_ICE) || below.is(Blocks.SNOW)) continue;
            if (below.isFaceSturdy(level, top.below(), Direction.UP) || below.getBlock() instanceof LeavesBlock)
                level.setBlock(top, block("snow"), 2 | 16);
        }
    }

    /** Clears snow from a strip so roads and tracks stay readable. */
    void sweep(int x0, int z0, int x1, int z1, int keepOneIn) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++)
            for (int y = 1; y <= 2; y++)
                if (level.getBlockState(at(x, y, z)).is(Blocks.SNOW) && random.nextInt(keepOneIn) != 0)
                    level.setBlock(at(x, y, z), block("air"), 2 | 16);
    }

    void lamp(int x, int z, int armX, int armZ) {
        for (int y = 1; y <= 5; y++) set(x, y, z, "cobbled_deepslate_wall");
        set(x, 6, z, "polished_deepslate_slab");
        set(x + armX, 6, z + armZ, "polished_deepslate_slab");
        set(x + armX, 5, z + armZ, lantern("lantern", true));
    }

    void deadTree(int x, int z, int height) {
        for (int y = 1; y <= height; y++) set(x, y, z, "stripped_spruce_log");
        Direction[] sides = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (int i = 0; i < 5; i++) {
            Direction side = sides[random.nextInt(4)];
            int y = 3 + random.nextInt(Math.max(1, height - 2)), length = 1 + random.nextInt(3);
            for (int n = 1; n <= length; n++)
                set(x + side.getStepX() * n, y + n / 2, z + side.getStepZ() * n, "spruce_fence");
        }
        set(x, height + 1, z, "spruce_fence");
    }

    void spruce(int x, int z, int height) {
        for (int y = 1; y < height; y++) put(x, y, z, block("spruce_log"));
        BlockState leaves = with(block("spruce_leaves"), BlockStateProperties.PERSISTENT, true);
        for (int y = 3; y <= height + 1; y++) {
            int r = Math.max(0, Math.min(3, (height + 1 - y) / 2 + (y % 2 == 0 ? 0 : -1) + 1));
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++)
                if (Math.abs(dx) + Math.abs(dz) <= r + (r > 1 ? 1 : 0) && (dx != 0 || dz != 0 || y >= height)
                        && level.getBlockState(at(x + dx, y, z + dz)).isAir()) put(x + dx, y, z + dz, leaves);
        }
    }

    /** Prefabricated apartment slab: ribbed concrete, rows of dark windows and a few lit ones. */
    void apartments(int x0, int z0, int width, int depth, int floors, int litOneIn) {
        int height = floors * 3 + 1;
        BlockState wall = block("light_gray_concrete"), seam = block("gray_concrete"), dark = block("black_stained_glass"),
                lit = block("ochre_froglight"), roof = block("cyan_terracotta");
        for (int x = 0; x < width; x++) for (int z = 0; z < depth; z++) {
            boolean edgeX = x == 0 || x == width - 1, edgeZ = z == 0 || z == depth - 1;
            put(x0 + x, height, z0 + z, roof);
            if (!edgeX && !edgeZ) continue;
            int along = edgeZ ? x : z;
            for (int y = 1; y < height; y++) {
                BlockState state = along % 6 == 0 || y % 3 == 1 ? seam : wall;
                boolean window = !(edgeX && edgeZ) && y % 3 != 1 && (along % 3 != 0);
                if (window) state = random.nextInt(litOneIn) == 0 ? lit : dark;
                put(x0 + x, y, z0 + z, state);
            }
            put(x0 + x, height + 1, z0 + z, seam);
        }
        for (int i = 3; i < width - 3; i += 8) {
            int z = z0 + depth / 2;
            for (int y = height + 1; y <= height + 3 + random.nextInt(3); y++) set(x0 + i, y, z, "iron_bars");
        }
        // Stairwell entrances on both long sides.
        for (int i = 5; i < width - 3; i += 12) for (int z : new int[]{z0, z0 + depth - 1}) {
            int out = z == z0 ? -1 : 1;
            fill(x0 + i, 1, z, x0 + i + 1, 3, z, "black_concrete");
            fill(x0 + i - 1, 4, z + out, x0 + i + 2, 4, z + out, "gray_concrete");
            set(x0 + i, 3, z + out, lantern("lantern", true));
        }
    }

    void bench(int x, int z, Direction facing) {
        Direction along = facing.getClockWise();
        for (int i = 0; i < 3; i++) set(x + along.getStepX() * i, 1, z + along.getStepZ() * i,
                stairs("spruce_stairs", facing.getOpposite()));
    }

    <T extends Entity> T spawn(EntityType<T> type, double x, double y, double z, float yaw) {
        T entity = type.create(level, EntitySpawnReason.COMMAND);
        if (entity == null) throw new IllegalStateException("Cannot create " + type);
        entity.snapTo(origin.getX() + x + .5, origin.getY() + y, origin.getZ() + z + .5, yaw, 0);
        if (entity instanceof Mob mob) { mob.setNoAi(true); mob.setPersistenceRequired(); }
        entity.setYHeadRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setSilent(true);
        level.addFreshEntity(entity);
        return entity;
    }
}
