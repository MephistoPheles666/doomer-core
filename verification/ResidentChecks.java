package checks;

import hu.samuel.doomercore.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.decoration.painting.PaintingVariants;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** The same entities on both sides: moved, never copied. */
final class ResidentChecks {
    private static final ChunkPos HERE = new ChunkPos(-12, -12);
    private static final int X = HERE.getMinBlockX(), Z = HERE.getMinBlockZ();

    private static BlockPos at(int x, int y, int z) { return new BlockPos(X + x, y, Z + z); }

    @SuppressWarnings("unchecked")
    private static void track(ServerLevel level) {
        try {
            var field = ServerLevel.class.getDeclaredField("entityManager");
            field.setAccessible(true);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                level.setChunkForced(HERE.x() + x, HERE.z() + z, true);
                level.getChunk(HERE.x() + x, HERE.z() + z);
                ((PersistentEntitySectionManager<Entity>)field.get(level))
                        .updateChunkStatus(new ChunkPos(HERE.x() + x, HERE.z() + z), FullChunkStatus.ENTITY_TICKING);
            }
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static <T extends Entity> T add(ServerLevel level, T entity, double x, double y, double z) {
        entity.setPos(X + x, y, Z + z);
        level.addFreshEntity(entity);
        return entity;
    }

    static void run(MinecraftServer server, Supplier<ServerPlayer> players, BiConsumer<Boolean, String> check) {
        ServerLevel real = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        track(real);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = 100; y <= 108; y++) real.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            real.setBlock(at(x, 99, z), Blocks.STONE.defaultBlockState(), 2);
        }
        for (int x = 2; x <= 6; x++) for (int y = 100; y <= 103; y++) real.setBlock(at(x, y, 1), Blocks.STONE.defaultBlockState(), 2);
        real.setBlock(at(10, 100, 10), Blocks.LECTERN.defaultBlockState(), 3);
        real.setBlock(at(12, 100, 12), Blocks.OAK_FENCE.defaultBlockState(), 3);
        BlockPos desk = at(10, 100, 10);

