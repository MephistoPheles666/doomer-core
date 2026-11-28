package hu.samuel.doomercore;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.ticks.SavedTick;
import java.util.*;
import java.util.function.Predicate;

/**
 * A world and its reflection are one place seen two ways.
 *
 * <p>At any spot only one side is lived in: the reflection while a smoker is there and nobody is nearby in
 * reality, reality otherwise. Only that side runs machines, fluids and random ticks, and every change it makes
 * is repeated on the other. What players do is repeated from either side. Winter dressing never travels back.
 *
 * <p>A change waits in saved data until its chunk is loaded. When too many are waiting for one reflection
 * chunk, that chunk is marked as outdated instead, and is rebuilt from reality when it loads.
 */
public final class WorldLink {
    private static final int APPLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
            | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS | Block.UPDATE_SKIP_ON_PLACE;
    /** Beyond this many waiting changes a reflection chunk is cheaper to rebuild than to patch. */
    private static final int PATCHABLE = 32;
    /** Chunks around a crossing whose containers, respectively pending ticks, are matched to the moment. */
    private static final int CONTENTS_RADIUS = 6, TICK_RADIUS = 3;
    private static int acting, muted;
    private static final Map<ServerLevel, LinkedHashMap<BlockPos, Change>> captured = new LinkedHashMap<>();
    private static final LinkedHashMap<GlobalPos, Boolean> touched = new LinkedHashMap<>();

    private record Change(BlockState before, BlockState placed, BlockState after, boolean byPlayer) {}

