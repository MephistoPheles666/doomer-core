package hu.samuel.doomercore;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import java.util.*;
import java.util.function.Supplier;

/**
 * Creatures, villagers, dropped items, vehicles and every other entity are never copied. The one and only entity,
 * with its UUID, name, trades, health and belongings, is moved to whichever side is lived in, and stands exactly
 * where it stood. Reality is home: whatever no smoker is near goes back there.
 */
public final class Residents {
    /** Carried by everything that is in the reflection because it was moved there. */
    public static final String VISITING = "doomercore.shared";
    private static final String PROVOKED = "doomercore.provoked:";
    /** Entities this close cross in the very same tick as the smoker. */
    private static final int WITH_THE_SMOKER = 96;
    private static final int INTERVAL = 5, CHUNKS_PER_ROUND = 24, STRANDED_PER_ROUND = 8;
    private static final Map<ServerLevel, LongOpenHashSet> summoned = new WeakHashMap<>();

    public static final class Chunks extends SavedData {
        final LongOpenHashSet set = new LongOpenHashSet();
        private static SavedDataType<Chunks> type(String name) {
            return new SavedDataType<>(DoomerCore.id(name), Chunks::new, Codec.LONG.listOf().xmap(list -> {
                Chunks c = new Chunks(); for (long v : list) c.set.add(v); return c;
            }, c -> Arrays.stream(c.set.toLongArray()).boxed().toList()), null);
        }
        /** Reflection chunks that may be holding entities, in case they unload before those go home. */
        static final SavedDataType<Chunks> AWAY = type("residents_away");
        /** Reflection chunks from older versions, which still hold copies of real creatures. */
        static final SavedDataType<Chunks> COPIES = type("leftover_copies");
        void put(long chunk) { if (set.add(chunk)) setDirty(); }
        void take(long chunk) { if (set.remove(chunk)) setDirty(); }
    }

    private static Chunks data(ServerLevel level, SavedDataType<Chunks> type) { return level.getDataStorage().computeIfAbsent(type); }

    static void hasLeftovers(ServerLevel shadow, ChunkPos chunk) { data(shadow, Chunks.COPIES).put(chunk.pack()); }

    private static boolean travels(Entity entity) {
        return !(entity instanceof Player || entity instanceof EnderDragon || entity instanceof FishingHook)
                && !entity.isRemoved() && entity.getType().canSerialize();
    }

    private static boolean leftover(ServerLevel level, Entity entity) {
        return MirrorWorld.isShadow(level) && !entity.entityTags().contains(VISITING)
                && data(level, Chunks.COPIES).set.contains(entity.chunkPosition().pack());
    }

    /** Whole stacks without a player in them, addressed by whatever is at the bottom. */
    private static List<Entity> stacks(ServerLevel level) {
        List<Entity> found = new ArrayList<>();
        for (Entity entity : level.getAllEntities())
            if (!entity.isPassenger() && travels(entity) && entity.getSelfAndPassengers().noneMatch(e -> e instanceof Player)
                    && !leftover(level, entity)) found.add(entity);
        return found;
    }

    /** What the smoker takes along: everything around that nobody else stays behind to see. */
    static List<Entity> company(ServerLevel from, ServerPlayer smoker) {
        int reach = MirrorWorld.isShadow(from) ? Integer.MAX_VALUE : Math.min(WITH_THE_SMOKER, WorldLink.range(from.getServer()));
        List<Entity> company = new ArrayList<>();
        for (Entity entity : stacks(from))
            if (Math.abs(entity.getX() - smoker.getX()) < reach && Math.abs(entity.getZ() - smoker.getZ()) < reach
                    && !WorldLink.near(from, entity.getBlockX(), entity.getBlockZ(), 0, smoker)
                    && (MirrorWorld.isShadow(from) || !MirrorWorld.buried(WorldLink.partner(from), from, entity))) company.add(entity);
        return company;
    }

