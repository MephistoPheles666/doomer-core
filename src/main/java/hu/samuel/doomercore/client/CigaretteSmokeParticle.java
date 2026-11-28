package hu.samuel.doomercore.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * The vanilla particle shader discards pixels below 0.1 alpha, so opacity stays high
 * and the cloud dissipates through its eroding sprite frames.
 */
public final class CigaretteSmokeParticle extends SingleQuadParticle {
    private final SpriteSet sprites;
    private final float startSize, endSize, peakOpacity, phase;

    private CigaretteSmokeParticle(ClientLevel level, double x, double y, double z,
            double dx, double dy, double dz, SpriteSet sprites, RandomSource random) {
        super(level, x, y, z, sprites.get(0, 1));
        this.sprites = sprites;
        this.xd = dx; this.yd = dy; this.zd = dz;
        this.hasPhysics = false;
        this.friction = .90F;
        this.gravity = 0;
        this.lifetime = 40 + random.nextInt(26);
        this.startSize = .030F + random.nextFloat() * .016F;
        this.endSize = .15F + random.nextFloat() * .07F;
        this.quadSize = startSize;
        this.peakOpacity = .46F + random.nextFloat() * .09F;
        this.alpha = peakOpacity * .65F;
        this.phase = random.nextFloat() * Mth.TWO_PI;
        this.roll = this.oRoll = random.nextFloat() * Mth.TWO_PI;
        float tone = .91F + random.nextFloat() * .05F;
        setColor(tone, tone + .015F, tone + .035F);
        setSpriteFromAge(sprites);
    }
    @Override public void tick() {
        super.tick();
        if (!isAlive()) return;
        setSpriteFromAge(sprites);
        alpha = peakOpacity * Math.min(1, .65F + age / 10F) * (1 - .55F * age / lifetime);
        oRoll = roll; roll += phase > Mth.PI ? .014F : -.014F;
        // Warm breath slows, then curls upward.
        yd += .0009;
        xd += Mth.sin(age * .17F + phase) * .0005;
        zd += Mth.cos(age * .14F + phase) * .0005;
    }
    @Override public float getQuadSize(float partial) {
        float rest = 1 - Mth.clamp((age + partial) / lifetime, 0, 1);
        return startSize + (endSize - startSize) * (1 - rest * rest);
    }
    @Override protected Layer getLayer() { return Layer.TRANSLUCENT; }
    @Override protected int getLightCoords(float partial) {
        int light = super.getLightCoords(partial);
        return (light & 0xffff0000) | Math.max(light & 0xffff, 0xb0);
    }
    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        public Provider(SpriteSet sprites) { this.sprites = sprites; }
        @Override public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                double dx, double dy, double dz, RandomSource random) {
            return new CigaretteSmokeParticle(level, x, y, z, dx, dy, dz, sprites, random);
        }
    }
}
