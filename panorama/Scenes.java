package panorama;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import java.util.*;
import java.util.function.Consumer;

/** The twenty title panoramas. Face 0 looks along {@code yaw}; the title screen then turns a full circle. */
final class Scenes {
    static final long DAY = 6000, DUSK = 12300, NIGHT = 12900;

    /** Where the camera ends up: feet position relative to the world, plus the facing of face 0. */
    record Shot(double x, double y, double z, float yaw) {}

    interface Locator { BlockPos find(ServerLevel source); }
    interface Composer { Shot compose(ServerLevel mirror, BlockPos target, long seed); }

    record Scene(String name, long time, Locator locate, int loadRadius, Composer compose) {}

    private static Locator biome(int startX, int startZ, String... names) {
        Set<String> wanted = Set.of(names);
        return source -> {
            var found = source.findClosestBiome3d(biome -> biome.unwrapKey()
                    .map(key -> wanted.contains(key.identifier().getPath())).orElse(false),
                    new BlockPos(startX, 80, startZ), 6400, 32, 64);
            if (found == null) throw new IllegalStateException("No biome " + wanted);
            return found.getFirst();
        };
    }

    private static Locator structure(TagKey<Structure> tag, int startX, int startZ) {
        return source -> {
            BlockPos found = source.findNearestMapStructure(tag, new BlockPos(startX, 80, startZ), 100, false);
            if (found == null) throw new IllegalStateException("No structure " + tag);
            return found;
        };
    }

