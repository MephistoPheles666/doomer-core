package checks;

import hu.samuel.doomercore.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Consumer;

/** A zombie horde, a named villager and a working camp, crossing with a real client and a ticking server. */
final class ResidentClientChecks {
    private static final String TAG = "reschk";
    private static final BlockPos CAMP = new BlockPos(1000, -60, 1000);
    private static final BlockPos DESK = CAMP.offset(6, 0, 0), FIRE = CAMP.offset(-3, 0, 3), OVEN = CAMP.offset(-4, 0, -3),
            POND = CAMP.offset(0, -1, 6), PIT = CAMP.offset(6, -1, 6), POST = CAMP.offset(-6, 0, 0);
    private int stage, ticks, total;
    private UUID id;
    private volatile Throwable failure;
    private volatile boolean done;
    private Set<UUID> company = new HashSet<>();
    private UUID gerald, marta, cow;
    private float health;
    private long started;
    private Vec3 martaMoved;

    /** The last thing that happened to each test entity, so that a missing one explains itself. */
    private static final Map<UUID, String> fate = new HashMap<>();
    private static boolean watching;
    private static void watch() {
        if (watching) return;
        watching = true;
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> {
            if (e.entityTags().contains(TAG)) System.out.println("RESIDENT HURT: " + e.getUUID() + " " + e.getType().toShortString()
                    + " by " + source.getMsgId() + " " + amount + " from " + source.getEntity() + " hp " + e.getHealth()
                    + " in " + e.level().dimension().identifier() + " at " + e.position() + " tick " + e.level().getGameTime());
            return true;
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
            if (e.entityTags().contains(TAG)) fate.put(e.getUUID(), e.getType().toShortString() + " " + e.getRemovalReason() + " from "
                    + level.dimension().identifier() + " at " + e.blockPosition().toShortString()
                    + (e instanceof LivingEntity l && l.getLastDamageSource() != null ? " hurt by " + l.getLastDamageSource().getMsgId() + " hp " + l.getHealth() : ""));
        });
    }
    private String missing(ServerLevel level) {
        Set<UUID> gone = new HashSet<>(company);
        gone.removeAll(uuids(tagged(level)));
        return gone.stream().map(fate::get).toList().toString();
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("CLIENT PASS: " + message);
    }
    private void server(Minecraft mc, Consumer<ServerPlayer> work) {
        done = false;
        mc.getSingleplayerServer().execute(() -> {
            try { work.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)); done = true; }
            catch (Throwable e) { failure = e; }
        });
    }
    private static ServerLevel real(ServerPlayer p) { return p.level().getServer().overworld(); }
    private static ServerLevel mirror(ServerPlayer p) { return p.level().getServer().getLevel(MirrorWorld.OVERWORLD); }
    private static List<Entity> tagged(ServerLevel level) {
        List<Entity> found = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) if (entity.entityTags().contains(TAG) && !entity.isRemoved()) found.add(entity);
        return found;
    }
    private static Set<UUID> uuids(List<Entity> entities) {
        Set<UUID> result = new HashSet<>();
        entities.forEach(e -> result.add(e.getUUID()));
        return result;
    }
    private static String describe(ServerPlayer p) { return "real=" + tagged(real(p)).size() + " mirror=" + tagged(mirror(p)).size(); }
    private void force(ServerLevel level, boolean on) {
        ChunkPos centre = ChunkPos.containing(CAMP);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(centre.x() + x, centre.z() + z, on);
    }
    private static <T extends Entity> T add(ServerLevel level, T entity, double x, double z) {
        entity.setPos(CAMP.getX() + x, CAMP.getY(), CAMP.getZ() + z);
        entity.addTag(TAG);
        level.addFreshEntity(entity);
        return entity;
    }
    private static void teleport(ServerPlayer p, ServerLevel level, double x, double z) {
        p.teleportTo(level, x, CAMP.getY(), z, Set.of(), 0, 15, true);
    }
    private void next(int value) { stage = value; ticks = 0; }

    boolean tick(Minecraft mc) {
        if (failure != null) throw new AssertionError("resident checks failed at stage " + stage, failure);
        if (++total > 5000) throw new AssertionError("resident checks timeout at stage " + stage);
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return false;
        ticks++;
        switch (stage) {
            case 0 -> {
                watch();
                id = mc.player.getUUID();
                server(mc, p -> {
                    DoomerCore.cancel(p);
                    Intoxication.forget(p, true, true);
                    p.removeAllEffects();
                    p.getAbilities().invulnerable = false;
                    var clocks = p.level().registryAccess().lookupOrThrow(Registries.WORLD_CLOCK);
                    // Monsters spawning in the night would join the scene on their own.
                    real(p).getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, p.level().getServer());
                    for (Entity stray : real(p).getAllEntities())
                        if (stray instanceof Mob && stray.position().distanceTo(Vec3.atCenterOf(CAMP)) < 160) stray.discard();
                    real(p).clockManager().setTotalTicks(clocks.getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD), 18000);
                    teleport(p, real(p), CAMP.getX() + .5, CAMP.getZ() + .5);
                });
                next(1);
            }
            case 1 -> {
                if (ticks < 80) return false;
                server(mc, p -> {
                    ServerLevel level = real(p);
                    p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
                    level.setBlock(DESK, Blocks.LECTERN.defaultBlockState(), 3);
                    level.setBlock(POND, Blocks.WATER.defaultBlockState(), 3);
                    level.setBlock(PIT, Blocks.LAVA.defaultBlockState(), 3);
                    level.setBlock(POST, Blocks.OAK_FENCE.defaultBlockState(), 3);
                    level.setBlock(FIRE, Blocks.CAMPFIRE.defaultBlockState(), 3);
                    CampfireBlockEntity grill = (CampfireBlockEntity)level.getBlockEntity(FIRE);
                    grill.placeFood(level, null, new ItemStack(Items.BEEF));
                    level.setBlock(OVEN, Blocks.FURNACE.defaultBlockState(), 3);
                    FurnaceBlockEntity oven = (FurnaceBlockEntity)level.getBlockEntity(OVEN);
                    oven.setItem(0, new ItemStack(Items.RAW_IRON, 32));
                    oven.setItem(1, new ItemStack(Items.COAL, 8));
                    // A chunk loader: reality stays loaded, and must still not work alongside the reflection.
                    level.setChunkForced(OVEN.getX() >> 4, OVEN.getZ() >> 4, true);
                    started = level.getGameTime();

                    for (int i = 0; i < 6; i++) {
                        Zombie zombie = new Zombie(level);
                        zombie.setPersistenceRequired();
                        zombie.setBaby(false);
                        // The lava pit is scenery for the state check, not a hazard for the horde.
                        zombie.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0));
                        if (i == 0) { zombie.setCustomName(Component.literal("Gerald")); gerald = zombie.getUUID(); }
                        add(level, zombie, Math.cos(i) * 6, Math.sin(i) * 6);
                    }
                    Villager villager = new Villager(EntityTypes.VILLAGER, level);
                    villager.setNoAi(true);
                    villager.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
                    villager.setCustomName(Component.literal("Marta"));
                    var professions = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION);
                    villager.setVillagerData(villager.getVillagerData().withProfession(professions.getOrThrow(VillagerProfession.LIBRARIAN)).withLevel(3));
                    villager.setVillagerXp(80);
                    add(level, villager, 5.5, 1.5);
                    marta = villager.getUUID();
                    villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), DESK));
                    ItemEntity drop = new ItemEntity(level, 0, 0, 0, new ItemStack(Items.DIAMOND, 5));
                    drop.setUnlimitedLifetime();
                    drop.setNeverPickUp();
                    add(level, drop, 8.5, 8.5);
                    Cow beast = new Cow(EntityTypes.COW, level);
                    beast.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
                    add(level, beast, -5.5, 1.5);
                    cow = beast.getUUID();
                    LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(level, POST);
                    // The knot is not counted: the game ties a new one wherever the leashed cow turns up.
                    beast.setLeashedTo(knot, true);
                    company = uuids(tagged(level));

                    // What an older version left behind: a copied creature in an old reflection chunk.
                    ServerLevel shadow = mirror(p);
                    var chunk = shadow.getChunk((CAMP.getX() >> 4), (CAMP.getZ() >> 4) + 1);
                    shadow.setChunkForced(chunk.getPos().x(), chunk.getPos().z(), true);
                    Zombie copy = new Zombie(shadow);
                    copy.setCustomName(Component.literal("OldCopy"));
                    copy.setPersistenceRequired();
                    copy.setPos(CAMP.getX() + .5, CAMP.getY(), CAMP.getZ() + 20.5);
                    shadow.addFreshEntity(copy);
                    shadow.getDataStorage().computeIfAbsent(MirrorWorld.ChunkSet.FAITHFUL).remove(chunk.getPos().pack());
                    MirrorWorld.onLoad(shadow, chunk);
                });
                next(2);
            }
            case 2 -> {
                if (ticks < 80) return false;
                server(mc, p -> {
                    check(tagged(real(p)).stream().anyMatch(e -> e instanceof Zombie z && z.getTarget() == p), "a zombie horde is attacking in reality");
                    boolean copies = false;
                    for (ServerLevel level : List.of(real(p), mirror(p))) for (Entity entity : level.getAllEntities())
                        copies |= !entity.isRemoved() && "OldCopy".equals(entity.getName().getString());
                    check(!copies, "copies left by older versions are removed instead of walking into reality");
                    mirror(p).setChunkForced((CAMP.getX() >> 4), (CAMP.getZ() >> 4) + 1, false);
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
                    p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE, 1));
                    DoomerCore.session(p).lastLight = Long.MIN_VALUE;
                    check(DoomerCore.light(p), "the smoker lights up in the middle of the fight");
                    DoomerCore.session(p).extend();
                });
                next(3);
            }
            case 3 -> {
                if (!MirrorWorld.isShadow(mc.level) || !mc.getConnection().hasClientLoaded()) { ticks = 0; return false; }
                if (ticks < 40) return false;
                server(mc, p -> {
                    check(uuids(tagged(mirror(p))).equals(company) && tagged(real(p)).isEmpty(),
                            "the whole horde, the villager, the cow and the dropped items came along, none twice: " + describe(p) + " missing " + missing(mirror(p)));
                    check(tagged(mirror(p)).stream().filter(e -> e instanceof Zombie).allMatch(e -> ((Zombie)e).getTarget() == null
                            && e.distanceTo(p) < 14), "the zombies are still around the smoker and have stopped attacking");
                    Entity villager = mirror(p).getEntity(marta);
                    check(villager instanceof Villager v && v.position().distanceTo(new Vec3(CAMP.getX() + 5.5, CAMP.getY(), CAMP.getZ() + 1.5)) < .01
                            && v.getVillagerData().profession().is(VillagerProfession.LIBRARIAN) && v.getVillagerXp() == 80
                            && v.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(GlobalPos::dimension).filter(MirrorWorld.OVERWORLD::equals).isPresent(),
                            "the named villager stands at its place with its profession and workstation");
                    Cow beast = (Cow)mirror(p).getEntity(cow);
                    check(beast.isLeashed() && beast.getLeashHolder() instanceof LeashFenceKnotEntity, "the cow is still tied to its fence post");
                    ServerLevel shadow = mirror(p);
                    check(shadow.getBlockState(POND).is(Blocks.ICE) && shadow.getBlockState(PIT).is(Blocks.PACKED_ICE)
                            && real(p).getBlockState(POND).is(Blocks.WATER) && real(p).getBlockState(PIT).is(Blocks.LAVA),
                            "pond and lava pit are frozen over in the reflection and liquid in reality");
                    check(shadow.getBlockState(FIRE).getValue(CampfireBlock.LIT)
                            && ((CampfireBlockEntity)shadow.getBlockEntity(FIRE)).getItems().get(0).is(Items.BEEF), "the campfire still burns with the same food on it");
                    health = p.getHealth();
                    p.removeEffect(MobEffects.RESISTANCE);
                });
                var names = new HashSet<String>();
                for (Entity entity : mc.level.entitiesForRendering()) if (entity.hasCustomName()) names.add(entity.getName().getString());
                check(names.contains("Gerald") && names.contains("Marta") && !names.contains("OldCopy"), "the client sees the same named creatures: " + names);
                Screenshot.grab(mc.gameDirectory, "residents.png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
                next(4);
            }
            case 4 -> {
                if (ticks < 200) return false;
                server(mc, p -> {
                    check(p.getHealth() >= health && tagged(mirror(p)).stream().noneMatch(e -> e instanceof Zombie z && z.getTarget() != null),
                            "nobody attacks the smoker in the reflection");
                    p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
                    ServerLevel shadow = mirror(p), level = real(p);
                    FurnaceBlockEntity here = (FurnaceBlockEntity)shadow.getBlockEntity(OVEN), there = (FurnaceBlockEntity)level.getBlockEntity(OVEN);
                    int smelted = here.getItem(2).getCount();
                    long elapsed = level.getGameTime() - started;
                    check(smelted >= 1 && smelted <= elapsed / 200 + 1 && there.getItem(2).getCount() == smelted
                            && there.getItem(0).getCount() == here.getItem(0).getCount(),
                            "one furnace, not two: it works at its normal pace and both sides agree: " + smelted + " in " + elapsed + " ticks, real " + there.getItem(2).getCount());
                    Zombie named = (Zombie)shadow.getEntity(gerald);
                    named.setNoAi(true);
                    named.setHealth(7);
                    Entity villager = shadow.getEntity(marta);
                    villager.setPos(villager.getX(), villager.getY(), villager.getZ() + 2);
                    martaMoved = villager.position();
                    shadow.setBlock(FIRE, shadow.getBlockState(FIRE).setValue(CampfireBlock.LIT, false), 3);
                });
                next(5);
            }
            case 5 -> {
                if (ticks < 20) return false;
                server(mc, p -> {
                    check(!real(p).getBlockState(FIRE).getValue(CampfireBlock.LIT), "a fire going out in the reflection goes out in reality");
                    teleport(p, mirror(p), CAMP.getX() + 600.5, CAMP.getZ() + .5);
                });
                next(6);
            }
            case 6 -> {
                if (ticks == 100) server(mc, p -> force(real(p), true));
                if (ticks < 200) return false;
                server(mc, p -> {
                    check(tagged(mirror(p)).isEmpty() && uuids(tagged(real(p))).equals(company),
                            "walking away leaves everybody at home in reality: " + describe(p) + " missing " + missing(real(p)));
                    force(real(p), false);
                    real(p).setChunkForced(OVEN.getX() >> 4, OVEN.getZ() >> 4, false);
                    teleport(p, mirror(p), CAMP.getX() + .5, CAMP.getZ() + .5);
                });
                next(7);
            }
            case 7 -> {
                if (ticks < 160) return false;
                server(mc, p -> {
                    check(uuids(tagged(mirror(p))).equals(company) && tagged(real(p)).isEmpty(),
                            "coming back, the very same creatures are there again: " + describe(p) + " missing " + missing(mirror(p)));
                    Entity villager = mirror(p).getEntity(marta);
                    check(villager.position().distanceTo(martaMoved) < .01 && ((Zombie)mirror(p).getEntity(gerald)).getHealth() == 7,
                            "they are as they were left");
                    DoomerCore.cancel(p);
                });
                next(8);
            }
            case 8 -> {
                if (MirrorWorld.isShadow(mc.level) || !mc.getConnection().hasClientLoaded()) { ticks = 0; return false; }
                if (ticks < 40) return false;
                server(mc, p -> {
                    check(uuids(tagged(real(p))).equals(company) && tagged(mirror(p)).isEmpty(),
                            "putting out the cigarette brings everybody back: " + describe(p) + " missing " + missing(real(p)));
                    Zombie named = (Zombie)real(p).getEntity(gerald);
                    Villager villager = (Villager)real(p).getEntity(marta);
                    check(named.getHealth() == 7 && "Gerald".equals(named.getName().getString()) && villager.position().distanceTo(martaMoved) < .01
                            && villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(GlobalPos::dimension).filter(real(p).dimension()::equals).isPresent()
                            && !villager.entityTags().contains(Residents.VISITING) && ((Cow)real(p).getEntity(cow)).isLeashed(),
                            "names, health, positions, homes and leads are the same in both worlds");
                });
                next(9);
            }
            case 9 -> {
                if (!done) return false;
                server(mc, p -> {
                    tagged(real(p)).forEach(Entity::discard);
                    p.removeAllEffects();
                });
                next(10);
            }
            default -> { return done; }
        }
        return false;
    }
}
