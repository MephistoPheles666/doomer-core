package hu.samuel.doomercore;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.*;
import net.minecraft.world.phys.*;
import java.util.*;

public final class MirrorWorld {
    public static ResourceKey<Level> key(String name) { return ResourceKey.create(Registries.DIMENSION, DoomerCore.id(name)); }
    public static final ResourceKey<Level> OVERWORLD = key("overworld");
    public static final ResourceKey<Level> NETHER = key("nether");
    public static final ResourceKey<Level> END = key("end");
    public static boolean isShadow(Level level) { return originFor(level.dimension()) != null; }
    public static ResourceKey<Level> shadowFor(ResourceKey<Level> key) {
        if (key.equals(Level.OVERWORLD)) return OVERWORLD;
        if (key.equals(Level.NETHER)) return NETHER;
        if (key.equals(Level.END)) return END;
        return null;
    }
    public static ResourceKey<Level> originFor(ResourceKey<Level> key) {
        if (key.equals(OVERWORLD)) return Level.OVERWORLD;
        if (key.equals(NETHER)) return Level.NETHER;
        if (key.equals(END)) return Level.END;
        return null;
    }

    /** A saved set of chunk positions of one reflection. */
    public static final class ChunkSet extends SavedData {
        final LongOpenHashSet chunks = new LongOpenHashSet();
        private static SavedDataType<ChunkSet> type(String name) {
            return new SavedDataType<>(DoomerCore.id(name), ChunkSet::new, Codec.LONG.listOf().xmap(list -> {
                ChunkSet s = new ChunkSet(); for (long v : list) s.chunks.add(v); return s;
            }, s -> Arrays.stream(s.chunks.toLongArray()).boxed().toList()), null);
        }
        /** Chunks that exist in the reflection. */
        public static final SavedDataType<ChunkSet> SNAPSHOTS = type("mirrored_chunks");
        /** Chunks built block for block from reality, unlike the altered copies of older versions. */
        public static final SavedDataType<ChunkSet> FAITHFUL = type("faithful_chunks_v1");
        /** Chunks whose reality changed while they were not loaded. */
        public static final SavedDataType<ChunkSet> OUTDATED = type("outdated_chunks");
        /** Chunks whose liquids have been frozen over. */
        public static final SavedDataType<ChunkSet> ICED = type("iced_chunks_v1");
        /** Chunks with snow caps on fences, slabs, plants and the like. */
        public static final SavedDataType<ChunkSet> CAPPED = type("capped_chunks_v1");
        public void add(long chunk) { if (chunks.add(chunk)) setDirty(); }
        public void remove(long chunk) { if (chunks.remove(chunk)) setDirty(); }
    }

    private static ChunkSet set(ServerLevel level, SavedDataType<ChunkSet> type) { return level.getDataStorage().computeIfAbsent(type); }

    public static boolean hasSnapshot(ServerLevel shadow, ChunkPos pos) {
        return set(shadow, ChunkSet.SNAPSHOTS).chunks.contains(pos.pack());
    }

    static void outdate(ServerLevel shadow, ChunkPos pos) { set(shadow, ChunkSet.OUTDATED).add(pos.pack()); }
    static boolean isOutdated(ServerLevel shadow, ChunkPos pos) { return set(shadow, ChunkSet.OUTDATED).chunks.contains(pos.pack()); }

    /** Kept here because the chunk source only admits to a new chunk some time after its load event. */
    private static final Map<ServerLevel, LongOpenHashSet> LOADED = new WeakHashMap<>();

    static boolean isLoaded(ServerLevel shadow, ChunkPos pos) {
        var chunks = LOADED.get(shadow);
        return chunks != null && chunks.contains(pos.pack());
    }

    public static void onUnload(ServerLevel level, LevelChunk chunk) {
        var chunks = LOADED.get(level);
        if (chunks != null) chunks.remove(chunk.getPos().pack());
    }

