package checks;

import hu.samuel.doomercore.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** A snow golem and a carrot, with a real client and a ticking server. */
final class GolemClientChecks {
    private static final Vec3 ARENA = new Vec3(2000.5, -60, 2000.5);
    private int stage, ticks, total;
    private UUID id, golem, foe;
    private volatile Throwable failure;
    private volatile boolean done;
    private static volatile UUID thrower;
    private static volatile int snowballs;
    private static boolean watching;

    private static void watch() {
        if (watching) return;
        watching = true;
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
            if (e instanceof SnowGolem lost) fate = lost.getRemovalReason() + " in " + level.dimension().identifier() + " at "
                    + lost.blockPosition().toShortString() + " hp " + lost.getHealth()
                    + (lost.getLastDamageSource() == null ? "" : " hurt by " + lost.getLastDamageSource().getMsgId()
                            + " from " + lost.getLastDamageSource().getEntity());
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof Snowball ball && ball.getOwner() != null && ball.getOwner().getUUID().equals(thrower)) snowballs++;
        });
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
    private static ServerLevel mirror(ServerPlayer p) { return p.level().getServer().getLevel(MirrorWorld.OVERWORLD); }
    private SnowGolem golem(ServerPlayer p) {
        SnowGolem found = (SnowGolem)p.level().getEntity(golem);
        if (found == null) throw new AssertionError("the golem is gone: " + fate);
        return found;
    }
    private static volatile String fate = "no removal seen";
    private static void move(ServerPlayer p, double x) { p.teleportTo((ServerLevel)p.level(), ARENA.x + x, ARENA.y, ARENA.z, Set.of(), 0, 15, true); }
    private static void hold(ServerPlayer p, ItemStack stack) { p.setItemInHand(InteractionHand.MAIN_HAND, stack); }
    private static <T extends Mob> T add(ServerLevel level, T mob, Vec3 where) {
        mob.setPos(where);
        mob.setPersistenceRequired();
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0));
        level.addFreshEntity(mob);
        return mob;
    }
    private void next(int value) { stage = value; ticks = 0; }

    boolean tick(Minecraft mc) {
        if (failure != null) throw new AssertionError("golem checks failed at stage " + stage, failure);
        if (++total > 3000) throw new AssertionError("golem checks timeout at stage " + stage);
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return false;
        ticks++;
        switch (stage) {
            case 0 -> {
                watch();
                id = mc.player.getUUID();
                server(mc, p -> {
                    DoomerCore.cancel(p);
                    p.setGameMode(GameType.SURVIVAL);
                    p.getInventory().clearContent();
                    p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
                    ServerLevel real = p.level().getServer().overworld();
                    real.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, p.level().getServer());
                    var clocks = real.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK);
                    real.clockManager().setTotalTicks(clocks.getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD), 18000);
                    p.teleportTo(real, ARENA.x, ARENA.y, ARENA.z, Set.of(), 0, 15, true);
                });
                next(1);
            }
            case 1 -> {
                if (ticks < 80) return false;
                server(mc, p -> {
                    ServerLevel level = (ServerLevel)p.level();
                    for (Entity other : level.getAllEntities()) if (other instanceof Mob && other.distanceTo(p) < 160) other.discard();
                    SnowGolem helper = add(level, new SnowGolem(EntityTypes.SNOW_GOLEM, level), ARENA.add(9, 0, 0));
                    golem = helper.getUUID();
                    hold(p, new ItemStack(Items.CARROT, 4));
                });
                next(2);
            }
            case 2 -> {
                if (ticks < 100) return false;
                server(mc, p -> {
                    check(golem(p).distanceTo(p) < 4.5, "a snow golem comes to whoever holds a carrot: " + golem(p).distanceTo(p));
                    move(p, -12);
                });
                next(3);
            }
            case 3 -> {
                if (ticks < 160) return false;
                server(mc, p -> {
                    check(golem(p).distanceTo(p) < 4.5, "it follows the carrot along: " + golem(p).distanceTo(p));
                    check(p.getMainHandItem().getCount() == 4, "the carrots are not used up");
                    hold(p, ItemStack.EMPTY);
                    move(p, 12);
                });
                next(4);
            }
            case 4 -> {
                if (ticks < 100) return false;
                server(mc, p -> {
                    check(golem(p).distanceTo(p) > 9, "without the carrot it stays where it is: " + golem(p).distanceTo(p));
                    golem(p).setPos(p.position().add(3, 0, 0));
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.CARROT));
                    Cow cow = add((ServerLevel)p.level(), new Cow(EntityTypes.COW, p.level()), p.position().add(-5, 0, 0));
                    cow.setNoAi(true);
                    foe = cow.getUUID();
                    p.setLastHurtByMob(cow);
                    thrower = golem;
                    snowballs = 0;
                });
                next(5);
            }
            case 5 -> {
                if (ticks < 50) return false;
                server(mc, p -> {
                    check(golem(p).getTarget() == p.level().getEntity(foe) && snowballs > 0,
                            "it pelts whatever hurts the carrot holder, with the carrot in either hand: " + golem(p).getTarget() + " " + snowballs);
                    p.level().getEntity(foe).discard();
                    p.setLastHurtByMob(null);
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
                    hold(p, new ItemStack(Items.FLINT_AND_STEEL));
                    DoomerCore.session(p).lastLight = Long.MIN_VALUE;
                    check(DoomerCore.light(p), "the smoker lights up next to the golem");
                    DoomerCore.session(p).extend();
                });
                next(6);
            }
            case 6 -> {
                if (!MirrorWorld.isShadow(mc.level) || !mc.getConnection().hasClientLoaded()) { ticks = 0; return false; }
                if (ticks < 40) return false;
                server(mc, p -> {
                    check(golem(p).level() == mirror(p), "the golem crosses into the reflection too");
                    hold(p, new ItemStack(Items.CARROT));
                    Zombie zombie = add(mirror(p), new Zombie(mirror(p)), p.position().add(-6, 0, 0));
                    zombie.setBaby(false);
                    zombie.setNoAi(true);
                    foe = zombie.getUUID();
                });
                next(7);
            }
            case 7 -> {
                if (ticks < 80) return false;
                server(mc, p -> {
                    check(golem(p).getTarget() == null && golem(p).distanceTo(p) < 4.5,
                            "in the reflection it follows and leaves a peaceful zombie alone: " + golem(p).getTarget() + " " + golem(p).distanceTo(p));
                    Zombie zombie = (Zombie)mirror(p).getEntity(foe);
                    zombie.hurtServer(mirror(p), zombie.damageSources().playerAttack(p), 1);
                    zombie.setTarget(p);
                    thrower = golem;
                    snowballs = 0;
                });
                next(8);
            }
            case 8 -> {
                if (ticks < 50) return false;
                server(mc, p -> {
                    check(golem(p).getTarget() == mirror(p).getEntity(foe) && snowballs > 0 && golem(p).distanceTo(p) < 11,
                            "once a zombie is after the carrot holder, the golem takes it on there too: " + golem(p).getTarget() + " " + snowballs);
                    mirror(p).getEntity(foe).discard();
                    golem(p).discard();
                    DoomerCore.cancel(p);
                });
                next(9);
            }
            case 9 -> {
                if (MirrorWorld.isShadow(mc.level) || !mc.getConnection().hasClientLoaded()) { ticks = 0; return false; }
                if (ticks < 40) return false;
                server(mc, p -> {
                    p.getInventory().clearContent();
                    p.removeAllEffects();
                });
                next(10);
            }
            default -> { return done; }
        }
        return false;
    }
}
