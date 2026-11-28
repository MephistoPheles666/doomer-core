package hu.samuel.doomercore.client;

import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Geometry shared by the third person arm and the cigarette it holds, in model pixels. The cigarette is
 * always pinned to a point on the hand; the arm is solved so that its filter then meets the lips.
 * {@code side} is +1 for the left arm and -1 for the right arm.
 */
public final class CigaretteGrip {
    public static final float LENGTH = 4.2F;
    private static final float CARRY_BEHIND = .2F, SMOKE_BEHIND = .62F;

    /** The held point in the arm's own frame, as translateToHand leaves it. */
    public static Vector3f hand(int side, float reach, float length) {
        // Carried, the point is inside the fist (whose front is at -2), so the cigarette comes out between the
        // fingers. A short stub is pinched further out, to keep at least a pixel of it in sight. While smoking
        // the fingers reach a little past the front, so the hand stays under the chin and the face stays visible.
        float inside = Math.min(-1.25F, -3.1F + (length - behind(0, length)) * LENGTH);
        return new Vector3f(side * .1F, 9.35F, inside).lerp(smoking(side), reach);
    }
    private static Vector3f smoking(int side) { return new Vector3f(side * .1F, 8.6F, -2.35F); }

    /** What is left of the cigarette, as a share of a fresh one; matches the models of tools/ItemModels.py. */
    public static float lengthShare(float burnt) { return 1 - 9.3F / 14 * Mth.clamp(burnt, 0, 1); }
    /** Share of a fresh cigarette between the filter end and the fingers, which move back as it burns down. */
    public static float behind(float reach, float length) {
        return Math.min(Mth.lerp(reach, CARRY_BEHIND, SMOKE_BEHIND), length - .14F);
    }

    /** From filter to ember while carried, in the arm frame. */
    public static Vector3f carryAxis() { return new Vector3f(0, .22F, -1).normalize(); }
    /** From filter to ember at the lips, in the head frame. */
    public static Vector3f mouthAxis(int side) { return new Vector3f(side * -.12F, .17F, -.98F).normalize(); }
    public static Vector3f lips(int side) { return new Vector3f(side * .35F, -1.65F, -4.4F); }

    /** Where the fingers must be, in the head frame, for the filter to touch the lips. */
    public static Vector3f target(int side, float length) { return mouthAxis(side).mul(behind(1, length) * LENGTH).add(lips(side)); }

    /** Fills in the arm rotation that puts the smoking grip on the target and returns the arm stretch. */
    public static float solveArm(int side, Vector3f shoulder, Vector3f target, Quaternionf rotation) {
        return solveArm(smoking(side), shoulder, target, rotation);
    }

    /** The same for any held point {@code grip} of the arm, which is overwritten. */
    public static float solveArm(Vector3f grip, Vector3f shoulder, Vector3f target, Quaternionf rotation) {
        Vector3f wanted = new Vector3f(target).sub(shoulder);
        float along = wanted.lengthSquared() - grip.x * grip.x - grip.z * grip.z;
        float stretch = Mth.clamp((float)Math.sqrt(Math.max(0, along)) / grip.y, .75F, 1.06F);
        grip.y *= stretch;
        // Start from a forward raise so the shortest turn to the target never twists the sleeve.
        Quaternionf raised = new Quaternionf().rotationX(-1.62F);
        Vector3f from = raised.transform(grip, new Vector3f()).normalize();
        rotation.rotationTo(from, wanted.normalize()).mul(raised);
        return stretch;
    }
}
