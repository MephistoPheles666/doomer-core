package checks;

import hu.samuel.doomercore.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import java.util.function.Consumer;

/** A gallery of everything that gets snow, seen in the reflection. JAVA_TOOL_OPTIONS=-Ddoomer.snow=true */
final class SnowProbe {
    /** name, camera x, y, z, yaw, pitch, field of view */
    private static final Object[][] VIEWS = {
            {"snow-overview", 12.0, -53.0, 4.0, 0F, 38F, 70},
            {"snow-steps", 6.0, -57.6, 8.4, 0F, 34F, 60},
            {"snow-fences", 14.0, -57.4, 8.4, 0F, 36F, 60},
            {"snow-fence-low", 14.5, -59.3, 8.6, 0F, 22F, 60},
            {"snow-farm", 22.0, -57.2, 8.4, 0F, 42F, 60},
            {"snow-cacti", 5.0, -57.6, 14.6, 0F, 30F, 55},
            {"snow-cane", 10.0, -56.6, 15.4, 0F, 38F, 45},
            {"snow-cane-top", 10.5, -55.6, 18.5, 0F, 89F, 45},
            {"snow-flowers", 15.0, -57.8, 14.6, 0F, 32F, 55},
            {"snow-grass", 21.0, -57.8, 14.6, 0F, 32F, 55},
            {"snow-under", 17.0, -59.0, 15.6, 0F, 24F, 55},
            {"snow-ledge", 2.4, -57.0, 22.6, -40F, 28F, 60}};
    private int view, ticks;
    private boolean built;

    private static void set(ServerLevel level, int x, int y, int z, BlockState state) {
        level.setBlock(new BlockPos(x, y, z), state, 2 | 16);
    }