    /** Moves an entity with its riders. Returns its new form, or null when it stays where it is. */
    public static Entity move(Entity entity, ServerLevel to) {
        if (!(entity.level() instanceof ServerLevel from) || entity.isRemoved() || entity.isPassenger()) return null;
        ChunkPos chunk = entity.chunkPosition();
        try {
            to.getChunk(chunk.x(), chunk.z());
            TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, from.registryAccess());
            if (!entity.save(out)) return null;
            Entity arrival = EntityType.loadEntityRecursive(out.buildResult(), to,
                    new EntitySpawnRequest(EntitySpawnReason.LOAD, true), e -> e);
            if (arrival == null || arrival.getSelfAndPassengers().anyMatch(e -> to.getEntity(e.getUUID()) != null)) return null;
            List<Entity> leaving = entity.getSelfAndPassengers().toList();
            leaving.forEach(e -> claims(e, from, from.dimension(), false));
            for (int i = leaving.size() - 1; i >= 0; i--) {
                // The lead travels in the saved data, so the old body must not drop one.
                if (leaving.get(i) instanceof Leashable leashed && leashed.isLeashed()) leashed.removeLeash();
                leaving.get(i).remove(Entity.RemovalReason.CHANGED_DIMENSION);
            }
            arrival.getSelfAndPassengers().forEach(e -> settle(e, from, to));
            to.getChunkSource().addTicketWithRadius(TicketType.PORTAL, chunk, 0);
            if (!to.tryAddFreshEntityWithPassengers(arrival))
                DoomerCore.LOGGER.error("Entity {} could not enter {}: {}", arrival.getType(), to.dimension().identifier(), out.buildResult());
            if (MirrorWorld.isShadow(to)) data(to, Chunks.AWAY).put(chunk.pack());
            return arrival;
        } catch (RuntimeException e) {
            DoomerCore.LOGGER.warn("Could not move entity {}", entity.getType(), e);
            return null;
        }
    }

    /** Adjusts an entity that now belongs to the other side. */
    static void settle(Entity entity, ServerLevel from, ServerLevel to) {
        remember(entity, from, to);
        claims(entity, to, to.dimension(), true);
        for (String tag : List.copyOf(entity.entityTags())) if (tag.startsWith(PROVOKED)) entity.removeTag(tag);
        if (MirrorWorld.isShadow(to)) {
            entity.addTag(VISITING);
            calm(entity);
            rememberFooting(entity);
        } else {
            entity.removeTag(VISITING);
            avoidLava(entity, to);
        }
    }

    private static final String FOOTING = "doomercore.footing:";

    private static void rememberFooting(Entity entity) {
        entity.entityTags().removeIf(tag -> tag.startsWith(FOOTING));
        entity.addTag(FOOTING + entity.getX() + ":" + entity.getY() + ":" + entity.getZ());
    }

    /** Frozen lava can be walked on; whoever would come home into it returns to where they crossed over. */
    private static void avoidLava(Entity entity, ServerLevel home) {
        for (String tag : List.copyOf(entity.entityTags())) {
            if (!tag.startsWith(FOOTING)) continue;
            entity.removeTag(tag);
            if (!(entity instanceof Mob mob) || mob.fireImmune() || !lava(home, entity.getX(), entity.getY(), entity.getZ())) continue;
            String[] at = tag.substring(FOOTING.length()).split(":");
            double x = Double.parseDouble(at[0]), y = Double.parseDouble(at[1]), z = Double.parseDouble(at[2]);
            if (!lava(home, x, y, z)) entity.snapTo(x, y, z, entity.getYRot(), entity.getXRot());
        }
    }

    private static boolean lava(ServerLevel level, double x, double y, double z) {
        return level.getFluidState(BlockPos.containing(x, y, z)).is(net.minecraft.tags.FluidTags.LAVA)
                || level.getFluidState(BlockPos.containing(x, y - .2, z)).is(net.minecraft.tags.FluidTags.LAVA);
    }

    /** Nobody keeps attacking in the reflection until they are struck there. */
    private static void calm(Entity entity) {
        if (!(entity instanceof Mob mob)) return;
        mob.setTarget(null);
        mob.setLastHurtByMob(null);
        mob.setAggressive(false);
        mob.stopUsingItem();
        mob.getNavigation().stop();
        if (mob instanceof NeutralMob neutral) neutral.stopBeingAngry();
        if (mob instanceof Creeper creeper) creeper.setSwellDir(-1);
        Brain<?> brain = mob.getBrain();
        brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
        brain.eraseMemory(MemoryModuleType.ANGRY_AT);
        brain.eraseMemory(MemoryModuleType.UNIVERSAL_ANGER);
        brain.eraseMemory(MemoryModuleType.HURT_BY);
        brain.eraseMemory(MemoryModuleType.HURT_BY_ENTITY);
    }

    /** Homes, job sites and the like name a dimension; they must follow the villager or it would forget them. */
    private static void remember(Entity entity, ServerLevel from, ServerLevel to) {
        if (!(entity instanceof LivingEntity living)) return;
        Brain<?> brain = living.getBrain();
        List<Runnable> rewrites = new ArrayList<>();
        brain.forEach(new Brain.Visitor() {
            @Override public <U> void acceptEmpty(MemoryModuleType<U> type) {}
            @Override public <U> void accept(MemoryModuleType<U> type, U value) {
                U moved = retarget(value, from, to);
                if (moved != value) rewrites.add(() -> brain.setMemory(type, moved));
            }
            @Override public <U> void accept(MemoryModuleType<U> type, U value, long timeToLive) {
                U moved = retarget(value, from, to);
                if (moved != value) rewrites.add(() -> brain.setMemoryWithExpiry(type, moved, timeToLive));
            }
        });
        rewrites.forEach(Runnable::run);
    }

    @SuppressWarnings("unchecked")
    private static <U> U retarget(U value, ServerLevel from, ServerLevel to) {
        if (value instanceof GlobalPos place)
            return place.dimension().equals(from.dimension()) ? (U)GlobalPos.of(to.dimension(), place.pos()) : value;
        if (value instanceof Collection<?> places && !places.isEmpty() && places.stream().allMatch(p -> p instanceof GlobalPos)) {
            var moved = places.stream().map(p -> retarget(p, from, to));
            return (U)(value instanceof Set<?> ? moved.collect(java.util.stream.Collectors.toCollection(HashSet::new))
                    : moved.collect(java.util.stream.Collectors.toCollection(ArrayList::new)));
        }
        return value;
    }

    /** A villager's bed, workstation and bell stay reserved on the side it is on. */
    private static void claims(Entity entity, ServerLevel level, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, boolean take) {
        if (!(entity instanceof Villager villager)) return;
        Villager.POI_MEMORIES.forEach((memory, fits) -> villager.getBrain().getMemory(memory).ifPresent(place -> {
            if (!place.dimension().equals(dimension)) return;
            BlockPos pos = place.pos();
            var pois = level.getPoiManager();
            var type = pois.getType(pos);
            if (type.isEmpty() || !fits.test(villager, type.get())) return;
            if (take) pois.take(candidate -> true, (candidate, at) -> at.equals(pos), pos, 1);
            else pois.release(pos);
        }));
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % INTERVAL != 0 || server.getPlayerList().getPlayers().isEmpty()) return;
        for (var key : List.of(MirrorWorld.OVERWORLD, MirrorWorld.NETHER, MirrorWorld.END)) {
            ServerLevel mirror = server.getLevel(key);
            if (mirror != null) reconcile(mirror, WorldLink.partner(mirror));
        }
    }

    /** Sends entities where somebody can meet them. */
    public static void reconcile(ServerLevel mirror, ServerLevel real) {
        removeLeftovers(mirror);
        Chunks away = data(mirror, Chunks.AWAY);
        for (Entity entity : stacks(mirror)) {
            if (WorldLink.near(mirror, entity.getBlockX(), entity.getBlockZ(), 8, null)) away.put(entity.chunkPosition().pack());
            else move(entity, real);
        }
        if (!mirror.players().isEmpty()) {
            summon(mirror, real);
            for (Entity entity : stacks(real)) {
                ChunkPos chunk = entity.chunkPosition();
                if (WorldLink.near(mirror, entity.getBlockX(), entity.getBlockZ(), 0, null)
                        && !WorldLink.near(real, entity.getBlockX(), entity.getBlockZ(), 0, null)
                        && mirror.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null
                        && !MirrorWorld.buried(mirror, real, entity)) move(entity, mirror);
            }
        }
        fetchStranded(mirror, away);
    }

    /** Real chunks under the loaded reflection are read once, so that their entities can come over. */
    private static void summon(ServerLevel mirror, ServerLevel real) {
        LongOpenHashSet done = summoned.computeIfAbsent(mirror, k -> new LongOpenHashSet()), wanted = new LongOpenHashSet();
        int reach = (WorldLink.range(mirror.getServer()) >> 4) + 1, budget = CHUNKS_PER_ROUND;
        for (ServerPlayer player : mirror.players())
            for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
                ChunkPos chunk = new ChunkPos(player.chunkPosition().x() + dx, player.chunkPosition().z() + dz);
                int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
                if (!WorldLink.near(mirror, x, z, 0, null) || WorldLink.near(real, x, z, 0, null)
                        || mirror.getChunkSource().getChunkNow(chunk.x(), chunk.z()) == null) continue;
                long packed = chunk.pack();
                wanted.add(packed);
                if (done.contains(packed) || budget == 0) continue;
                budget--;
                done.add(packed);
                if (!real.areEntitiesLoaded(packed)) real.getChunkSource().addTicketWithRadius(TicketType.PORTAL, chunk, 0);
            }
        done.retainAll(wanted);
    }

    private static AABB column(ServerLevel level, ChunkPos chunk) {
        return new AABB(chunk.getMinBlockX(), level.getMinY() - 64, chunk.getMinBlockZ(),
                chunk.getMaxBlockX() + 1, level.getMaxY() + 256, chunk.getMaxBlockZ() + 1);
    }

    /** Entities left behind in reflection chunks that unloaded, after a crash for example, are brought back. */
    private static void fetchStranded(ServerLevel mirror, Chunks away) {
        int budget = STRANDED_PER_ROUND;
        for (long packed : away.set.toLongArray()) {
            ChunkPos chunk = new ChunkPos(ChunkPos.getX(packed), ChunkPos.getZ(packed));
            if (WorldLink.near(mirror, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), 16, null)) continue;
            if (mirror.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null && mirror.areEntitiesLoaded(packed)) {
                if (mirror.getEntitiesOfClass(Entity.class, column(mirror, chunk), Residents::travels).isEmpty()) away.take(packed);
            } else if (budget-- > 0) mirror.getChunkSource().addTicketWithRadius(TicketType.PORTAL, chunk, 0);
        }
    }

    private static void removeLeftovers(ServerLevel mirror) {
        Chunks copies = data(mirror, Chunks.COPIES);
        for (long packed : copies.set.toLongArray()) {
            ChunkPos chunk = new ChunkPos(ChunkPos.getX(packed), ChunkPos.getZ(packed));
            if (mirror.getChunkSource().getChunkNow(chunk.x(), chunk.z()) == null || !mirror.areEntitiesLoaded(packed)) continue;
            mirror.getEntitiesOfClass(Entity.class, column(mirror, chunk), e -> (e instanceof LivingEntity && !(e instanceof Player)
                    || e instanceof EndCrystal) && !e.entityTags().contains(VISITING)).forEach(Entity::discard);
            copies.take(packed);
        }
    }

    /** Sends the smoker, still riding whatever they ride, across. */
    static void cross(ServerPlayer player, ServerLevel target) {
        ServerLevel from = player.level();
        Entity mount = player.getRootVehicle();
        Supplier<TeleportTransition> trip = () -> new TeleportTransition(target, mount.position(), mount.getDeltaMovement(),
                mount.getYRot(), mount.getXRot(), TeleportTransition.DO_NOTHING);
        if (mount != player && mount.getSelfAndPassengers().filter(e -> e instanceof Player).count() == 1) {
            Entity moved = mount.teleport(trip.get());
            if (moved != null) moved.getSelfAndPassengers().filter(e -> !(e instanceof Player)).forEach(e -> settle(e, from, target));
        } else player.teleport(new TeleportTransition(target, player.position(), player.getDeltaMovement(),
                player.getYRot(), player.getXRot(), TeleportTransition.DO_NOTHING));
    }
}