        Villager villager = new Villager(EntityTypes.VILLAGER, real);
        villager.setCustomName(Component.literal("Marta"));
        villager.setNoAi(true);
        var professions = server.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION);
        villager.setVillagerData(villager.getVillagerData().withProfession(professions.getOrThrow(VillagerProfession.LIBRARIAN)).withLevel(3));
        villager.setVillagerXp(80);
        add(real, villager, 9.3, 100, 10.7);
        villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(real.dimension(), desk));
        real.getPoiManager().take(type -> true, (type, pos) -> pos.equals(desk), desk, 1);
        int offers = villager.getOffers().size();
        long booked = real.getPoiManager().getCountInRange(type -> true, desk, 0, PoiManager.Occupancy.IS_OCCUPIED);

        Zombie zombie = new Zombie(real);
        zombie.setCustomName(Component.literal("Gerald"));
        add(real, zombie, 6.5, 100, 8.5);
        ServerPlayer provoker = players.get();
        zombie.setTarget(provoker);
        zombie.setLastHurtByMob(provoker);
        zombie.setHealth(13);
        zombie.addTag("doomercore.provoked:" + provoker.getStringUUID());

        var paintings = server.registryAccess().lookupOrThrow(Registries.PAINTING_VARIANT);
        Painting painting = new Painting(real, at(3, 101, 2), Direction.SOUTH, paintings.getOrThrow(PaintingVariants.MATCH));
        real.addFreshEntity(painting);
        Vec3 hung = painting.position();
        BlockPos hungAt = painting.getPos();
        ItemFrame frame = new ItemFrame(real, at(6, 101, 2), Direction.SOUTH);
        frame.setItem(new ItemStack(Items.NETHER_STAR));
        real.addFreshEntity(frame);
        Vec3 framed = frame.position();

        Cow cow = new Cow(EntityTypes.COW, real);
        cow.setNoAi(true);
        add(real, cow, 12.5, 100, 13.8);
        LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(real, at(12, 100, 12));
        cow.setLeashedTo(knot, true);

        Spider spider = new Spider(EntityTypes.SPIDER, real);
        add(real, spider, 3.5, 100, 12.5);
        Skeleton rider = new Skeleton(EntityTypes.SKELETON, real);
        add(real, rider, 3.5, 100, 12.5);
        rider.startRiding(spider, true, false);

        ArmorStand stand = new ArmorStand(EntityTypes.ARMOR_STAND, real);
        stand.setCustomName(Component.literal("Post"));
        stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        add(real, stand, 14.5, 100, 3.5);
        ItemEntity dropped = add(real, new ItemEntity(real, 0, 0, 0, new ItemStack(Items.DIAMOND, 7)), 8.5, 100, 5.5);

        real.setBlock(at(2, 99, 6), Blocks.WATER.defaultBlockState(), 2);
        var fish = new net.minecraft.world.entity.animal.fish.Cod(EntityTypes.COD, real);
        fish.setNoAi(true);
        add(real, fish, 2.5, 99.1, 6.5);
        real.setBlock(at(13, 99, 6), Blocks.LAVA.defaultBlockState(), 2);

        List<Entity> all = List.of(villager, zombie, painting, frame, cow, spider, rider, stand, dropped);
        List<UUID> ids = all.stream().map(Entity::getUUID).toList();
        List<Vec3> places = new ArrayList<>(all.stream().map(Entity::position).toList());
        track(mirror);

        // Cross over with a boat under the smoker.
        ServerPlayer smoker = players.get();
        smoker.setPos(X + 8.5, 100, Z + 8.5);
        real.addNewPlayer(smoker);
        Boat boat = (Boat)EntityTypes.OAK_BOAT.create(real, EntitySpawnReason.COMMAND);
        add(real, boat, 8.5, 100, 8.5);
        smoker.startRiding(boat, true, false);
        UUID boatId = boat.getUUID();
        MirrorWorld.enter(smoker, DoomerCore.session(smoker));

        check.accept(smoker.level() == mirror && smoker.getVehicle() != null && smoker.getVehicle().getUUID().equals(boatId)
                && smoker.getVehicle().level() == mirror, "a smoker crosses over still sitting in the same boat");
        check.accept(ids.stream().allMatch(id -> mirror.getEntity(id) != null && real.getEntity(id) == null),
                "every nearby entity is moved over, and none is copied");
        boolean unmoved = true;
        for (int i = 0; i < ids.size(); i++) if (mirror.getEntity(ids.get(i)) != null)
            unmoved &= mirror.getEntity(ids.get(i)).position().distanceTo(places.get(i)) < .01 || all.get(i) == rider;
        check.accept(unmoved, "creatures, items and decorations stand exactly where they stood");
        Painting art = (Painting)mirror.getEntity(painting.getUUID());
        ItemFrame holder = (ItemFrame)mirror.getEntity(frame.getUUID());
        check.accept(art != null && art.getPos().equals(hungAt) && art.position().equals(hung) && art.survives()
                && holder != null && holder.position().equals(framed) && holder.getItem().is(Items.NETHER_STAR),
                "paintings and item frames hang in the same place with the same contents");
        Villager marta = (Villager)mirror.getEntity(villager.getUUID());
        check.accept(marta != null && "Marta".equals(marta.getName().getString()) && marta.getVillagerXp() == 80
                && marta.getVillagerData().level() == 3 && marta.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)
                && marta.getOffers().size() == offers, "a named villager keeps its name, trade, level and offers");
        check.accept(marta != null && marta.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .filter(site -> site.dimension().equals(mirror.dimension()) && site.pos().equals(desk)).isPresent()
                && mirror.getPoiManager().getCountInRange(type -> true, desk, 0, PoiManager.Occupancy.IS_OCCUPIED) == 1 && booked == 1,
                "a villager still owns its workstation in the reflection");
        Zombie gerald = (Zombie)mirror.getEntity(zombie.getUUID());
        check.accept(gerald != null && gerald.getHealth() == 13 && gerald.getTarget() == null && gerald.getLastHurtByMob() == null
                && !Neutrality.canRetaliate(gerald, smoker) && "Gerald".equals(gerald.getName().getString()),
                "a hostile mob crosses with its health and name, and stops attacking");
        Cow leashed = (Cow)mirror.getEntity(cow.getUUID());
        Entity mount = mirror.getEntity(spider.getUUID());
        check.accept(leashed != null && leashed.mayBeLeashed() && mount != null
                && mount.getPassengers().stream().anyMatch(e -> e.getUUID().equals(rider.getUUID())),
                "leads and riders survive the crossing");

        check.accept(real.getEntity(fish.getUUID()) != null && mirror.getEntity(fish.getUUID()) == null
                && mirror.getBlockState(at(2, 99, 6)).is(Blocks.ICE), "a fish in water that freezes over stays safe in reality");
        smoker.setPos(X + 2.5, 99.5 - smoker.getEyeHeight(), Z + 6.5);
        float healthInIce = smoker.getHealth();
        smoker.hurtServer(mirror, mirror.damageSources().inWall(), 1);
        check.accept(MirrorWorld.encased(smoker) && smoker.getHealth() == healthInIce, "winter ice never smothers anyone");
        smoker.setPos(X + 8.5, 100, Z + 8.5);

        // Whatever happens to them in the reflection has happened in reality.
        marta.setPos(X + 5.5, 100, Z + 5.5);
        gerald.setHealth(4);
        ((ItemFrame)mirror.getEntity(frame.getUUID())).setItem(new ItemStack(Items.EMERALD));
        MirrorWorld.leave(smoker, DoomerCore.session(smoker));
        check.accept(smoker.level() == real && smoker.getVehicle() != null && smoker.getVehicle().getUUID().equals(boatId),
                "the way back keeps the boat as well");
        check.accept(ids.stream().allMatch(id -> real.getEntity(id) != null && mirror.getEntity(id) == null),
                "everything returns with the smoker, with nothing left over");
        Villager back = (Villager)real.getEntity(villager.getUUID());
        check.accept(back != null && back.position().equals(new Vec3(X + 5.5, 100, Z + 5.5))
                && ((Zombie)real.getEntity(zombie.getUUID())).getHealth() == 4
                && ((ItemFrame)real.getEntity(frame.getUUID())).getItem().is(Items.EMERALD)
                && ((ItemEntity)real.getEntity(dropped.getUUID())).getItem().getCount() == 7,
                "changes made to them in the reflection are real");
        check.accept(back != null && back.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .filter(site -> site.dimension().equals(real.dimension())).isPresent()
                && real.getPoiManager().getCountInRange(type -> true, desk, 0, PoiManager.Occupancy.IS_OCCUPIED) == 1
                && !back.entityTags().contains(Residents.VISITING), "the villager is at home again, with its workstation");
        check.accept(real.getEntity(rider.getUUID()).getVehicle() != null, "the jockey still rides");

        // With nobody there, the reflection keeps nothing.
        smoker.stopRiding();
        Entity walker = Residents.move(real.getEntity(zombie.getUUID()), mirror);
        Vec3 footing = walker.position();
        walker.setPos(X + 13.5, 100, Z + 6.5);
        Entity home = Residents.move(walker, real);
        check.accept(home.position().distanceTo(footing) < .01, "whoever walked onto frozen lava does not come home into the lava");
        Entity stray = Residents.move(real.getEntity(stand.getUUID()), mirror);
        check.accept(stray != null && real.getEntity(stand.getUUID()) == null, "an entity can be moved on its own");
        real.removePlayerImmediately(smoker, Entity.RemovalReason.DISCARDED);
        Residents.reconcile(mirror, real);
        check.accept(real.getEntity(stand.getUUID()) instanceof ArmorStand post && "Post".equals(post.getName().getString())
                && post.getItemBySlot(EquipmentSlot.HEAD).is(Items.GOLDEN_HELMET) && mirror.getEntity(stand.getUUID()) == null,
                "whatever no smoker is near goes back home");
        fish.discard();
        for (UUID id : ids) { Entity entity = real.getEntity(id); if (entity != null) entity.discard(); }
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            real.setChunkForced(HERE.x() + x, HERE.z() + z, false);
            mirror.setChunkForced(HERE.x() + x, HERE.z() + z, false);
        }
    }
}
