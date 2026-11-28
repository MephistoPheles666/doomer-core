package checks;

import hu.samuel.doomercore.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Snow caps on partial blocks and plants. */
final class SnowCapChecks {
    private static final ChunkPos HERE = new ChunkPos(20, -20);

    private static BlockPos at(int x, int z) { return new BlockPos(HERE.getMinBlockX() + x, 100, HERE.getMinBlockZ() + z); }

    static void run(MinecraftServer server, Supplier<ServerPlayer> players, BiConsumer<Boolean, String> check) {
        ServerLevel real = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        real.setChunkForced(HERE.x(), HERE.z(), true);
        real.getChunk(HERE.x(), HERE.z());
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = 100; y <= 110; y++) real.setBlock(at(x, z).atY(y), Blocks.AIR.defaultBlockState(), 2);
            real.setBlock(at(x, z).atY(99), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        }
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState();
        Object[][] supports = {
                {"a bottom slab", at(1, 1), Blocks.STONE_SLAB.defaultBlockState()},
                {"stairs", at(3, 1), stairs},
                {"a fence", at(5, 1), Blocks.OAK_FENCE.defaultBlockState()},
                {"a wall", at(7, 1), Blocks.COBBLESTONE_WALL.defaultBlockState()},
                {"a fence gate", at(9, 1), Blocks.OAK_FENCE_GATE.defaultBlockState()},
                {"a composter", at(11, 1), Blocks.COMPOSTER.defaultBlockState()},
                {"a cactus", at(1, 4), Blocks.CACTUS.defaultBlockState()},
                {"a potted cactus", at(3, 4), Blocks.POTTED_CACTUS.defaultBlockState()},
                {"a potted flower", at(5, 4), Blocks.POTTED_POPPY.defaultBlockState()},
                {"sugar cane", at(7, 4), Blocks.SUGAR_CANE.defaultBlockState()},
                {"a flower", at(9, 4), Blocks.POPPY.defaultBlockState()},
                {"a sapling", at(11, 4), Blocks.OAK_SAPLING.defaultBlockState()},
                {"bamboo", at(13, 4), Blocks.BAMBOO.defaultBlockState()}};
        for (Object[] support : supports) real.setBlock((BlockPos)support[1], (BlockState)support[2], 2 | 16);
        real.setBlock(at(1, 4).below(), Blocks.SAND.defaultBlockState(), 2 | 16);
        // Farmland and the path lie in the ground.
        BlockPos field = at(1, 8).below(), crop = at(3, 8).below(), path = at(5, 8).below();
        real.setBlock(field, Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7), 2 | 16);
        real.setBlock(crop, Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7), 2 | 16);
        real.setBlock(crop.above(), Blocks.WHEAT.defaultBlockState(), 2 | 16);
        real.setBlock(path, Blocks.DIRT_PATH.defaultBlockState(), 2 | 16);
        real.setBlock(at(1, 11), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), 2 | 16);
        real.setBlock(at(3, 11), stairs.setValue(StairBlock.HALF, Half.TOP), 2 | 16);
        Block[] bare = {Blocks.SHORT_GRASS, Blocks.FERN, Blocks.DEAD_BUSH};
        for (int i = 0; i < bare.length; i++) real.setBlock(at(5 + 2 * i, 11), bare[i].defaultBlockState(), 2 | 16);
        BlockPos mushroom = at(13, 11);
        real.setBlock(mushroom, Blocks.RED_MUSHROOM.defaultBlockState(), 2 | 16);

        mirror.getChunk(HERE.x(), HERE.z());
        mirror.setChunkForced(HERE.x(), HERE.z(), true);
        var cap = DoomerCore.SNOW_CAP;
        for (Object[] support : supports) {
            BlockPos above = ((BlockPos)support[1]).above();
            check.accept(mirror.getBlockState(above).is(cap) && real.getBlockState(above).isAir(),
                    "snow lies on top of " + support[0] + " in the reflection only");
        }
        check.accept(mirror.getBlockState(field.above()).is(cap) && mirror.getBlockState(path.above()).is(cap), "farmland and paths are snowed over");
        check.accept(mirror.getBlockState(crop.above()).is(Blocks.WHEAT) && !mirror.getBlockState(crop.above(2)).is(cap),
                "crops keep their place on the farmland");
        check.accept(mirror.getBlockState(at(1, 11).above()).is(Blocks.SNOW) && mirror.getBlockState(at(3, 11).above()).is(Blocks.SNOW),
                "top slabs and upside down stairs carry ordinary snow");
        boolean clean = true;
        for (int i = 0; i < bare.length; i++) clean &= mirror.getBlockState(at(5 + 2 * i, 11).above()).isAir();
        check.accept(clean, "grass, ferns and dead bushes get no cap");

        VoxelShape slab = outline(mirror, at(1, 1).above()), fence = outline(mirror, at(5, 1).above()),
                composter = outline(mirror, at(11, 1).above()), big = outline(mirror, at(1, 4).above()),
                small = outline(mirror, at(3, 4).above()), steps = outline(mirror, at(3, 1).above());
        check.accept(slab.bounds().minY == -.5 && slab.bounds().maxY == -.375 && slab.bounds().getXsize() == 1,
                "the snow lies right on a slab, half a block down");
        check.accept(steps.bounds().minY == -.5 && steps.bounds().maxY == .125, "on stairs it follows both steps");
        check.accept(fence.bounds().maxY == .125 && fence.bounds().getXsize() == .25, "a lone fence post gets a small cap");
        check.accept(composter.toAabbs().stream().noneMatch(box -> box.contains(new Vec3(.5, .06, .5)))
                && composter.bounds().getXsize() == 1, "on a composter only the rim is snowed");
        check.accept(big.bounds().getXsize() == .875 && small.bounds().getXsize() == .25,
                "a standing cactus carries more snow than a potted one: " + big.bounds().getXsize() + " and " + small.bounds().getXsize());
        check.accept(mirror.getBlockState(at(5, 1).above()).getCollisionShape(mirror, at(5, 1).above()).isEmpty()
                && mirror.getBlockState(at(5, 1).above()).canBeReplaced(), "caps never get in the way");

        ServerPlayer p = players.get();
        p.setPos(Vec3.atCenterOf(at(8, 14)));
        BlockPos dug = at(1, 1).above();
        AABB around = new AABB(dug).inflate(3);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
        int before = mirror.getEntitiesOfClass(ItemEntity.class, around).size();
        track(mirror);
        p.teleportTo(mirror, p.getX(), p.getY(), p.getZ(), java.util.Set.of(), 0, 0, true);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.gameMode.destroyBlock(dug);
        WorldLink.arrive(real, HERE, 0);
        check.accept(mirror.getBlockState(dug).isAir() && mirror.getEntitiesOfClass(ItemEntity.class, around).stream()
                .anyMatch(item -> item.getItem().is(Items.SNOWBALL)), "a shovel digs a cap into a snowball (before: " + before + ")");
        check.accept(real.getBlockState(dug).isAir() && real.getBlockState(dug.below()).is(Blocks.STONE_SLAB), "digging it never harms reality");

        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS, 3));
        p.gameMode.useItemOn(p, mirror, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(field.above()), Direction.UP, field.above(), false));
        WorldLink.arrive(real, HERE, 0);
        check.accept(mirror.getBlockState(field.above()).is(Blocks.WHEAT) && real.getBlockState(field.above()).is(Blocks.WHEAT),
                "seeds sow straight through the snow on farmland, in both worlds");

        mirror.destroyBlock(at(5, 1), false);
        check.accept(mirror.getBlockState(at(5, 1).above()).isAir(), "snow goes when what carried it does");
        mirror.setBlock(at(5, 1), Blocks.OAK_FENCE.defaultBlockState(), 2 | 16);
        for (int i = 0; i < 200 && !mirror.getBlockState(at(5, 1).above()).is(cap); i++)
            SnowCaps.precipitate(mirror, at(5, 1), mirror.getRandom());
        check.accept(mirror.getBlockState(at(5, 1).above()).is(cap), "falling snow settles on what is built later");
        mirror.setBlock(dug, cap.defaultBlockState(), 3);
        WorldLink.arrive(real, HERE, 0);
        check.accept(real.getBlockState(dug).isAir(), "snow caps never travel to reality");
        for (int i = 0; i < 200; i++) SnowCaps.precipitate(mirror, mushroom, mirror.getRandom());
        check.accept(mirror.getBlockState(mushroom).is(Blocks.RED_MUSHROOM), "settling snow never disturbs the block under it");

        var capped = mirror.getDataStorage().computeIfAbsent(MirrorWorld.ChunkSet.CAPPED);
        capped.remove(HERE.pack());
        MirrorWorld.onLoad(mirror, mirror.getChunk(HERE.x(), HERE.z()));
        check.accept(mirror.getBlockState(at(7, 1).above()).is(cap) && mirror.getBlockState(dug).is(cap),
                "reflections from older versions get their caps");
        real.setChunkForced(HERE.x(), HERE.z(), false);
        mirror.setChunkForced(HERE.x(), HERE.z(), false);
    }

    private static VoxelShape outline(ServerLevel level, BlockPos pos) { return level.getBlockState(pos).getShape(level, pos); }

    @SuppressWarnings("unchecked")
    private static void track(ServerLevel level) {
        try {
            var field = ServerLevel.class.getDeclaredField("entityManager");
            field.setAccessible(true);
            ((net.minecraft.world.level.entity.PersistentEntitySectionManager<net.minecraft.world.entity.Entity>)field.get(level))
                    .updateChunkStatus(HERE, net.minecraft.server.level.FullChunkStatus.ENTITY_TICKING);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
}
