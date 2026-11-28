package hu.samuel.doomercore;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.ArrayList;
import java.util.List;

/**
 * The snow layer a plant or a fence stands in. Java Edition cannot put both into one cell, so no snow block is
 * there: the layer lies wherever snow surrounds them, until somebody digs it away. It is drawn, aimed at and
 * dug like a layer of its own, and it stays behind when what stood in it is broken.
 */
public final class UnderSnow {
    /** Cells of a reflection chunk where that layer has been dug away. */
    public static final AttachmentType<List<Long>> DUG = AttachmentRegistry.create(DoomerCore.id("dug_snow"),
            builder -> builder.persistent(Codec.LONG.listOf())
                    .syncWith(ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list()), AttachmentSyncPredicate.all()));
    private static final VoxelShape LAYER = Block.box(0, 0, 0, 16, 2, 16), LOW_LAYER = Block.box(0, 0, 0, 16, 1, 16);
    /** The cell whose snow the local player is digging; the server keeps each player's in the session. */
    public static volatile BlockPos localAim;

    static void register() {}

    /** Farmland and paths, which lie a sixteenth lower than other ground. */
    public static boolean isLowGround(BlockState state) {
        return state.getBlock() instanceof FarmlandBlock || state.getBlock() instanceof PathBlock;
    }

    public static boolean isPlant(BlockState state) {
        Block block = state.getBlock();
        if (!state.getFluidState().isEmpty()) return false;
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) return false;
        if (block instanceof CropBlock || block instanceof StemBlock || block instanceof AttachedStemBlock
                || block instanceof LilyPadBlock) return false;
        return block instanceof VegetationBlock || block instanceof SugarCaneBlock || block instanceof BambooStalkBlock
                || block instanceof CactusBlock || block instanceof FlowerPotBlock || CanopySnow.veils(state);
    }

    /**
     * Whether something in this cell leaves a gap that snow should fill: plants, fences, walls and gates, and
     * crops on farmland.
     */
    public static boolean standsInSnow(BlockState above, BlockState ground) {
        if (isPlant(above)) return true;
        Block block = above.getBlock();
        if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof FenceGateBlock) return true;
        return ground.getBlock() instanceof FarmlandBlock && above.getFluidState().isEmpty()
                && (block instanceof CropBlock || block instanceof StemBlock || block instanceof AttachedStemBlock);
    }

    /** True when snow lies close by on the same height, so indoor and cave plants stay bare. */
    public static boolean covered(BlockGetter view, BlockPos pos) {
        BlockPos below = pos.below();
        BlockState ground = view.getBlockState(below);
        if (!isLowGround(ground) && !CanopySnow.supports(view, below, ground)) return false;
        // Walk outwards through the thicket or field (a vine curtain can be several blocks deep) until snow shows.
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        java.util.HashSet<BlockPos> seen = new java.util.HashSet<>();
        BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
        queue.add(pos.immutable());
        seen.add(pos.immutable());
        while (!queue.isEmpty()) {
            BlockPos from = queue.poll();
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue;
                for (int y = -1; y <= 1; y++) {
                    BlockState snow = view.getBlockState(near.setWithOffset(from, x, y, z));
                    // One step up, only a snow layer is ground: a cap there sits on top of something standing here.
                    if (y == 1 ? snow.is(Blocks.SNOW) : MirrorWorld.isDressing(snow)) return true;
                }
                BlockPos next = from.offset(x, 0, z);
                if (Math.abs(next.getX() - pos.getX()) <= 6 && Math.abs(next.getZ() - pos.getZ()) <= 6 && seen.size() < 90
                        && seen.add(next) && standsInSnow(view.getBlockState(next), view.getBlockState(next.below()))) queue.add(next);
            }
        }
        return false;
    }

    private static LevelChunk loaded(Level level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }

    public static boolean dug(Level level, BlockPos pos) {
        LevelChunk chunk = loaded(level, pos);
        if (chunk == null) return false;
        List<Long> cells = chunk.getAttached(DUG);
        return cells != null && cells.contains(pos.asLong());
    }

    /** Whether the layer lies in this cell. {@code view} is what to read blocks from. */
    public static boolean lies(Level level, BlockGetter view, BlockPos pos) {
        return MirrorWorld.isShadow(level) && standsInSnow(view.getBlockState(pos), view.getBlockState(pos.below()))
                && !dug(level, pos) && covered(view, pos);
    }

    /** The part of the cell that is snow. Farmland and paths lie lower, so less of the layer shows over them. */
    public static VoxelShape layer(BlockGetter view, BlockPos pos) {
        return isLowGround(view.getBlockState(pos.below())) ? LOW_LAYER : LAYER;
    }

    /** Whether this hit on a block landed on the snow it stands in. */
    public static boolean aims(Level level, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        return hit.getType() == HitResult.Type.BLOCK && lies(level, level, pos)
                && hit.getLocation().y - pos.getY() <= layer(level, pos).max(Direction.Axis.Y) + 1.0E-4;
    }

    /** Whether the player is digging the snow of this cell rather than what stands in it. */
    public static boolean aimedAt(Player player, BlockPos pos) {
        BlockPos aim = player instanceof ServerPlayer server ? DoomerCore.session(server).aimedSnow
                : player.isLocalPlayer() ? localAim : null;
        return pos.equals(aim);
    }

    /** Digs the layer away and leaves what stands in it alone. Reality has no such snow, so nothing travels. */
    public static boolean dig(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        if (Intoxication.downed(player) || player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())) return false;
        BlockState snow = Blocks.SNOW.defaultBlockState();
        level.levelEvent(player, 2001, pos, Block.getId(snow));
        mark(level, pos, true);
        if (!player.preventsBlockDrops()) {
            player.getMainHandItem().mineBlock(level, snow, pos, player);
            player.awardStat(Stats.BLOCK_MINED.get(snow.getBlock()));
            player.causeFoodExhaustion(.005F);
            // Unlike a layer lying free, this one gives its snowball to a bare hand and to any tool.
            Block.popResource(level, pos, new ItemStack(Items.SNOWBALL));
        }
        return true;
    }

    /** Remembers on either side whether the layer of a cell is gone. */
    public static void mark(Level level, BlockPos pos, boolean gone) {
        LevelChunk chunk = loaded(level, pos);
        if (chunk == null) return;
        List<Long> cells = chunk.getAttachedOrElse(DUG, List.of());
        if (cells.contains(pos.asLong()) == gone) return;
        List<Long> next = new ArrayList<>(cells);
        if (gone) next.add(pos.asLong());
        else next.remove(Long.valueOf(pos.asLong()));
        if (next.isEmpty()) chunk.removeAttached(DUG);
        else chunk.setAttached(DUG, List.copyOf(next));
        if (level instanceof ServerLevel server)
            for (ServerPlayer viewer : PlayerLookup.tracking(server, pos)) ServerPlayNetworking.send(viewer, new Packets.Redraw(pos));
    }

    /** Where the layer would be that belongs to what is broken at {@code pos}: under both halves of a tall plant. */
    public static BlockPos foot(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
    }

    /** What stood in the snow is gone: the layer stays behind as snow of its own. */
    public static void leaveBehind(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).isAir()) return;
        // As with falling snow, settling must not disturb what it lies on or beside.
        int quietly = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        if (Blocks.SNOW.defaultBlockState().canSurvive(level, pos)) level.setBlock(pos, Blocks.SNOW.defaultBlockState(), quietly);
        else if (SnowCaps.fits(level.getBlockState(pos.below()))) level.setBlock(pos, DoomerCore.SNOW_CAP.defaultBlockState(), quietly);
    }

    /** Falling snow slowly fills the holes that were dug. */
    public static void precipitate(ServerLevel level, BlockPos column, RandomSource random) {
        if (random.nextInt(3) != 0) return;
        LevelChunk chunk = loaded(level, column);
        List<Long> cells = chunk == null ? null : chunk.getAttached(DUG);
        if (cells == null) return;
        for (long cell : cells) {
            BlockPos pos = BlockPos.of(cell);
            if (pos.getX() == column.getX() && pos.getZ() == column.getZ() && level.getBrightness(LightLayer.BLOCK, pos) < 10) {
                mark(level, pos, false);
                return;
            }
        }
    }
}