    private static int ground(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private static int top(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    private static float facing(double fromX, double fromZ, double toX, double toZ) {
        return (float)Math.toDegrees(Math.atan2(-(toX - fromX), toZ - fromZ));
    }

    /** Nearest spot with open air around head height, so no face is buried in foliage. */
    private static BlockPos clearing(ServerLevel level, BlockPos near, int lift, int room) {
        BlockPos best = null;
        int bestScore = Integer.MAX_VALUE;
        for (int dx = -40; dx <= 40; dx += 4) for (int dz = -40; dz <= 40; dz += 4) {
            int x = near.getX() + dx, z = near.getZ() + dz, y = ground(level, x, z) + lift;
            int blocked = 0;
            for (int ax = -room; ax <= room; ax++) for (int az = -room; az <= room; az++) for (int ay = -1; ay <= 3; ay++)
                if (!level.getBlockState(new BlockPos(x + ax, y + ay, z + az)).isAir()) blocked++;
            int silhouettes = 0;
            for (int angle = 0; angle < 360; angle += 45) {
                double r = Math.toRadians(angle);
                if (ground(level, x + (int)(Math.cos(r) * 22), z + (int)(Math.sin(r) * 22)) > y - lift + 4) silhouettes++;
            }
            int score = blocked * 100 - Math.min(6, silhouettes) * 40 + Math.abs(dx) + Math.abs(dz);
            if (score < bestScore) { bestScore = score; best = new BlockPos(x, y, z); }
        }
        return best;
    }

    private static Shot open(ServerLevel level, BlockPos target, int lift, int room) {
        BlockPos spot = clearing(level, target, lift, room);
        // Face the highest ground in the distance: it gives the first view a silhouette.
        float yaw = 0;
        int highest = Integer.MIN_VALUE;
        for (int angle = 0; angle < 360; angle += 30) {
            double r = Math.toRadians(angle);
            int h = ground(level, spot.getX() + (int)(-Math.sin(r) * 48), spot.getZ() + (int)(Math.cos(r) * 48));
            if (h > highest) { highest = h; yaw = angle; }
        }
        return new Shot(spot.getX() + .5, spot.getY(), spot.getZ() + .5, yaw);
    }

    private static Composer natural(int lift, int room, Consumer<Build> dress) {
        return (level, target, seed) -> {
            Shot shot = open(level, target, lift, room);
            BlockPos feet = BlockPos.containing(shot.x, ground(level, (int)Math.floor(shot.x), (int)Math.floor(shot.z)) - 1, shot.z);
            dress.accept(new Build(level, feet, seed));
            return shot;
        };
    }

    private static Composer village(int back, int lift) {
        return (level, target, seed) -> {
            int cx = target.getX(), cz = target.getZ();
            // The locator reports the start chunk; the village centre is within a few blocks.
            BlockPos spot = clearing(level, new BlockPos(cx + back, 80, cz + back), lift, 3);
            Build build = new Build(level, new BlockPos(spot.getX(), ground(level, spot.getX(), spot.getZ()) - 1, spot.getZ()), seed);
            float yaw = facing(spot.getX(), spot.getZ(), cx, cz);
            double r = Math.toRadians(yaw);
            // A few animals standing in the snow, like the original menu picture.
            for (int i = 0; i < 3; i++) {
                int ax = (int)Math.round(-Math.sin(r) * 6 + Math.cos(r) * (i - 1) * 2);
                int az = (int)Math.round(Math.cos(r) * 6 + Math.sin(r) * (i - 1) * 2);
                int ay = ground(level, spot.getX() + ax, spot.getZ() + az) - build.origin.getY();
                if (i == 1) build.spawn(EntityTypes.PIG, ax, ay, az, yaw + 180);
                else build.spawn(EntityTypes.SHEEP, ax, ay, az, yaw + 165 + i * 12);
            }
            return new Shot(spot.getX() + .5, spot.getY(), spot.getZ() + .5, yaw);
        };
    }

    private static Composer summit() {
        return (level, target, seed) -> {
            // Leaves count here: the camera has to stand above every canopy.
            int bx = target.getX(), bz = target.getZ(), best = top(level, bx, bz);
            for (int dx = -48; dx <= 48; dx += 2) for (int dz = -48; dz <= 48; dz += 2) {
                int h = top(level, target.getX() + dx, target.getZ() + dz);
                if (h > best) { best = h; bx = target.getX() + dx; bz = target.getZ() + dz; }
            }
            return new Shot(bx + .5, best + 5, bz + .5, facing(bx, bz, target.getX() + 1, target.getZ() + 1));
        };
    }

    /** A constructed set on flattened land; the camera is given relative to its centre. */
    private static Composer set(int flat, double camX, double camY, double camZ, float yaw, Consumer<Build> stage) {
        return (level, target, seed) -> {
            List<Integer> heights = new ArrayList<>();
            for (int dx = -24; dx <= 24; dx += 8) for (int dz = -24; dz <= 24; dz += 8)
                heights.add(ground(level, target.getX() + dx, target.getZ() + dz) - 1);
            Collections.sort(heights);
            int y = Math.max(63, heights.get(heights.size() / 2));
            for (int cx = -(flat + 16) >> 4; cx <= (flat + 16) >> 4; cx++)
                for (int cz = -(flat + 16) >> 4; cz <= (flat + 16) >> 4; cz++)
                    level.getChunk((target.getX() >> 4) + cx, (target.getZ() >> 4) + cz);
            Build build = new Build(level, new BlockPos(target.getX(), y, target.getZ()), seed);
            build.flatten(flat, 48);
            stage.accept(build);
            return new Shot(target.getX() + camX + .5, y + camY, target.getZ() + camZ + .5, yaw);
        };
    }

    private static void housingEstate(Build b, int litOneIn) {
        b.apartments(-30, 30, 38, 9, 9, litOneIn);
        b.apartments(14, 38, 26, 9, 7, litOneIn);
        b.apartments(-36, -42, 30, 9, 7, litOneIn);
        b.apartments(4, -36, 34, 9, 10, litOneIn);
        b.apartments(-46, -20, 9, 32, 8, litOneIn);
        b.apartments(38, -18, 9, 36, 8, litOneIn);
    }

    private static void courtyard(Build b) {
        b.fill(-34, 0, -2, 34, 0, 1, "gray_concrete_powder");
        for (int x = -28; x <= 28; x += 14) b.lamp(x, 3, 0, -1);
        b.bench(-5, 8, Direction.NORTH);
        b.bench(10, -8, Direction.SOUTH);
        for (int[] t : new int[][]{{-14, 12}, {17, 14}, {-20, -12}, {22, -10}, {6, 20}, {-8, -22}}) b.deadTree(t[0], t[1], 6);
        // Rusty swing frame.
        for (int y = 1; y <= 4; y++) { b.set(-14, y, -8, "iron_bars"); b.set(-9, y, -8, "iron_bars"); }
        for (int x = -14; x <= -9; x++) b.set(x, 5, -8, "iron_bars");
        for (int x : new int[]{-12, -11}) for (int y = 2; y <= 4; y++) b.set(x, y, -8, "iron_chain");
    }

    static List<Scene> all() {
        List<Scene> scenes = new ArrayList<>();
        scenes.add(new Scene("snowed_village", DAY, structure(StructureTags.ON_PLAINS_VILLAGE_MAPS, 0, 0), 6, village(16, 4)));
        scenes.add(new Scene("taiga_village", DUSK, structure(StructureTags.ON_TAIGA_VILLAGE_MAPS, 0, 0), 6, village(-18, 5)));
        scenes.add(new Scene("spruce_forest", DAY, biome(0, 0, "old_growth_spruce_taiga", "old_growth_pine_taiga", "taiga"), 5,
                natural(2, 2, b -> b.spawn(EntityTypes.WOLF, 2, 1, 6, 180))));
        scenes.add(new Scene("mountain_peaks", DAY, biome(0, 0, "jagged_peaks", "frozen_peaks", "snowy_slopes"), 6, summit()));
        scenes.add(new Scene("frozen_river", DAY, biome(-1900, 1500, "river", "frozen_river"), 5, natural(3, 2, b -> {})));
        scenes.add(new Scene("frozen_shore", DUSK, biome(-800, 300, "beach", "snowy_beach", "stony_shore"), 5,
                natural(4, 2, b -> b.spawn(EntityTypes.POLAR_BEAR, 4, 1, 9, 150))));
        scenes.add(new Scene("dark_forest", DAY, biome(0, 0, "dark_forest", "pale_garden"), 5, natural(2, 1, b -> {})));
        scenes.add(new Scene("dead_swamp", DAY, biome(0, 0, "swamp", "mangrove_swamp"), 5, natural(4, 2, b -> {})));
        scenes.add(new Scene("white_desert", DAY, structure(StructureTags.ON_DESERT_VILLAGE_MAPS, 0, 0), 6, village(22, 6)));
        scenes.add(new Scene("windswept_cliffs", DUSK, biome(-1200, -900, "windswept_hills", "windswept_gravelly_hills"), 6, summit()));

        scenes.add(new Scene("panel_estate", DUSK, biome(1600, 0, "plains", "snowy_plains"), 5, set(56, 0, 3, -12, 0, b -> {
            housingEstate(b, 11); courtyard(b); b.snow(56); b.sweep(-34, -2, 34, 1, 6);
        })));
        scenes.add(new Scene("streetlight_road", NIGHT, biome(-1600, 0, "plains", "snowy_plains", "meadow"), 5, set(52, 1, 3, -8, 0, b -> {
            b.fill(-3, 0, -62, 3, 0, 62, "gray_concrete_powder");
            for (int z = -60; z <= 60; z += 12) { b.lamp(-5, z, 1, 0); b.lamp(5, z + 6, -1, 0); }
            for (int z = -54; z <= 54; z += 5) { b.deadTree(-11 - b.random.nextInt(5), z, 5 + b.random.nextInt(3)); b.spruce(13 + b.random.nextInt(7), z + 2, 7 + b.random.nextInt(4)); }
            b.apartments(-40, 22, 20, 8, 5, 14);
            b.snow(52); b.sweep(-3, -62, 3, 62, 5);
        })));
        scenes.add(new Scene("last_bus_stop", NIGHT, biome(0, 1600, "plains", "snowy_plains"), 5, set(44, 4, 3, 12, 153, b -> {
            b.fill(-60, 0, 8, 60, 0, 13, "gray_concrete_powder");
            for (int x = -3; x <= 3; x++) { b.set(x, 4, 5, "polished_deepslate_slab"); b.set(x, 4, 6, "polished_deepslate_slab"); }
            for (int x : new int[]{-3, 3}) for (int y = 1; y <= 3; y++) b.set(x, y, 5, "cobbled_deepslate_wall");
            for (int x = -3; x <= 3; x++) for (int y = 1; y <= 3; y++)
                b.set(x, y, 4, y == 2 && Math.abs(x) < 3 ? "tinted_glass" : "polished_deepslate");
            b.fill(-3, 1, 5, -3, 2, 6, "polished_deepslate");
            b.set(-3, 2, 6, "ochre_froglight");
            b.set(2, 3, 6, b.lantern("lantern", true));
            b.lamp(11, 15, 0, -1); b.lamp(-13, 15, 0, -1);
            b.bench(2, 5, Direction.SOUTH);
            b.set(0, 3, 6, b.lantern("soul_lantern", true));
            b.lamp(6, 7, -1, 0);
            b.lamp(-24, 7, 1, 0);
            b.set(5, 1, 7, "cobbled_deepslate_wall"); b.set(5, 2, 7, "cobbled_deepslate_wall"); b.set(5, 3, 7, "spruce_trapdoor");
            for (int x = -40; x <= 40; x += 6) { b.spruce(x + b.random.nextInt(3), 22 + b.random.nextInt(10), 7 + b.random.nextInt(4)); if (x % 12 == 0) b.deadTree(x, -14 - b.random.nextInt(8), 6); }
            b.spawn(EntityTypes.CAT, -2, 1, 7, 0);
            b.snow(44); b.sweep(-60, 8, 60, 13, 4);
        })));
        scenes.add(new Scene("empty_railway", DAY, biome(0, -1600, "plains", "snowy_plains", "meadow"), 5, set(46, 3, 3, -6, 8, b -> {
            for (int z = -70; z <= 70; z++) {
                for (int x = -2; x <= 2; x++) b.put(x, 0, z, Build.block("gravel"));
                b.set(0, 1, z, Build.with(Build.block("rail"), BlockStateProperties.RAIL_SHAPE, RailShape.NORTH_SOUTH));
                if (z % 3 == 0) { b.put(-1, 0, z, Build.block("dark_oak_planks")); b.put(1, 0, z, Build.block("dark_oak_planks")); }
            }
            for (int z = -64; z <= 64; z += 11) {
                for (int y = 1; y <= 7; y++) b.set(-6, y, z, "spruce_fence");
                for (int x = -7; x <= -5; x++) b.set(x, 7, z, "spruce_fence");
            }
            b.fill(8, 1, 10, 14, 4, 15, "spruce_planks"); b.fill(9, 1, 11, 13, 3, 14, "air"); b.fill(7, 5, 9, 15, 5, 16, "dark_oak_slab");
            b.fill(8, 1, 12, 8, 2, 12, "air"); b.set(8, 3, 14, "ochre_froglight");
            for (int y = 1; y <= 4; y++) b.set(3, y, 14, "cobbled_deepslate_wall");
            b.set(3, 5, 14, "redstone_lamp");
            for (int z = -60; z <= 60; z += 7) { b.spruce(18 + b.random.nextInt(8), z, 7 + b.random.nextInt(4)); b.spruce(-20 - b.random.nextInt(8), z + 3, 7 + b.random.nextInt(4)); }
            b.snow(46); b.sweep(-1, -70, 1, 70, 3);
        })));
        scenes.add(new Scene("lonely_cabin", DUSK, biome(900, -900, "taiga", "snowy_taiga", "plains"), 5, set(36, 1, 3, -3, 5, b -> {
            b.fill(-4, 1, 9, 4, 4, 15, "spruce_planks");
            b.fill(-3, 1, 10, 3, 4, 14, "air");
            for (int x : new int[]{-4, 4}) for (int z : new int[]{9, 15}) b.fill(x, 1, z, x, 4, z, "spruce_log");
            for (int step = 0; step <= 4; step++) {
                b.fill(-5, 5 + step, 8 + step, 5, 5 + step, 8 + step, "dark_oak_planks");
                b.fill(-5, 5 + step, 16 - step, 5, 5 + step, 16 - step, "dark_oak_planks");
                if (step < 4) { b.fill(-4, 5 + step, 9 + step, -4, 5 + step, 15 - step, "spruce_planks"); b.fill(4, 5 + step, 9 + step, 4, 5 + step, 15 - step, "spruce_planks"); }
            }
            b.fill(-2, 2, 9, -1, 3, 9, "ochre_froglight");
            b.fill(2, 1, 9, 2, 2, 9, "air");
            b.set(2, 3, 8, b.lantern("lantern", true));
            b.fill(4, 2, 11, 4, 3, 12, "ochre_froglight"); b.fill(-4, 2, 11, -4, 3, 12, "ochre_froglight");
            b.lamp(-5, 3, 1, 0); b.lamp(7, 8, -1, 0); b.lamp(-9, -10, 1, 0);
            b.set(6, 1, 3, "campfire");
            b.fill(3, 4, 13, 3, 10, 13, "cobblestone");
            b.set(3, 11, 13, "campfire");
            for (int i = 0; i < 6; i++) b.set(-8 + i % 3, 1 + i / 3, 8, Build.block("spruce_log"));
            for (int i = 0; i < 40; i++) {
                double angle = b.random.nextDouble() * Math.PI * 2, r = 22 + b.random.nextInt(14);
                b.spruce((int)(Math.cos(angle) * r), 5 + (int)(Math.sin(angle) * r), 8 + b.random.nextInt(6));
            }
            b.snow(38);
        })));
        scenes.add(new Scene("forgotten_graves", DUSK, biome(-900, 900, "plains", "snowy_plains", "forest"), 5, set(28, 0, 3, -13, 0, b -> {
            for (int x = -18; x <= 18; x++) for (int z : new int[]{-18, 18}) if (Math.abs(x) > 2) b.set(x, 1, z, b.random.nextBoolean() ? "cobblestone_wall" : "mossy_cobblestone_wall");
            for (int z = -18; z <= 18; z++) for (int x : new int[]{-18, 18}) b.set(x, 1, z, b.random.nextBoolean() ? "cobblestone_wall" : "mossy_cobblestone_wall");
            for (int x : new int[]{-3, 3}) { b.fill(x, 1, 18, x, 4, 18, "stone_bricks"); b.set(x, 5, 18, b.lantern("soul_lantern", false)); }
            String[] stones = {"stone_brick_wall", "cobblestone_wall", "mossy_stone_brick_wall", "cracked_stone_bricks", "andesite_wall"};
            for (int x = -13; x <= 13; x += 4) for (int z = -9; z <= 13; z += 5) {
                if (b.random.nextInt(6) == 0) continue;
                b.set(x, 1, z, stones[b.random.nextInt(stones.length)]);
                if (b.random.nextBoolean()) b.set(x, 2, z, "stone_brick_slab");
                b.put(x, 0, z - 1, Build.block("coarse_dirt")); b.put(x, 0, z - 2, Build.block("coarse_dirt"));
            }
            for (int[] t : new int[][]{{-9, 15}, {12, -3}, {-14, -12}, {8, 22}, {-24, 6}, {25, 9}}) b.deadTree(t[0], t[1], 7);
            b.set(2, 1, -6, b.lantern("soul_lantern", false));
            b.lamp(-6, -7, 1, 0); b.lamp(7, 5, -1, 0); b.lamp(-6, 17, 1, 0);
            for (int i = 0; i < 30; i++) { double a = b.random.nextDouble() * Math.PI * 2; b.spruce((int)(Math.cos(a) * 30), (int)(Math.sin(a) * 30), 8 + b.random.nextInt(4)); }
            b.snow(32);
        })));
        scenes.add(new Scene("rooftop_view", NIGHT, biome(2200, 900, "plains", "snowy_plains"), 5, set(56, -11, 33, 34, 160, b -> {
            housingEstate(b, 8); courtyard(b);
            b.snow(56); b.sweep(-34, -2, 34, 1, 6);
            b.set(-9, 33, 33, "iron_bars"); b.set(-9, 34, 33, "iron_bars");
        })));
        scenes.add(new Scene("frozen_pier", DUSK, biome(-2200, -300, "plains", "snowy_plains"), 5, set(46, 0, 4, -2, 0, b -> {
            for (int x = -44; x <= 44; x++) for (int z = -6; z <= 56; z++) {
                if (x * x / 1700.0 + (z - 26) * (z - 26) / 900.0 > 1) continue;
                b.put(x, 0, z, Build.block(b.random.nextInt(9) == 0 ? "packed_ice" : "ice"));
                b.put(x, -1, z, Build.block("blue_ice"));
            }
            for (int z = -10; z <= 24; z++) for (int x = -1; x <= 1; x++) b.set(x, 1, z, "spruce_slab");
            for (int z = -6; z <= 24; z += 6) for (int x : new int[]{-2, 2}) { b.set(x, 1, z, "spruce_log"); b.set(x, 2, z, "spruce_fence"); }
            b.set(2, 3, 24, b.lantern("lantern", false));
            b.fill(6, 1, 14, 7, 1, 19, "dark_oak_planks"); b.fill(5, 2, 15, 5, 2, 18, "dark_oak_stairs"); b.fill(8, 2, 15, 8, 2, 18, "dark_oak_stairs");
            for (int i = 0; i < 60; i++) { double a = b.random.nextDouble() * Math.PI * 2; int x = (int)(Math.cos(a) * (46 + b.random.nextInt(9))), z = 26 + (int)(Math.sin(a) * (35 + b.random.nextInt(9))); if (z < 2 && Math.abs(x) < 26) continue; b.spruce(x, z, 7 + b.random.nextInt(5)); }
            b.lamp(-4, -7, 1, 0); b.lamp(5, 1, -1, 0);
            b.snow(52); b.sweep(-1, -10, 1, 24, 3);
        })));
        scenes.add(new Scene("ruined_church", DUSK, biome(300, 2400, "plains", "snowy_plains", "meadow"), 5, set(32, 3, 3, -5, 6, b -> {
            String[] masonry = {"stone_bricks", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks", "cobblestone"};
            for (int x = -8; x <= 8; x++) for (int z = 6; z <= 30; z++) {
                boolean side = x == -8 || x == 8, end = z == 6 || z == 30;
                if (!side && !end) { if (b.random.nextInt(4) != 0) b.put(x, 0, z, Build.block(masonry[b.random.nextInt(masonry.length)])); continue; }
                int top = 6 + (int)(3 * Math.sin(x * .7 + z * .45)) + b.random.nextInt(2);
                if (z == 30) top = 12 - Math.abs(x) / 2 - b.random.nextInt(2);
                for (int y = 1; y <= top; y++) {
                    boolean window = y >= 3 && y <= 5 && ((side && z % 5 == 1) || (end && Math.abs(x) == 4));
                    boolean door = z == 6 && Math.abs(x) <= 1 && y <= 4;
                    if (!window && !door) b.put(x, y, z, Build.block(masonry[b.random.nextInt(masonry.length)]));
                }
            }
            for (int y = 1; y <= 24; y++) for (int x = -14; x <= -9; x++) for (int z = 25; z <= 30; z++)
                if ((x == -14 || x == -9 || z == 25 || z == 30) && !(y >= 18 && y <= 20 && (x + z) % 2 == 0) && !(y > 21 && b.random.nextInt(3) == 0))
                    b.put(x, y, z, Build.block(masonry[b.random.nextInt(masonry.length)]));
            b.fill(0, 6, 30, 0, 10, 30, "air"); b.fill(-2, 8, 30, 2, 8, 30, "air");
            for (int z = 12; z <= 24; z += 4) for (int x : new int[]{-5, 2}) if (b.random.nextInt(4) != 0) b.bench(x, z, Direction.NORTH);
            b.set(0, 1, 27, "chiseled_stone_bricks"); b.set(0, 2, 27, b.lantern("lantern", false));
            for (int[] glow : new int[][]{{-6, 9}, {6, 15}, {-6, 21}, {6, 27}}) b.set(glow[0], 1, glow[1], b.lantern("lantern", false));
            b.lamp(5, 0, -1, 0); b.lamp(-12, 21, 0, -1);
            for (int[] t : new int[][]{{14, 12}, {-18, 6}, {16, 32}, {-20, 20}}) b.deadTree(t[0], t[1], 8);
            for (int i = 0; i < 40; i++) { double a = b.random.nextDouble() * Math.PI * 2; b.spruce((int)(Math.cos(a) * 34), 14 + (int)(Math.sin(a) * 34), 8 + b.random.nextInt(4)); }
            b.snow(40);
        })));
        scenes.add(new Scene("dying_campfire", NIGHT, biome(-300, -2400, "meadow", "windswept_hills", "plains"), 5, set(14, 0, 3, -5, 0, b -> {
            b.set(0, 1, 2, "campfire");
            b.bench(1, -1, Direction.SOUTH);
            b.set(-3, 1, 2, "stripped_spruce_log"); b.set(3, 1, 3, "stripped_spruce_log");
            b.deadTree(-5, 8, 8);
            b.set(4, 1, -1, "barrel");
            b.set(4, 2, -1, b.lantern("lantern", false));
            b.spawn(EntityTypes.FOX, 5, 1, 7, 160);
            for (int i = 0; i < 22; i++) { double a = b.random.nextDouble() * Math.PI * 2, r = 18 + b.random.nextInt(14); b.spruce((int)(Math.cos(a) * r), (int)(Math.sin(a) * r), 7 + b.random.nextInt(5)); }
            b.snow(34);
        })));
        return scenes;
    }
}