    /** A reflection chunk is built from reality when it first loads, and again whenever it is out of date. */
    public static void onLoad(ServerLevel shadow, LevelChunk target) {
        ResourceKey<Level> originKey = originFor(shadow.dimension());
        if (originKey == null) return;
        ChunkSet snapshots = set(shadow, ChunkSet.SNAPSHOTS), faithful = set(shadow, ChunkSet.FAITHFUL),
                outdated = set(shadow, ChunkSet.OUTDATED), iced = set(shadow, ChunkSet.ICED),
                capped = set(shadow, ChunkSet.CAPPED);
        long packed = target.getPos().pack();
        LOADED.computeIfAbsent(shadow, k -> new LongOpenHashSet()).add(packed);
        boolean known = snapshots.chunks.contains(packed), exact = faithful.chunks.contains(packed);
        if (known && exact && iced.chunks.contains(packed) && capped.chunks.contains(packed)
                && !outdated.chunks.contains(packed)) return;
        ServerLevel origin = shadow.getServer().getLevel(originKey);
        if (origin == null) return;
        // Neighbouring reflection chunks load right after: keeping the real ones for a while saves reading them again.
        origin.getChunkSource().addTicketWithRadius(TicketType.PORTAL, target.getPos(), 1);
        LevelChunk source = origin.getChunk(target.getPos().x(), target.getPos().z());
        WorldLink.mute();
        try { copyTerrain(origin, shadow, source, target); }
        finally { WorldLink.unmute(); }
        WorldLink.forget(shadow, packed);
        // Older versions copied creatures; those copies must not walk into reality beside the originals.
        if (known && !exact) Residents.hasLeftovers(shadow, target.getPos());
        snapshots.add(packed);
        faithful.add(packed);
        iced.add(packed);
        capped.add(packed);
        outdated.remove(packed);
    }

    /** What a biome of reality is called in the reflections; biomes without a frozen form look like frozen plains. */
    public static Holder<Biome> frozenBiome(HolderGetter<Biome> biomes, Holder<Biome> biome) {
        String name = biome.unwrapKey().map(k -> k.identifier().getPath()).orElse("plains");
        var frozen = biomes.get(ResourceKey.create(Registries.BIOME, DoomerCore.id("frozen/" + name)));
        return frozen.isPresent() ? frozen.get()
                : biomes.getOrThrow(ResourceKey.create(Registries.BIOME, DoomerCore.id("frozen/plains")));
    }

    public static void copyTerrain(ServerLevel origin, ServerLevel shadow, LevelChunk source, LevelChunk target) {
        // Above the real world's build range (the Nether) there is nothing to copy, so whatever is there stays.
        for (BlockPos old : List.copyOf(target.getBlockEntities().keySet()))
            if (!source.isOutsideBuildHeight(old.getY())) target.removeBlockEntity(old);
        LevelChunkSection[] dest = target.getSections();
        LevelChunkSection[] src = source.getSections();
        Registry<Biome> biomes = shadow.registryAccess().lookupOrThrow(Registries.BIOME);
        Map<Holder<Biome>, Holder<Biome>> replacements = new HashMap<>();
        for (int i = 0; i < dest.length; i++) {
            int sectionY = target.getSectionYFromSectionIndex(i);
            int sourceIndex = source.getSectionIndexFromSectionY(sectionY);
            if (sourceIndex >= 0 && sourceIndex < src.length) {
                LevelChunkSection old = src[sourceIndex];
                LevelChunkSection copy = old.copy();
                copy.fillBiomesFromNoise((x, y, z) -> replacements.computeIfAbsent(old.getNoiseBiome(x & 3, y & 3, z & 3),
                        biome -> frozenBiome(biomes, biome)), target.getPos().getMinBlockX() >> 2, sectionY << 2,
                        target.getPos().getMinBlockZ() >> 2);
                dest[i] = copy;
            }
        }
        for (BlockEntity block : source.getBlockEntities().values()) {
            var copy = BlockEntity.loadStatic(block.getBlockPos(), block.getBlockState(),
                    block.saveWithFullMetadata(origin.registryAccess()), shadow.registryAccess());
            if (copy != null) target.addAndRegisterBlockEntity(copy);
        }
        WorldLink.overlay(origin, shadow, target);
        Heightmap.primeHeightmaps(target, EnumSet.allOf(Heightmap.Types.class));
        // During CHUNK_LOAD the destination's full-chunk future is not complete yet.
        // Survival checks must read the already loaded source, never re-enter that future.
        snowSurface(origin, target);
        if (shadow.dimension().equals(OVERWORLD)) CanopySnow.cover(target, true);
        freezeTerrain(shadow, target);
        Heightmap.primeHeightmaps(target, EnumSet.allOf(Heightmap.Types.class));
        copyStructures(origin, shadow, source, target);
        finishTerrain(shadow, target);
    }