    public record Edit(BlockPos pos, BlockState before, BlockState state, Optional<CompoundTag> data, boolean contentsOnly) {
        static final Codec<Edit> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Edit::pos),
                BlockState.CODEC.fieldOf("before").forGetter(Edit::before),
                BlockState.CODEC.fieldOf("state").forGetter(Edit::state),
                CompoundTag.CODEC.optionalFieldOf("contents").forGetter(Edit::data),
                Codec.BOOL.fieldOf("contents_only").forGetter(Edit::contentsOnly)).apply(i, Edit::new));
    }

    /** Changes waiting for their chunk, saved with the world that will receive them. */
    public static final class Queue extends SavedData {
        private final Long2ObjectLinkedOpenHashMap<LinkedHashMap<BlockPos, Edit>> chunks = new Long2ObjectLinkedOpenHashMap<>();
        public static final Codec<Queue> CODEC = Edit.CODEC.listOf().xmap(list -> {
            Queue queue = new Queue(); list.forEach(queue::add); return queue;
        }, Queue::edits);
        public static final SavedDataType<Queue> TYPE = new SavedDataType<>(DoomerCore.id("linked_edits"), Queue::new, CODEC, null);

        public void add(Edit edit) {
            chunks.computeIfAbsent(ChunkPos.pack(edit.pos), k -> new LinkedHashMap<>()).merge(edit.pos, edit, (old, next) -> {
                if (next.contentsOnly && !old.state.is(next.state.getBlock())) return old;
                Optional<CompoundTag> data = next.data.isPresent() || !old.state.is(next.state.getBlock()) ? next.data : old.data;
                // "before" stays what the other side held before the first of the merged changes.
                return new Edit(next.pos, old.before, next.state, data, old.contentsOnly && next.contentsOnly);
            });
            setDirty();
        }
        int waiting(long chunk) { return chunks.containsKey(chunk) ? chunks.get(chunk).size() : 0; }
        public List<Edit> edits() { return chunks.values().stream().flatMap(map -> map.values().stream()).toList(); }
        long[] keys() { return chunks.keySet().toLongArray(); }
        Collection<Edit> peek(long chunk) {
            var edits = chunks.get(chunk);
            return edits == null ? List.of() : edits.values();
        }
        Collection<Edit> take(long chunk) {
            var edits = chunks.remove(chunk);
            if (edits == null) return List.of();
            setDirty();
            return edits.values();
        }
        void drop(BlockPos pos) {
            long chunk = ChunkPos.pack(pos);
            var edits = chunks.get(chunk);
            if (edits == null || edits.remove(pos) == null) return;
            if (edits.isEmpty()) chunks.remove(chunk);
            setDirty();
        }
    }

    private static Queue queue(ServerLevel level) { return level.getDataStorage().computeIfAbsent(Queue.TYPE); }

    public static ServerLevel partner(ServerLevel level) {
        var key = MirrorWorld.isShadow(level) ? MirrorWorld.originFor(level.dimension()) : MirrorWorld.shadowFor(level.dimension());
        return key == null ? null : level.getServer().getLevel(key);
    }

    /** How far around a player the world counts as lived in, in blocks. */
    public static int range(MinecraftServer server) {
        return Math.max(48, Math.min(160, (server.getPlayerList().getViewDistance() - 1) * 16));
    }

    /** Whether a player, other than {@code except}, is close enough to this spot of the level. */
    static boolean near(ServerLevel level, int x, int z, int margin, ServerPlayer except) {
        int range = range(level.getServer()) + margin;
        for (ServerPlayer player : level.players())
            if (player != except && !player.isSpectator() && Math.abs(player.getBlockX() - x) < range && Math.abs(player.getBlockZ() - z) < range)
                return true;
        return false;
    }

    /** Whether this side of the chunk is the one that runs; the other one only shows what happens there. */
    public static boolean live(ServerLevel level, ChunkPos chunk) {
        ServerLevel other = partner(level);
        if (other == null) return true;
        boolean shadow = MirrorWorld.isShadow(level);
        ServerLevel mirror = shadow ? level : other, real = shadow ? other : level;
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
        return shadow == (near(mirror, x, z, 0, null) && !near(real, x, z, 0, null));
    }

    /** Everything changed between these calls is the player's doing. Calls may nest. */
    public static void beginAction() { if (acting == 0) publish(); acting++; }
    public static void endAction() { if (acting > 0 && --acting == 0) publish(); }
    /** Copying and applying must never be recorded as new changes. */
    static void mute() { muted++; }
    static void unmute() { muted--; }

    private static ServerLevel listening(Level level) {
        return muted == 0 && level instanceof ServerLevel server && server.getServer().isSameThread() ? server : null;
    }

    public static void blockChanged(Level level, BlockPos pos, BlockState before, BlockState after) {
        ServerLevel server = listening(level);
        if (server == null || partner(server) == null) return;
        var positions = captured.computeIfAbsent(server, k -> new LinkedHashMap<>());
        Change old = positions.get(pos);
        if (old == null) positions.put(pos.immutable(), new Change(before, after, after, acting > 0));
        else positions.put(pos.immutable(), new Change(old.before, old.placed, after, old.byPlayer || acting > 0));
    }

    public static void contentsChanged(Level level, BlockPos pos) {
        ServerLevel server = listening(level);
        if (server != null && partner(server) != null)
            touched.merge(GlobalPos.of(server.dimension(), pos.immutable()), acting > 0, Boolean::logicalOr);
    }

    private static void publish() {
        if (captured.isEmpty()) return;
        var changes = new LinkedHashMap<>(captured);
        captured.clear();
        changes.forEach((from, positions) -> {
            ServerLevel to = partner(from);
            boolean fromShadow = MirrorWorld.isShadow(from);
            positions.forEach((pos, change) -> {
                ChunkPos chunk = ChunkPos.containing(pos);
                if (!exists(to, pos) || !change.byPlayer && !live(from, chunk)) return;
                // This side has moved on: anything still waiting to arrive here is out of date.
                queue(from).drop(pos);
                LevelChunk loaded = from.getChunkSource().getChunkNow(chunk.x(), chunk.z());
                BlockState now = loaded == null ? change.after : loaded.getBlockState(pos);
                if (fromShadow && thaw(from, to, pos, change.before, now)) return;
                BlockState state = fromShadow ? withoutWinter(change, now) : now;
                if (state == null || beyondPatching(to, pos)) return;
                BlockEntity entity = loaded != null && state.hasBlockEntity() ? loaded.getBlockEntity(pos) : null;
                if (change.before == state && entity == null) return;
                offer(to, new Edit(pos, change.before, state, Optional.ofNullable(entity)
                        .map(e -> e.saveWithFullMetadata(from.registryAccess())), false));
            });
        });
    }

    /**
     * Ice broken over real water was only the winter on top of it: the water shows through, exactly as it
     * is in reality, and reality itself does not change.
     */
    private static boolean thaw(ServerLevel shadow, ServerLevel real, BlockPos pos, BlockState before, BlockState now) {
        if (!before.is(Blocks.ICE) || !now.isAir() && !now.is(Blocks.WATER) || !real.isLoaded(pos)) return false;
        BlockState under = real.getBlockState(pos);
        if (!under.is(Blocks.WATER)) return false;
        mute();
        try { shadow.setBlock(pos, under, APPLY); }
        finally { unmute(); }
        return true;
    }

    /** What a change in the reflection means in reality, or null when it is only weather. */
    private static BlockState withoutWinter(Change change, BlockState now) {
        BlockState before = change.before;
        // The cold may freeze a fluid the player has just poured: reality gets the fluid.
        if (!change.placed.getFluidState().isEmpty() && MirrorWorld.isWinterForm(now, change.placed)) now = change.placed;
        if (MirrorWorld.isWinterForm(now, before)) return null;
        if (MirrorWorld.isDressing(now))
            return MirrorWorld.isDressing(before) || before.isAir() ? null : Blocks.AIR.defaultBlockState();
        if (now.hasProperty(BlockStateProperties.SNOWY)) {
            if (before.hasProperty(BlockStateProperties.SNOWY)
                    && before.setValue(BlockStateProperties.SNOWY, false) == now.setValue(BlockStateProperties.SNOWY, false)) return null;
            return now.setValue(BlockStateProperties.SNOWY, false);
        }
        return now;
    }

    private static void offer(ServerLevel to, Edit edit) {
        if (!beyondPatching(to, edit.pos)) queue(to).add(edit);
    }
    /** True when the change need not be kept, because its reflection chunk is going to be rebuilt anyway. */
    private static boolean beyondPatching(ServerLevel to, BlockPos pos) {
        ChunkPos chunk = ChunkPos.containing(pos);
        if (!MirrorWorld.isShadow(to) || MirrorWorld.isLoaded(to, chunk)) return false;
        if (MirrorWorld.isOutdated(to, chunk)) return true;
        if (queue(to).waiting(chunk.pack()) < PATCHABLE) return false;
        MirrorWorld.outdate(to, chunk);
        queue(to).take(chunk.pack());
        return true;
    }

    /** A reflection chunk that does not exist yet will copy the finished result later. */
    private static boolean exists(ServerLevel level, BlockPos pos) {
        return !MirrorWorld.isShadow(level) || MirrorWorld.hasSnapshot(level, ChunkPos.containing(pos));
    }

    private static void flushContents(MinecraftServer server) {
        if (touched.isEmpty()) return;
        var pending = new LinkedHashMap<>(touched);
        touched.clear();
        pending.forEach((where, byPlayer) -> {
            ServerLevel from = server.getLevel(where.dimension());
            if (from == null || !from.isLoaded(where.pos())) return;
            ServerLevel to = partner(from);
            // Burning furnaces report every tick: skip the serialisation when there is nothing to update.
            if (!exists(to, where.pos()) || !byPlayer && !live(from, ChunkPos.containing(where.pos()))
                    || beyondPatching(to, where.pos())) return;
            BlockEntity entity = from.getBlockEntity(where.pos());
            if (entity != null) offer(to, contents(from, entity));
        });
    }

    private static Edit contents(ServerLevel from, BlockEntity entity) {
        BlockState state = entity.getBlockState();
        return new Edit(entity.getBlockPos(), state, state, Optional.of(entity.saveWithFullMetadata(from.registryAccess())), true);
    }

    /** Sends everything recorded so far on its way. */
    static void flush(MinecraftServer server) {
        publish();
        flushContents(server);
    }

    static void tick(MinecraftServer server) {
        // An exception inside an action must not leave recording switched on.
        acting = 0;
        flush(server);
        for (ServerLevel level : server.getAllLevels()) if (partner(level) != null) catchUp(level);
    }

    /** Applies what is waiting for chunks that are loaded. */
    private static void catchUp(ServerLevel level) {
        Queue queue = queue(level);
        for (long chunk : queue.keys())
            if (level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) != null)
                apply(level, queue.take(chunk));
    }

    /** Loads and updates waiting chunks around a place the player is about to arrive at. */
    public static void arrive(ServerLevel level, ChunkPos centre, int radius) { arrive(level, centre, radius, edits -> true); }

    private static void arrive(ServerLevel level, ChunkPos centre, int radius, Predicate<Collection<Edit>> wanted) {
        if (partner(level) == null) return;
        flush(level.getServer());
        Queue queue = queue(level);
        for (long chunk : queue.keys()) {
            int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
            if (Math.abs(x - centre.x()) > radius || Math.abs(z - centre.z()) > radius || !wanted.test(queue.peek(chunk))) continue;
            level.getChunk(x, z);
            apply(level, queue.take(chunk));
        }
    }

    /**
     * The moment of crossing: what the containers and machines around the smoker hold, and what is about to
     * happen there (flowing fluids, redstone delays, pressed buttons), is handed to the side they are going to.
     */
    static void handOver(ServerPlayer crosser, ServerLevel from, ServerLevel to, ChunkPos centre) {
        flush(from.getServer());
        catchUp(from);
        for (int dx = -CONTENTS_RADIUS; dx <= CONTENTS_RADIUS; dx++)
            for (int dz = -CONTENTS_RADIUS; dz <= CONTENTS_RADIUS; dz++) {
                LevelChunk chunk = from.getChunkSource().getChunkNow(centre.x() + dx, centre.z() + dz);
                if (chunk == null) continue;
                // Only what the smoker was living in knows better than the other side. Further out, or where somebody
                // else already is over there, the two are being kept alike all along.
                int x = chunk.getPos().getMiddleBlockX(), z = chunk.getPos().getMiddleBlockZ(), range = range(from.getServer());
                if (Math.abs(crosser.getBlockX() - x) >= range || Math.abs(crosser.getBlockZ() - z) >= range
                        || near(to, x, z, 0, crosser)) continue;
                if (MirrorWorld.isShadow(to) && !MirrorWorld.hasSnapshot(to, chunk.getPos())) continue;
                for (BlockEntity entity : List.copyOf(chunk.getBlockEntities().values())) offer(to, contents(from, entity));
                if (Math.abs(dx) > TICK_RADIUS || Math.abs(dz) > TICK_RADIUS) continue;
                ChunkAccess.PackedTicks ticks = chunk.getTicksForSerialization(from.getGameTime());
                if (ticks.blocks().isEmpty() && ticks.fluids().isEmpty()) continue;
                to.getChunk(chunk.getPos().x(), chunk.getPos().z());
                for (SavedTick<Block> tick : ticks.blocks())
                    if (!to.getBlockTicks().hasScheduledTick(tick.pos(), tick.type()))
                        to.scheduleTick(tick.pos(), tick.type(), Math.max(1, tick.delay()), tick.priority());
                for (var tick : ticks.fluids())
                    if (!to.getFluidTicks().hasScheduledTick(tick.pos(), tick.type()))
                        to.scheduleTick(tick.pos(), tick.type(), Math.max(1, tick.delay()), tick.priority());
            }
    }

    /** Before a Nether portal looks for its exit, the other end must know every linked portal. */
    public static void beforeNetherTravel(ServerLevel from, Entity entity) {
        boolean shadow = MirrorWorld.isShadow(from);
        boolean toNether = !from.dimension().equals(shadow ? MirrorWorld.NETHER : Level.NETHER);
        var key = toNether ? Level.NETHER : Level.OVERWORLD;
        ServerLevel target = from.getServer().getLevel(shadow ? MirrorWorld.shadowFor(key) : key);
        if (target == null) return;
        double scale = DimensionType.getTeleportationScale(from.dimensionType(), target.dimensionType());
        WorldBorder border = target.getWorldBorder();
        BlockPos approximate = border.clampToBounds(entity.getX() * scale, entity.getY(), entity.getZ() * scale);
        // Only chunks whose portals changed need loading from afar.
        arrive(target, ChunkPos.containing(approximate), 9, edits -> edits.stream().anyMatch(
                edit -> edit.state.is(Blocks.NETHER_PORTAL) || edit.before.is(Blocks.NETHER_PORTAL)));
        if (!shadow) return;
        // A portal that exists only in the real world so far must be mirrored, or a second one gets built.
        ServerLevel real = partner(target);
        real.getPortalForcer().findClosestPortalPosition(approximate, toNether, real.getWorldBorder()).ifPresent(portal -> {
            ChunkPos at = ChunkPos.containing(portal);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) target.getChunk(at.x() + x, at.z() + z);
            arrive(target, at, 1);
        });
    }

    /** Where to look up points of interest for a command: reality's records, brought up to date first. */
    public static PoiManager pointsOfInterest(ServerLevel level, BlockPos around, int range) {
        if (!MirrorWorld.isShadow(level)) return level.getPoiManager();
        ServerLevel real = partner(level);
        arrive(real, ChunkPos.containing(around), (range >> 4) + 1, edits -> edits.stream().anyMatch(
                edit -> PoiTypes.forState(edit.state).isPresent() || PoiTypes.forState(edit.before).isPresent()));
        return real.getPoiManager();
    }

    /** Lays the changes still waiting for reality over a reflection chunk that is being rebuilt from it. */
    static void overlay(ServerLevel origin, ServerLevel shadow, LevelChunk target) {
        for (Edit edit : queue(origin).peek(target.getPos().pack())) {
            BlockState current = target.getBlockState(edit.pos);
            if (edit.contentsOnly) {
                if (!current.is(edit.state.getBlock())) continue;
            } else if (!shovelled(edit, current)) {
                if (current.hasBlockEntity() && !current.is(edit.state.getBlock())) target.removeBlockEntity(edit.pos);
                target.setBlockState(edit.pos, edit.state, 0);
            }
            if (edit.data.isEmpty()) continue;
            BlockEntity entity = BlockEntity.loadStatic(edit.pos, target.getBlockState(edit.pos), edit.data.get(), shadow.registryAccess());
            if (entity != null) {
                target.removeBlockEntity(edit.pos);
                target.addAndRegisterBlockEntity(entity);
            }
        }
    }

    /** A rebuilt reflection chunk already holds everything that was waiting for it. */
    static void forget(ServerLevel shadow, long chunk) { queue(shadow).take(chunk); }

    /** Cleared snow or winter ice was only weather, unless the receiving side really had it there. */
    private static boolean shovelled(Edit edit, BlockState current) {
        if (edit.state.isAir() && MirrorWorld.isDressing(edit.before)) return !current.is(edit.before.getBlock());
        return (edit.state.isAir() || edit.state.is(Blocks.WATER)) && MirrorWorld.isWinterForm(edit.before, current);
    }

    private static void apply(ServerLevel level, Collection<Edit> edits) {
        mute();
        try {
            List<BlockPos> changed = new ArrayList<>();
            List<Edit> contents = new ArrayList<>();
            for (Edit edit : edits) {
                BlockState current = level.getBlockState(edit.pos);
                if (edit.contentsOnly) {
                    if (!current.is(edit.state.getBlock())) continue;
                } else if (shovelled(edit, current)) {
                    continue;
                } else {
                    BlockState next = MirrorWorld.isShadow(level) ? MirrorWorld.wintry(level, edit.pos, edit.state) : edit.state;
                    if (current != next) {
                        level.setBlock(edit.pos, next, APPLY);
                        changed.add(edit.pos);
                    }
                }
                if (edit.data.isPresent()) contents.add(edit);
            }
            for (BlockPos pos : changed) { dress(level, pos); dress(level, pos.below()); }
            for (Edit edit : contents) load(level, edit);
            // Only now, with every block in place, let neighbours and physics react. The side that is merely
            // watching must not work out consequences of its own; it only remembers where liquids have to
            // look again once it is the one that runs.
            for (BlockPos pos : changed)
                if (live(level, ChunkPos.containing(pos))) settle(level, pos);
                else flowAround(level, pos);
        } finally { unmute(); }
    }

    /** Grass under snow turns white, and snow whose support has gone disappears with it. */
    private static void dress(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockPos above = pos.above();
        BlockState cover = level.getBlockState(above);
        if (MirrorWorld.isShadow(level) && MirrorWorld.isDressing(cover) && !cover.canSurvive(level, above)) {
            level.setBlock(above, Blocks.AIR.defaultBlockState(), APPLY);
            cover = level.getBlockState(above);
        }
        if (state.hasProperty(BlockStateProperties.SNOWY)) {
            boolean snowy = cover.is(BlockTags.SNOW);
            if (state.getValue(BlockStateProperties.SNOWY) != snowy)
                level.setBlock(pos, state.setValue(BlockStateProperties.SNOWY, snowy), APPLY);
        }
    }

    private static void load(ServerLevel level, Edit edit) {
        BlockEntity entity = level.getBlockEntity(edit.pos);
        if (entity == null || !entity.getBlockState().is(edit.state.getBlock())) return;
        // Machines report their contents often; only real differences are worth sending to clients.
        if (entity.saveWithFullMetadata(level.registryAccess()).equals(edit.data.orElseThrow())) return;
        entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), edit.data.orElseThrow()));
        entity.setChanged();
        BlockState state = entity.getBlockState();
        level.sendBlockUpdated(edit.pos, state, state, Block.UPDATE_CLIENTS);
    }

    private static void settle(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        // Unsupported snow, torches and plants disappear without dropping a second copy of anything.
        state.updateNeighbourShapes(level, pos, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
        level.updateNeighborsAt(pos, state.getBlock());
        for (BlockPos at : new BlockPos[]{pos, pos.above()}) {
            Block block = level.getBlockState(at).getBlock();
            if (block instanceof FallingBlock) level.scheduleTick(at, block, 2);
        }
        // A button pressed from the other side has to come out again.
        if (state.getBlock() instanceof ButtonBlock button && state.getValue(BlockStateProperties.POWERED)
                && !level.getBlockTicks().hasScheduledTick(pos, button)) level.scheduleTick(pos, button, 20);
        flowAround(level, pos);
    }

    private static void flowAround(ServerLevel level, BlockPos pos) {
        flow(level, pos);
        for (Direction side : Direction.values()) flow(level, pos.relative(side));
    }

    private static void flow(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return;
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.isEmpty()) level.scheduleTick(pos, fluid.getType(), fluid.getType().getTickDelay(level));
    }
}
