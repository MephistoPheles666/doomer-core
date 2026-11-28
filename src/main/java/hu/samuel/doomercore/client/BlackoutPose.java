package hu.samuel.doomercore.client;

import net.minecraft.util.Mth;

/**
 * The body while passing out and getting up: hip height in blocks, then degrees for the torso leaning back,
 * the legs swinging forward, the arms swinging forward and the arms spreading out.
 */
public record BlackoutPose(float hip, float torso, float legs, float arms, float spread) {
    public static final float STAND = .703F;
    private static final float FLOOR = .135F;
    private static final float[][] KEYS = {
            // tick, hip, torso, legs, arms, spread
            {0, STAND, 0, 0, 0, 3},
            {10, STAND, -9, 0, 20, 14},
            {20, .46F, -14, 38, 45, 20},
            {30, .15F, 8, 90, -25, 23},
            {44, FLOOR, 90, 90, 0, 32},
            {120, FLOOR, 90, 90, 0, 32},
            // Sit up on both hands, gather the feet underneath, then stand.
            {142, .15F, -4, 90, -38, 12},
            {158, .36F, -32, 52, 55, 8},
            {176, STAND, 0, 0, 0, 3}};

    public static BlackoutPose at(float tick) {
        int next = 1;
        while (next < KEYS.length - 1 && tick > KEYS[next][0]) next++;
        float[] a = KEYS[next - 1], b = KEYS[next];
        float t = Mth.clamp((tick - a[0]) / (b[0] - a[0]), 0, 1);
        t = t * t * (3 - 2 * t);
        return new BlackoutPose(Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2]), Mth.lerp(t, a[3], b[3]),
                Mth.lerp(t, a[4], b[4]), Mth.lerp(t, a[5], b[5]));
    }

    /** 0 upright, 1 flat on the back. */
    public float lying() { return Mth.clamp(torso / 90, 0, 1); }

    public float eyeHeight() { return Math.max(.3F, hip + .92F * Math.max(0, Mth.cos(torso * Mth.DEG_TO_RAD))); }
}