    private static void copyStructures(ServerLevel origin, ServerLevel shadow, LevelChunk source, LevelChunk target) {
        var reader = StructurePieceSerializationContext.fromLevel(shadow);
        var writer = StructurePieceSerializationContext.fromLevel(origin);
        var starts = new HashMap<net.minecraft.world.level.levelgen.structure.Structure, StructureStart>();
        source.getAllStarts().forEach((structure, start) -> {
            StructureStart copy = StructureStart.loadStaticStart(reader, start.createTag(writer, source.getPos()), origin.getSeed());
            if (copy != null) starts.put(structure, copy);
        });
        target.setAllStarts(starts);
        var references = new HashMap<net.minecraft.world.level.levelgen.structure.Structure, it.unimi.dsi.fastutil.longs.LongSet>();
        source.getAllReferences().forEach((structure, chunks) -> references.put(structure, new LongOpenHashSet(chunks)));
        target.setAllReferences(references);
    }

    private static void finishTerrain(ServerLevel shadow, LevelChunk target) {
        Heightmap.primeHeightmaps(target, EnumSet.allOf(Heightmap.Types.class));
        LevelChunkSection[] dest = target.getSections();
        for (int i = 0; i < dest.length; i++)
            shadow.getPoiManager().checkConsistencyWithBlocks(SectionPos.of(target.getPos().x(),
                    target.getSectionYFromSectionIndex(i), target.getPos().z()), dest[i]);
        target.initializeLightSources();
        target.setLightCorrect(false);
        var light = shadow.getChunkSource().getLightEngine();
        for (int i = 0; i < dest.length; i++) {
            light.updateSectionStatus(SectionPos.of(target.getPos().x(), target.getSectionYFromSectionIndex(i), target.getPos().z()), dest[i].hasOnlyAir());
        }
        light.propagateLightSources(target.getPos());
        light.lightChunk(target, false);
        target.markUnsaved();
    }

