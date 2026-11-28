package hu.samuel.doomercore;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import java.util.Comparator;
import java.util.EnumSet;

/** A carrot in either hand lures a snow golem: it comes along and looks after whoever holds it. */
public final class GolemEscort {
    /** A golem notices a carrot from this far, and follows it until it is this far. */
    private static final double NOTICE = 12, LOSE = 24;
    /** In a fight it goes after its foes no further than LEASH from the carrot, and then comes back to REGROUP. */
    private static final double LEASH = 9, REGROUP = 5;
    private static final double CLOSE = 3, SPEED = 1.4, THREATS = 16;

    private final SnowGolem golem;
    private Player ward;

    private GolemEscort(SnowGolem golem) { this.golem = golem; }

    public static void register(SnowGolem golem, GoalSelector goals, GoalSelector targets) {
        GolemEscort escort = new GolemEscort(golem);
        goals.addGoal(0, escort.new Follow());
        targets.addGoal(0, escort.new Guard());
    }

    private static boolean lures(Player player) {
        return player.isAlive() && !player.isSpectator()
                && (player.getMainHandItem().is(Items.CARROT) || player.getOffhandItem().is(Items.CARROT));
    }

    /** The player being escorted: the same one for as long as the carrot stays in sight, else the nearest holder. */
    private Player ward() {
        if (ward == null || ward.isRemoved() || ward.level() != golem.level() || !lures(ward)
                || golem.distanceToSqr(ward) > LOSE * LOSE)
            ward = golem.level().players().stream()
                    .filter(player -> golem.distanceToSqr(player) < NOTICE * NOTICE && lures(player))
                    .min(Comparator.comparingDouble(golem::distanceToSqr)).orElse(null);
        return ward;
    }

    /** Whoever has just hurt the ward, or else the nearest creature that is after them. */
    private LivingEntity threat(Player player) {
        if (player.getLastHurtByMob() instanceof Mob attacker && isFoe(attacker, player)) return attacker;
        return golem.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(THREATS),
                        mob -> mob.getTarget() == player && isFoe(mob, player))
                .stream().min(Comparator.comparingDouble(golem::distanceToSqr)).orElse(null);
    }

    private boolean isFoe(Mob mob, Player player) {
        return mob.isAlive() && !(mob instanceof SnowGolem) && !(mob instanceof OwnableEntity pet && pet.getOwner() == player)
                && golem.distanceToSqr(mob) < THREATS * THREATS;
    }

    private final class Follow extends Goal {
        private int repath;

        private Follow() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() { return wanted(LEASH); }
        @Override public boolean canContinueToUse() { return wanted(REGROUP); }

        /** At peace the carrot always comes first; in a fight only once the golem is further from it than this. */
        private boolean wanted(double room) {
            Player player = ward();
            if (player == null) return false;
            LivingEntity foe = golem.getTarget();
            return foe == null || !foe.isAlive() || golem.distanceToSqr(player) > room * room;
        }

        @Override public void start() { repath = 0; }
        @Override public void stop() { golem.getNavigation().stop(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override public void tick() {
            Player player = ward();
            if (player == null) return;
            golem.getLookControl().setLookAt(player, golem.getMaxHeadYRot() + 20, golem.getMaxHeadXRot());
            if (golem.distanceToSqr(player) < CLOSE * CLOSE) golem.getNavigation().stop();
            else if (--repath <= 0) {
                repath = 10;
                golem.getNavigation().moveTo(player, SPEED);
            }
        }
    }

    private final class Guard extends TargetGoal {
        private LivingEntity foe;

        private Guard() {
            super(golem, false);
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override public boolean canUse() {
            Player player = ward();
            foe = player == null ? null : threat(player);
            return foe != null;
        }

        @Override public void start() {
            // In the reflections nothing fights unprovoked: a threat to its ward is the golem's provocation.
            Neutrality.remember(golem, foe);
            golem.setTarget(foe);
            targetMob = foe;
            super.start();
        }
    }
}
