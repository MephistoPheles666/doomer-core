package hu.samuel.doomercore;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class Session {
    public static final int FIVE_MINUTES = 6000;
    public static final int TRANSITION = 200;
    public int remaining;
    public int age;
    public int fadeOut;
    public float fadeFrom = 1;
    public ResourceKey<Level> origin = Level.OVERWORLD;
    public boolean inside;
    public boolean cigaretteExhausted;
    public long lastLight = Long.MIN_VALUE;
    public int alcohol, blackout, darkWait, hangover;
    public boolean boozeSent;
    /** The cell whose snow this player is digging, as the client last said. */
    public net.minecraft.core.BlockPos aimedSnow;

    public void extend() { extend(FIVE_MINUTES); }

    public void extend(int ticks) {
        if (fadeOut > 0) age = Math.round(strength() * TRANSITION);
        remaining = (int)Math.min(Integer.MAX_VALUE - 400L, (long)remaining + ticks);
        fadeOut = 0;
    }

    public float strength() {
        if (fadeOut > 0) return fadeFrom * Math.max(0, 1 - (fadeOut - 1) / (float)TRANSITION);
        return remaining > 0 ? Math.min(1, age / (float)TRANSITION) : 0;
    }

    public void save(ValueOutput out) {
        out.putInt("DoomerRemaining", remaining);
        out.putInt("DoomerAge", age);
        out.putInt("DoomerFadeOut", fadeOut);
        out.putFloat("DoomerFadeFrom", fadeFrom);
        out.putBoolean("DoomerInside", inside);
        out.putBoolean("DoomerCigaretteExhausted", cigaretteExhausted);
        out.putString("DoomerOrigin", origin.identifier().toString());
        out.putInt("DoomerAlcohol", alcohol);
        out.putInt("DoomerBlackout", blackout);
        out.putInt("DoomerHangover", hangover);
    }

    public void load(ValueInput in) {
        remaining = Math.max(0, in.getIntOr("DoomerRemaining", 0));
        age = Math.max(0, in.getIntOr("DoomerAge", 0));
        fadeOut = Math.max(0, in.getIntOr("DoomerFadeOut", 0));
        fadeFrom = Math.max(0, Math.min(1, in.getFloatOr("DoomerFadeFrom", 1)));
        inside = in.getBooleanOr("DoomerInside", false);
        cigaretteExhausted = in.getBooleanOr("DoomerCigaretteExhausted", false);
        alcohol = Math.max(0, in.getIntOr("DoomerAlcohol", 0));
        blackout = Math.max(0, Math.min(Intoxication.END, in.getIntOr("DoomerBlackout", 0)));
        hangover = Math.max(0, in.getIntOr("DoomerHangover", 0));
        Identifier id = Identifier.tryParse(in.getStringOr("DoomerOrigin", "minecraft:overworld"));
        origin = id == null ? Level.OVERWORLD : ResourceKey.create(Registries.DIMENSION, id);
    }
}
