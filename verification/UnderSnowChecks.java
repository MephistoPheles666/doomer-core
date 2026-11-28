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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** The snow that plants and fences stand in is dug on its own, and stays when they are broken. */
final class UnderSnowChecks {
    private static final ChunkPos HERE = new ChunkPos(48, -48);

    private static BlockPos at(int x, int z) { return new BlockPos(HERE.getMinBlockX() + x, 100, HERE.getMinBlockZ() + z); }

    static void run(MinecraftServer server, Supplier<ServerPlayer> players, BiConsumer<Boolean, String> check) {
        ServerLevel real = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        real.setChunkForced(HERE.x(), HERE.z(), true);
        real.getChunk(HERE.x(), HERE.z());
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = 100; y <= 106; y++) real.setBlock(at(x, z).atY(y), Blocks.AIR.defaultBlockState(), 2 | 16);
            real.setBlock(at(x, z).atY(99), Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);
        }
        BlockPos grass = at(2, 2), other = at(5, 2), fence = at(8, 2), tall = at(11, 2), crop = at(2, 6), byHand = at(5, 6);
        for (BlockPos pos : new BlockPos[] {grass, other, byHand}) real.setBlock(pos, Blocks.SHORT_GRASS.defaultBlockState(), 2 | 16);
        real.setBlock(fence, Blocks.OAK_FENCE.defaultBlockState(), 2 | 16);
        real.setBlock(tall, Blocks.TALL_GRASS.defaultBlockState(), 2 | 16);
        real.setBlock(tall.above(), Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), 2 | 16);
        real.setBlock(crop.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7), 2 | 16);
        real.setBlock(crop, Blocks.WHEAT.defaultBlockState(), 2 | 16);
        mirror.getChunk(HERE.x(), HERE.z());
        mirror.setChunkForced(HERE.x(), HERE.z(), true);

        ServerPlayer p = players.get();
        p.setPos(Vec3.atCenterOf(at(8, 12)));
        p.teleportTo(mirror, p.getX(), p.getY(), p.getZ(), java.util.Set.of(), 0, 0, true);
        p.setGameMode(GameType.SURVIVAL);
        track(mirror);

        check.accept(UnderSnow.lies(mirror, mirror, grass) && !UnderSnow.lies(real, real, grass),
                "grass stands in snow in the reflection, and not in reality");
        CollisionContext aiming = CollisionContext.of(p);
        check.accept(mirror.getBlockState(grass).getShape(mirror, grass, aiming).min(Direction.Axis.X) == 0
                && mirror.getBlockState(grass).getShape(mirror, grass).min(Direction.Axis.X) > 0
                && mirror.getBlockState(grass).getCollisionShape(mirror, grass).isEmpty(),
                "a player can aim at that snow; nothing else notices it");
        Vec3 base = Vec3.atLowerCornerOf(grass);
        check.accept(UnderSnow.aims(mirror, new BlockHitResult(base.add(.05, .125, .5), Direction.UP, grass, false))
                && !UnderSnow.aims(mirror, new BlockHitResult(base.add(.5, .5, .8), Direction.SOUTH, grass, false)),
                "low hits are on the snow, higher ones on the plant");

        float whole = mirror.getBlockState(fence).getDestroyProgress(p, mirror, fence);
        DoomerCore.session(p).aimedSnow = fence;
        check.accept(mirror.getBlockState(fence).getDestroyProgress(p, mirror, fence)
                == Blocks.SNOW.defaultBlockState().getDestroyProgress(p, mirror, fence) && whole < mirror.getBlockState(fence).getDestroyProgress(p, mirror, fence),
                "digging the snow round a fence takes as long as digging snow, not wood");
        int snowballs = dig(mirror, p, fence, Items.IRON_SHOVEL);
        check.accept(snowballs == 1 && mirror.getBlockState(fence).is(Blocks.OAK_FENCE) && UnderSnow.dug(mirror, fence)
                && !UnderSnow.lies(mirror, mirror, fence), "a shovel takes the snow round a fence and leaves the fence: " + snowballs);

        DoomerCore.session(p).aimedSnow = grass;
        snowballs = dig(mirror, p, grass, Items.IRON_SHOVEL);
        WorldLink.arrive(real, HERE, 0);
        check.accept(snowballs == 1 && mirror.getBlockState(grass).is(Blocks.SHORT_GRASS) && real.getBlockState(grass).is(Blocks.SHORT_GRASS)
                && real.getBlockState(grass.below()).is(Blocks.GRASS_BLOCK), "the snow under grass is dug alone, and reality is untouched");
        for (var tool : new net.minecraft.world.item.Item[] {Items.AIR, Items.IRON_PICKAXE, Items.IRON_SWORD, Items.IRON_AXE, Items.STICK}) {
            UnderSnow.mark(mirror, byHand, false);
            DoomerCore.session(p).aimedSnow = byHand;
            int got = dig(mirror, p, byHand, tool);
            check.accept(got == 1 && UnderSnow.dug(mirror, byHand) && mirror.getBlockState(byHand).is(Blocks.SHORT_GRASS),
                    "with " + (tool == Items.AIR ? "a bare hand" : tool.toString()) + " the snow gives a snowball and the grass stays: " + got);
        }
        check.accept(dig(mirror, p, byHand, Items.IRON_SHOVEL) == 0 && mirror.getBlockState(byHand).is(Blocks.SHORT_GRASS),
                "digging on at the same snow never reaches the grass");
        UnderSnow.mark(mirror, byHand, false);
        p.setGameMode(GameType.CREATIVE);
        check.accept(dig(mirror, p, byHand, Items.AIR) == 0 && UnderSnow.dug(mirror, byHand), "in creative nothing drops");
        p.setGameMode(GameType.SURVIVAL);

        DoomerCore.session(p).aimedSnow = null;
        dig(mirror, p, grass, Items.AIR);
        WorldLink.arrive(real, HERE, 0);
        check.accept(mirror.getBlockState(grass).isAir() && !UnderSnow.dug(mirror, grass) && real.getBlockState(grass).isAir(),
                "grass whose snow is gone leaves bare ground");
        dig(mirror, p, other, Items.AIR);
        WorldLink.arrive(real, HERE, 0);
        check.accept(mirror.getBlockState(other).is(Blocks.SNOW) && real.getBlockState(other).isAir(),
                "breaking grass leaves its snow behind, in the reflection only");
        dig(mirror, p, tall.above(), Items.AIR);
        WorldLink.arrive(real, HERE, 0);
        check.accept(mirror.getBlockState(tall).is(Blocks.SNOW) && real.getBlockState(tall).isAir() && real.getBlockState(tall.above()).isAir(),
                "so does breaking the top of tall grass");
        dig(mirror, p, crop, Items.AIR);
        check.accept(mirror.getBlockState(crop).is(DoomerCore.SNOW_CAP), "a harvested field keeps its snow");

        for (int i = 0; i < 300 && UnderSnow.dug(mirror, byHand); i++) UnderSnow.precipitate(mirror, byHand, mirror.getRandom());
        check.accept(!UnderSnow.dug(mirror, byHand) && UnderSnow.lies(mirror, mirror, byHand), "falling snow fills a dug spot again");

        real.setChunkForced(HERE.x(), HERE.z(), false);
        mirror.setChunkForced(HERE.x(), HERE.z(), false);
    }

    /** Breaks at {@code pos} with the tool and counts the snowballs that fall out. */
    private static int dig(ServerLevel level, ServerPlayer p, BlockPos pos, net.minecraft.world.item.Item tool) {
        AABB around = new AABB(pos).inflate(1.2);
        level.getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
        p.gameMode.destroyBlock(pos);
        return level.getEntitiesOfClass(ItemEntity.class, around).stream().filter(item -> !item.isRemoved() && item.getItem().is(Items.SNOWBALL))
                .mapToInt(item -> item.getItem().getCount()).sum();
    }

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
