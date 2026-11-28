package hu.samuel.doomercore.client;

import net.minecraft.util.Mth;

public final class SmokingAnimation {
    private static float ease(float t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    public static float reach(float burn) {
        if (burn < 20) return .45F * ease(burn / 14);
        float phase = burn % 600;
        if (burn < 90) {
            if (burn < 42) return .45F + .55F * ease((burn - 20) / 22);
            return 1 - ease((burn - 70) / 20);
        }
        if (phase < 18) return ease(phase / 18);
        if (phase < 55) return 1;
        return 1 - ease((phase - 55) / 22);
    }
    public static final int EXHALE_START = 78, EXHALE_TICKS = 36, PUFF_INTERVAL = 600;
    /** Ticks into the current exhale, or -1 outside it. */
    public static int exhale(int smokeTime) {
        int tick = smokeTime % PUFF_INTERVAL - EXHALE_START;
        return smokeTime >= 0 && tick >= 0 && tick < EXHALE_TICKS ? tick : -1;
    }
    public static float lighter(float burn) { return burn < 40 ? (float)Math.sin(Math.PI * Mth.clamp(burn / 40, 0, 1)) : 0; }
}