    private static void build(ServerPlayer p) {
        ServerLevel level = p.level();
        for (int x = -4; x < 34; x++) for (int z = 2; z < 30; z++) {
            set(level, x, -61, z, Blocks.GRASS_BLOCK.defaultBlockState());
            for (int y = -60; y < -52; y++) set(level, x, y, z, Blocks.AIR.defaultBlockState());
        }
        // Slabs and stairs: lower and upper, straight and corners.
        BlockState stairs = Blocks.SPRUCE_STAIRS.defaultBlockState();
        set(level, 2, -60, 12, Blocks.STONE_SLAB.defaultBlockState());
        set(level, 3, -60, 12, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        set(level, 5, -60, 12, stairs.setValue(StairBlock.FACING, Direction.SOUTH));
        set(level, 6, -60, 12, stairs.setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.SHAPE, StairsShape.INNER_LEFT));
        set(level, 7, -60, 12, stairs.setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.SHAPE, StairsShape.OUTER_LEFT));
        set(level, 9, -60, 12, stairs.setValue(StairBlock.FACING, Direction.EAST));
        set(level, 10, -60, 12, stairs.setValue(StairBlock.HALF, Half.TOP));
        // A little roof of stairs, like the swamp hut.
        for (int step = 0; step < 3; step++) for (int x = 2; x <= 7; x++)
            set(level, x, -60 + step, 14 - step + 6 + step * 2, stairs.setValue(StairBlock.FACING, Direction.SOUTH));
        // Fences, walls and gates.
        for (int x = 12; x <= 14; x++) set(level, x, -60, 12, Blocks.OAK_FENCE.defaultBlockState()
                .setValue(CrossCollisionBlock.EAST, x < 14).setValue(CrossCollisionBlock.WEST, x > 12)
                .setValue(CrossCollisionBlock.SOUTH, x == 14));
        set(level, 14, -60, 13, Blocks.OAK_FENCE.defaultBlockState().setValue(CrossCollisionBlock.NORTH, true));
        for (int x = 16; x <= 18; x++) set(level, x, -60, 12, Block.updateFromNeighbourShapes(Blocks.COBBLESTONE_WALL.defaultBlockState()
                .setValue(WallBlock.EAST, x < 18 ? WallSide.LOW : WallSide.NONE)
                .setValue(WallBlock.WEST, x > 16 ? WallSide.LOW : WallSide.NONE).setValue(WallBlock.UP, x != 17), level, new BlockPos(x, -60, 12)));
        set(level, 12, -60, 14, Blocks.OAK_FENCE_GATE.defaultBlockState());
        set(level, 16, -60, 14, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.OPEN, true));
        // Composter, farmland with and without crops, path.
        set(level, 20, -60, 12, Blocks.COMPOSTER.defaultBlockState());
        for (int x = 21; x <= 24; x++) for (int z = 12; z <= 14; z++) {
            set(level, x, -61, z, Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7));
            if (z == 13) set(level, x, -60, z, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, x - 19));
        }
        for (int z = 12; z <= 14; z++) set(level, 26, -61, z, Blocks.DIRT_PATH.defaultBlockState());
        // Cacti and potted ones.
        set(level, 3, -61, 18, Blocks.SAND.defaultBlockState());
        set(level, 3, -60, 18, Blocks.CACTUS.defaultBlockState());
        set(level, 5, -60, 18, Blocks.POTTED_CACTUS.defaultBlockState());
        set(level, 7, -60, 18, Blocks.POTTED_POPPY.defaultBlockState());
        // Sugar cane beside water.
        for (int x = 9; x <= 12; x++) set(level, x, -61, 18, Blocks.SAND.defaultBlockState());
        set(level, 9, -60, 18, Blocks.SUGAR_CANE.defaultBlockState());
        set(level, 10, -60, 18, Blocks.SUGAR_CANE.defaultBlockState());
        set(level, 10, -59, 18, Blocks.SUGAR_CANE.defaultBlockState());
        // Plants with tops, and plants without.
        Block[] snowy = {Blocks.POPPY, Blocks.DANDELION, Blocks.OAK_SAPLING, Blocks.RED_MUSHROOM, Blocks.BUSH};
        // Mushrooms only live on such ground in daylight.
        set(level, 16, -61, 18, Blocks.PODZOL.defaultBlockState());
        for (int i = 0; i < snowy.length; i++) set(level, 13 + i, -60, 18, snowy[i].defaultBlockState());
        set(level, 14, -60, 20, Blocks.ROSE_BUSH.defaultBlockState());
        set(level, 14, -59, 20, Blocks.ROSE_BUSH.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        set(level, 16, -60, 20, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3));
        set(level, 18, -60, 20, Blocks.BAMBOO.defaultBlockState());
        Block[] bare = {Blocks.SHORT_GRASS, Blocks.FERN, Blocks.DEAD_BUSH};
        for (int i = 0; i < bare.length; i++) set(level, 20 + i, -60, 18, bare[i].defaultBlockState());
        set(level, 21, -60, 20, Blocks.TALL_GRASS.defaultBlockState());
        set(level, 21, -59, 20, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        // A raised step with plants along its edge.
        for (int x = 4; x <= 7; x++) for (int z = 26; z <= 28; z++) set(level, x, -60, z, Blocks.GRASS_BLOCK.defaultBlockState());
        set(level, 4, -59, 26, Blocks.SHORT_GRASS.defaultBlockState());
        set(level, 6, -59, 26, Blocks.TALL_DRY_GRASS.defaultBlockState());
        set(level, 4, -59, 28, Blocks.FERN.defaultBlockState());
        level.clockManager().setTotalTicks(level.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK)
                .getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD), 6000);
    }

    private static void server(Minecraft mc, Consumer<ServerPlayer> work) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> work.accept(server.getPlayerList().getPlayer(id)));
    }

    void tick(Minecraft mc) {
        ticks++;
        if (!built) {
            mc.gui.setScreen(null);
            server(mc, p -> {
                p.teleportTo(p.level(), 12.5, -58, 4.5, java.util.Set.of(), 0, 30, true);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                build(p);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
                DoomerCore.light(p);
            });
            built = true;
            ticks = 0;
            return;
        }
        if (!MirrorWorld.isShadow(mc.level) || !mc.getConnection().hasClientLoaded()) {
            if (ticks > 600) throw new AssertionError("never reached the reflection");
            return;
        }
        if (view == 0 && ticks < 330) return;
        if (view >= VIEWS.length) { System.out.println("PROBE DONE"); mc.stop(); return; }
        Object[] v = VIEWS[view];
        mc.options.fov().set((Integer)v[6]);
        if (ticks % 40 == 1) server(mc, p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(p.level(), (Double)v[1], (Double)v[2], (Double)v[3], java.util.Set.of(), (Float)v[4], (Float)v[5], true);
        });
        if (ticks % 40 == 36) {
            Screenshot.grab(mc.gameDirectory, v[0] + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
            System.out.println("PROBE SHOT " + v[0]);
            view++;
            ticks = ticks - ticks % 40 + 40;
        }
    }
}
