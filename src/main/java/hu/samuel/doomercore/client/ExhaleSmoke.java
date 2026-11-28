package hu.samuel.doomercore.client;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Spawned on each client so the cloud leaves the rendered mouth without server latency. */
final class ExhaleSmoke {
    private static final int JET_TICKS = 16;

    static void tick(Minecraft mc) {
        if (mc.level == null) return;
        for (Player player : mc.level.players()) {
            int tick = SmokingAnimation.exhale((int)DoomerClient.burn(player.getId(), 0));
            if (tick < 0 || player.isInvisible()) continue;
            // A dense breath first, then thinning wisps.
            boolean jet = tick < JET_TICKS;
            if (!jet && (tick & 1) != 0) continue;
            float force = jet ? 1 - .45F * tick / JET_TICKS : .3F;
            // The smoker's own first person cloud is close to the camera, so it needs fewer puffs.
            boolean ownView = player == mc.player && mc.options.getCameraType().isFirstPerson();
            for (int i = jet && !ownView ? 2 : 1; i > 0; i--) puff(mc, player, force);
        }
    }

    private static void puff(Minecraft mc, Player player, float force) {
        RandomSource random = mc.level.getRandom();
        Vec3 look = player.getViewVector(1);
        Vec3 mouth = player.getEyePosition().add(look.scale(.32)).subtract(player.getUpVector(1).scale(.13));
        Vec3 velocity = look.scale(.085 * force * (.7 + .6 * random.nextFloat()))
                .add(player.position().subtract(player.xo, player.yo, player.zo).scale(.6))
                .add(jitter(random), jitter(random) + .004, jitter(random));
        mc.level.addParticle(DoomerCore.CIGARETTE_SMOKE, false, true,
                mouth.x, mouth.y, mouth.z, velocity.x, velocity.y, velocity.z);
    }

    private static double jitter(RandomSource random) { return (random.nextFloat() - .5) * .019; }
}
