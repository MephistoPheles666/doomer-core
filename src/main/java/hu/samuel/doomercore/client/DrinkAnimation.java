package hu.samuel.doomercore.client;

import hu.samuel.doomercore.BeerItem;
import hu.samuel.doomercore.DoomerCore;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

/**
 * Drinking a beer: the bottle comes up to the lips, tips further with every gulp and goes down again.
 * Also the geometry of the third person grip, in model pixels; {@code side} is +1 for the left arm.
 */
public final class DrinkAnimation {
    private static final int RAISE = 7, LOWER_FROM = 27;
    /** Heights in the bottle model, in its own units around the centre at 8. */
    public static final float LIP = 14.6F - 8, GRIP = 4.8F - 8;
    /** Third person size of the bottle: model pixels per bottle unit. */
    public static final float SIZE = .52F;

    private static float ease(float t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    /** 0 while held as usual, 1 with the bottle at the lips. */
    public static float reach(float ticks) {
        if (ticks < RAISE) return ease(ticks / RAISE);
        return ticks < LOWER_FROM ? 1 : 1 - ease((ticks - LOWER_FROM) / (BeerItem.DRINK_TICKS - LOWER_FROM));
    }
    /** How far the bottom of the bottle has come up. */
    public static float tip(float ticks) { return ease((ticks - 4) / 20); }
    /** A short swell with each swallow, in time with its sound. */
    public static float gulp(float ticks) {
        if (ticks < BeerItem.FIRST_GULP || ticks >= BeerItem.LAST_GULP + BeerItem.GULP_EVERY) return 0;
        float wave = Mth.sin((ticks - BeerItem.FIRST_GULP) % BeerItem.GULP_EVERY / BeerItem.GULP_EVERY * Mth.PI);
        return wave * wave;
    }

    public static boolean drinking(LivingEntity entity) {
        return entity != null && entity.isUsingItem() && entity.getUseItem().is(DoomerCore.BEER);
    }
    public static boolean drinking(LocalPlayer player, InteractionHand hand) {
        return drinking(player) && player.getUsedItemHand() == hand;
    }

    // Both held points lie inside the fist, in the arm's own frame, so that the fingers close around the
    // bottle instead of the bottle resting on them.
    /** While carried. */
    public static Vector3f carried(int side) { return new Vector3f(side * 1.0F, 9.7F, -1.25F); }
    /** While drinking. */
    public static Vector3f hand(int side) { return new Vector3f(side * .9F, 9.2F, -1.6F); }
    /** How far the arm carrying a bottle is raised and turned in, so that the bottle is held out in front. */
    public static final float CARRY_RAISE = .62F, CARRY_TURN = .12F;
    public static Vector3f lips() { return new Vector3f(0, -1.75F, -4.1F); }
    /** From the lips to the bottom of the bottle, in the head frame, where -y is up. */
    public static Vector3f axis(int side, float tip, float gulp) {
        float angle = (16 + 30 * tip + 5 * gulp) * Mth.DEG_TO_RAD;
        // Out to the drinking hand's side, which leaves the face visible.
        return new Vector3f(side * .42F, -Mth.sin(angle), -Mth.cos(angle)).normalize();
    }
    /** Where the fingers must be, in the head frame, for the bottle to meet the lips. */
    public static Vector3f target(int side, float tip, float gulp) {
        return axis(side, tip, gulp).mul((LIP - GRIP) * SIZE).add(lips());
    }
}
