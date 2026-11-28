package hu.samuel.doomercore;

import net.minecraft.world.entity.*;
import net.minecraft.world.damagesource.DamageSource;

public final class Neutrality {
    private static String marker(LivingEntity victim) { return "doomercore.provoked:" + victim.getStringUUID(); }
    public static void remember(Mob mob, LivingEntity attacker) {
        if (MirrorWorld.isShadow(mob.level())) mob.addTag(marker(attacker));
    }
    public static boolean canRetaliate(Mob mob, LivingEntity victim) {
        if (!MirrorWorld.isShadow(mob.level())) return true;
        if (mob.getLastHurtByMob() == victim) remember(mob, victim);
        return mob.entityTags().contains(marker(victim));
    }
    public static boolean protect(LivingEntity victim, DamageSource source) {
        return MirrorWorld.isShadow(victim.level()) && source.getEntity() instanceof Mob mob && !canRetaliate(mob, victim);
    }
}