    /**
     * Lava is frozen everywhere, and so is water outside the Overworld; the End also gets patches of ice.
     * The realms without an open sky get snow indoors and underground too, where only air turns into snow.
     */
    private static void freezeTerrain(ServerLevel shadow, LevelChunk chunk) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        for (int y = chunk.getMinY(); y < chunk.getMaxY(); y++)
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                pos.set(baseX+x, y, baseZ+z);
                BlockState state = chunk.getBlockState(pos);
                if (state.is(Blocks.LAVA)) chunk.setBlockState(pos, Blocks.PACKED_ICE.defaultBlockState(), 0);
                else if (!shadow.dimension().equals(OVERWORLD) && state.is(Blocks.WATER))
                    chunk.setBlockState(pos, Blocks.ICE.defaultBlockState(), 0);
                else if (shadow.dimension().equals(END) && state.is(Blocks.END_STONE) && icePatch(pos.getX(), pos.getZ())) {
                    BlockState above = chunk.getBlockState(pos.above());
                    if (above.isAir() || isThinSnow(above)) {
                        chunk.setBlockState(pos, Blocks.PACKED_ICE.defaultBlockState(), 0);
                        if (above.is(Blocks.SNOW)) chunk.setBlockState(pos.above(),Blocks.AIR.defaultBlockState(),0);
                    }
                }
            }
        if (shadow.dimension().equals(OVERWORLD)) return;
        // Never enter a chunk future from its own CHUNK_LOAD callback.
        BlockGetter local = new BlockGetter() {
            public BlockState getBlockState(BlockPos p) {
                return p.getX()>>4 == chunk.getPos().x() && p.getZ()>>4 == chunk.getPos().z()
                        ? chunk.getBlockState(p) : Blocks.AIR.defaultBlockState();
            }
            public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
            public BlockEntity getBlockEntity(BlockPos p) { return chunk.getBlockEntities().get(p); }
            public int getMinY() { return chunk.getMinY(); }
            public int getHeight() { return chunk.getHeight(); }
        };
        for (int y = chunk.getMinY()+1; y < chunk.getMaxY()-1; y++)
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                pos.set(baseX+x, y, baseZ+z);
                if (!chunk.getBlockState(pos).isAir() || !chunk.getBlockState(pos.above()).isAir()) continue;
                BlockState below = chunk.getBlockState(pos.below());
                if (!below.is(BlockTags.CANNOT_SUPPORT_SNOW_LAYER)
                        && (below.is(BlockTags.SUPPORT_OVERRIDE_SNOW_LAYER)
                        || Block.isFaceFull(below.getCollisionShape(local, pos.below()), Direction.UP)))
                    chunk.setBlockState(pos, Blocks.SNOW.defaultBlockState(), 0);
                else if (SnowCaps.fits(below)) chunk.setBlockState(pos, DoomerCore.SNOW_CAP.defaultBlockState(), 0);
            }
    }

    private static boolean icePatch(int x, int z) { return Math.sin(x*.22)+Math.cos(z*.19)+Math.sin((x+z)*.11)>1.1; }
    private static boolean isThinSnow(BlockState state) { return state.is(Blocks.SNOW) && state.getValue(SnowLayerBlock.LAYERS)==1; }

    /** What the reflection shows where reality holds {@code state}: the same, unless the cold has taken it. */
    static BlockState wintry(ServerLevel shadow, BlockPos pos, BlockState state) {
        if (state.is(Blocks.LAVA)) return Blocks.PACKED_ICE.defaultBlockState();
        if (state.is(Blocks.WATER)) {
            // In the Overworld only still water under the open sky freezes over.
            boolean frozen = !shadow.dimension().equals(OVERWORLD) || state.getFluidState().isSource()
                    && shadow.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) <= pos.getY() + 1;
            return frozen ? Blocks.ICE.defaultBlockState() : state;
        }
        if (shadow.dimension().equals(END) && state.is(Blocks.END_STONE) && icePatch(pos.getX(), pos.getZ())) {
            BlockState above = shadow.getBlockState(pos.above());
            if (above.isAir() || isThinSnow(above)) return Blocks.PACKED_ICE.defaultBlockState();
        }
        return state;
    }

    /** Whether {@code ice} is only the way the cold shows {@code original}. */
    static boolean isWinterForm(BlockState ice, BlockState original) {
        return ice.is(Blocks.ICE) && original.is(Blocks.WATER)
                || ice.is(Blocks.PACKED_ICE) && (original.is(Blocks.LAVA) || original.is(Blocks.END_STONE));
    }

    /** Snow that is only the winter's: it never travels to reality. */
    public static boolean isDressing(BlockState state) { return state.is(Blocks.SNOW) || state.is(DoomerCore.SNOW_CAP); }

    /** Whether digging this gives the block itself, without Silk Touch: snow and ice blocks in the reflections. */
    public static boolean comesOutWhole(Level level, BlockState state) {
        return isShadow(level) && (state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.ICE)
                || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE));
    }

    private static boolean isIce(BlockState state) { return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE); }

    /** A creature whose head is in a liquid that the reflection shows as solid ice. */
    static boolean buried(ServerLevel shadow, ServerLevel real, Entity entity) {
        if (!(entity instanceof Mob)) return false;
        BlockPos head = BlockPos.containing(entity.getEyePosition());
        BlockState there = real.getBlockState(head);
        return !there.getFluidState().isEmpty() && isIce(wintry(shadow, head, there));
    }

    /** Whether somebody's head is inside ice in the reflection; winter must not smother anyone. */
    public static boolean encased(LivingEntity entity) {
        if (!isShadow(entity.level())) return false;
        Vec3 eyes = entity.getEyePosition();
        double half = entity.getBbWidth() * .4;
        return BlockPos.betweenClosedStream(AABB.ofSize(eyes, half * 2, 1.0E-6, half * 2))
                .anyMatch(pos -> isIce(entity.level().getBlockState(pos)));
    }

    private static void snowSurface(ServerLevel origin, LevelChunk chunk) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            if (y < chunk.getMinY() || y + 1 >= chunk.getMaxY()) continue;
            pos.set(baseX + x, y, baseZ + z);
            BlockState top = chunk.getBlockState(pos);
            if (top.is(Blocks.WATER) && top.getFluidState().isSource()) {
                chunk.setBlockState(pos, Blocks.ICE.defaultBlockState(), 0);
                continue;
            }
            pos.move(0, 1, 0);
            if (!chunk.getBlockState(pos).isAir()) continue;
            if (Blocks.SNOW.defaultBlockState().canSurvive(origin, pos)) chunk.setBlockState(pos, Blocks.SNOW.defaultBlockState(), 0);
            else if (SnowCaps.fits(top)) chunk.setBlockState(pos, DoomerCore.SNOW_CAP.defaultBlockState(), 0);
        }
    }

    public static void enter(ServerPlayer player, Session s) {
        ServerLevel shadow = player.level().getServer().getLevel(shadowFor(s.origin));
        if (shadow == null) return;
        ServerLevel origin = player.level();
        ChunkPos centre = player.chunkPosition();
        shadow.getChunk(centre.x(), centre.z());
        WorldLink.handOver(player, origin, shadow, centre);
        WorldLink.arrive(shadow, centre, 3);
        List<Entity> company = Residents.company(origin, player);
        s.inside = true;
        Residents.cross(player, shadow);
        // Whatever stood around the smoker stands there in the reflection too.
        company.forEach(entity -> Residents.move(entity, shadow));
        DoomerCore.sync(player);
    }

    public static void leave(ServerPlayer player, Session s) {
        if (isShadow(player.level())) {
            s.origin = originFor(player.level().dimension());
            ServerLevel origin = player.level().getServer().getLevel(s.origin);
            if (origin == null) origin = player.level().getServer().overworld();
            ServerLevel shadow = player.level(), home = origin;
            ChunkPos centre = player.chunkPosition();
            home.getChunk(centre.x(), centre.z());
            WorldLink.handOver(player, shadow, home, centre);
            // Anything built in the reflection must stand before the player does.
            WorldLink.arrive(home, centre, 3);
            List<Entity> company = Residents.company(shadow, player);
            // Keep position, orientation, velocity and inventory across the boundary.
            Residents.cross(player, home);
            company.forEach(entity -> Residents.move(entity, home));
        }
        s.inside = false;
        DoomerCore.sync(player);
    }

    public static TeleportTransition reflect(TeleportTransition transition) {
        if (transition == null) return null;
        var key = shadowFor(transition.newLevel().dimension());
        if (key == null) return transition;
        ServerLevel target = transition.newLevel().getServer().getLevel(key);
        if (target == null) return null;
        target.getChunk(BlockPos.containing(transition.position()));
        return new TeleportTransition(target, transition.position(), transition.deltaMovement(), transition.yRot(), transition.xRot(),
                transition.missingRespawnBlock(), transition.asPassenger(), transition.relatives(), transition.postTeleportTransition());
    }

    public static void tick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) if (isShadow(level)) {
            level.getWeatherData().setClearWeatherTime(0);
            level.getWeatherData().setRaining(true);
            level.getWeatherData().setRainTime(12000);
            level.getWeatherData().setThundering(false);
            level.setRainLevel(1);
            level.setThunderLevel(0);
        }
    }
}
