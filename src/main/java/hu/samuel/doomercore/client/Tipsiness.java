package hu.samuel.doomercore.client;

import hu.samuel.doomercore.Intoxication;
import hu.samuel.doomercore.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import org.joml.Vector3f;
import java.util.concurrent.ConcurrentHashMap;

/** What being drunk, passing out and the hangover look and feel like on the client. */
public final class Tipsiness {
    private record Booze(int alcohol, int blackout, int hangover) {}
    private static final ConcurrentHashMap<Integer, Booze> STATES = new ConcurrentHashMap<>();
    /** Eased strengths for the local player: stage 0 to 5, and hangover 0 to 1. */
    private static float drunk, sore;
    private static int clock;

    private static final float[] ROLL = {0, .5F, 1.1F, 2, 3.2F, 4.8F};
    private static final float[] STAGGER = {0, 0, 5, 12, 24, 36};

    public static void receive(Minecraft mc, Packets.Booze p) {
        if (p.alcohol() == 0 && p.blackout() == 0 && p.hangover() == 0) { STATES.remove(p.entityId()); return; }
        Booze before = STATES.put(p.entityId(), new Booze(p.alcohol(), p.blackout(), p.hangover()));
        if (mc.player != null && mc.player.getId() == p.entityId() && p.blackout() > 0 && (before == null || before.blackout() == 0)
                && mc.gui.screen() != null && !(mc.gui.screen() instanceof PauseScreen)) mc.gui.setScreen(null);
    }

    public static void reset() { STATES.clear(); drunk = sore = 0; }

    private static Booze own() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : STATES.get(player.getId());
    }

    public static void tick(Minecraft mc) {
        clock++;
        Booze b = own();
        float level = b == null ? 0 : Intoxication.stage(b.alcohol());
        float ache = b == null ? 0 : Math.min(1, b.hangover() / 200F);
        // While the screen is black the change of state needs no easing.
        boolean dark = b != null && b.blackout() >= Intoxication.FADE && b.blackout() <= Intoxication.WAKE + 2;
        drunk = dark ? level : Mth.approach(drunk, level, .025F);
        sore = dark ? ache : Mth.approach(sore, ache, .01F);
    }

    private static float partial() { return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false); }

    /** Ticks into a player's blackout, or 0 outside it. */
    public static float blackout(int id) {
        Booze b = STATES.get(id);
        return b == null || b.blackout() == 0 ? 0 : b.blackout() + partial();
    }

    public static boolean downed() { Booze b = own(); return b != null && b.blackout() > 0; }

    /** The doomer filter is gone by the time the eyes open again. */
    public static boolean passedOut() { Booze b = own(); return b != null && b.blackout() >= Intoxication.FADE; }

    public static int blurStep() { return Mth.clamp(Math.round(Math.max(drunk, sore * 1.75F) * 4), 0, 20); }

    public static float darkness() {
        Booze b = own();
        if (b == null || b.blackout() == 0) return 0;
        float t = b.blackout() + partial();
        if (t <= Intoxication.WAKE + 1) return ease(t / (Intoxication.FADE - 4));
        return 1 - ease((t - Intoxication.WAKE - 1) / Intoxication.FADE);
    }

    private static float ease(float t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    public static void drawDarkness(GuiGraphicsExtractor graphics) {
        float alpha = darkness();
        var screen = Minecraft.getInstance().gui.screen();
        // Menus stay usable; only the world, the HUD and the loading screen between dimensions go black.
        if (alpha <= 0 || screen != null && !(screen instanceof LevelLoadingScreen) && !(screen instanceof ProgressScreen)) return;
        graphics.nextStratum();
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), Math.round(alpha * 255) << 24);
    }

    private static float effectScale() { return Minecraft.getInstance().options.screenEffectScale().get().floatValue(); }

    private static float table(float[] values, float level) {
        int low = Math.min(values.length - 2, (int)level);
        return Mth.lerp(level - low, values[low], values[low + 1]);
    }

    /** Yaw, pitch and roll offsets of the unsteady view in degrees. */
    public static Vector3f sway(float partial) {
        if (drunk <= 0 && sore <= 0) return new Vector3f();
        float t = clock + partial, amount = table(ROLL, drunk);
        float roll = (Mth.sin(t * .047F) + .5F * Mth.sin(t * .021F + 1.3F)) * amount + Mth.sin(t * .058F) * 1.4F * sore;
        float yaw = Mth.sin(t * .029F + .7F) * amount * .3F + Mth.sin(t * .033F) * .35F * sore;
        float pitch = Mth.sin(t * .039F + 2.1F) * amount * .25F + Mth.sin(t * .047F + .9F) * .45F * sore;
        return new Vector3f(yaw, pitch, roll).mul(effectScale());
    }

    /** A slow queasy breathing of the field of view. */
    public static float breathing(float partial) {
        float strength = .018F * sore + .005F * Math.max(0, drunk - 2);
        return strength <= 0 ? 1 : 1 + Mth.sin((clock + partial) * .055F) * strength * effectScale();
    }

    /** Unsteady legs: walking drifts from side to side. */
    public static Vec2 stagger(Vec2 move) {
        if (drunk <= 1 || move.x == 0 && move.y == 0) return move;
        float angle = (Mth.sin(clock * .055F) + .4F * Mth.sin(clock * .13F + 2)) / 1.4F * table(STAGGER, drunk) * Mth.DEG_TO_RAD;
        float slow = 1 - .3F * Mth.clamp(drunk - 4, 0, 1), cos = Mth.cos(angle), sin = Mth.sin(angle);
        return new Vec2((move.x * cos - move.y * sin) * slow, (move.x * sin + move.y * cos) * slow);
    }

    public static void pose(HumanoidModel<?> model, int id) {
        float t = blackout(id);
        if (t <= 0) return;
        BlackoutPose p = BlackoutPose.at(t);
        float lie = p.lying(), leg = -(p.legs() - p.torso()) * Mth.DEG_TO_RAD;
        float arm = -p.arms() * Mth.DEG_TO_RAD, spread = p.spread() * Mth.DEG_TO_RAD;
        model.leftLeg.xRot = model.rightLeg.xRot = leg;
        model.leftLeg.yRot = model.rightLeg.yRot = 0;
        model.rightLeg.zRot = .09F * lie;
        model.leftLeg.zRot = -.09F * lie;
        model.rightArm.xRot = model.leftArm.xRot = arm;
        model.rightArm.yRot = model.leftArm.yRot = 0;
        model.rightArm.zRot = spread;
        model.leftArm.zRot = -spread;
        model.rightArm.yScale = model.leftArm.yScale = 1;
        model.head.xRot = .25F * (1 - lie);
        model.head.yRot = .55F * lie;
        model.head.zRot = .18F * lie;
        model.body.xRot = model.body.yRot = model.body.zRot = 0;
    }
}
