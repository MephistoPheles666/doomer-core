package hu.samuel.doomercore.client;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import java.util.*;

/**
 * Rolling doomer panoramas replace the title panorama while the menu cigarette burns. The game's own
 * cube map keeps drawing them, so the Panorama Scroll Speed option still applies. A short fade to
 * black hides every swap. Only the visible panorama is kept in video memory.
 */
public final class MenuPanorama {
    public static final int COUNT = 20;
    public static final long SLIDE_MILLIS = 30_000;
    private static final long DIP_MILLIS = 1_200;
    private static final List<Integer> order = new ArrayList<>();
    private static Identifier loaded;
    /** Set only when the cube map really draws a replacement, so checks notice a lost mixin. */
    public static boolean drewPanorama;

    public static Identifier id(int number) {
        return DoomerCore.id(String.format(Locale.ROOT, "textures/gui/panorama/%02d/panorama", number));
    }

    /** Each new session uses a fresh order; none repeats before all have been shown. */
    static void shuffle() {
        order.clear();
        for (int number = 1; number <= COUNT; number++) order.add(number);
        Collections.shuffle(order);
    }

    /** Loads what should be visible. Runs while the frame is extracted, never inside a render pass. */
    public static void prepare() {
        if (DoomerClient.menuStrength() < .5F) { release(); return; }
        if (order.isEmpty()) shuffle();
        long elapsed = Math.max(0, System.currentTimeMillis() - DoomerClient.menuStart);
        Identifier wanted = id(order.get((int)(elapsed / SLIDE_MILLIS % COUNT)));
        if (wanted.equals(loaded)) return;
        Minecraft.getInstance().getTextureManager().registerAndLoad(wanted, new CubeMapTexture(wanted));
        release();
        loaded = wanted;
    }

    static void release() {
        if (loaded == null) return;
        Minecraft.getInstance().getTextureManager().release(loaded);
        loaded = null;
    }

    public static Identifier shown() { return loaded; }

    public static Identifier texture(Identifier vanilla) {
        if (loaded == null) return vanilla;
        drewPanorama = true;
        return loaded;
    }

    /** Opacity of the black cover: vanilla to doomer, panorama to panorama, and back. */
    public static float darkness() {
        float strength = DoomerClient.menuStrength();
        if (strength <= 0) return 0;
        float dark = 1 - Math.abs(2 * strength - 1);
        if (strength >= .5F) {
            long elapsed = System.currentTimeMillis() - DoomerClient.menuStart;
            long into = elapsed % SLIDE_MILLIS;
            long distance = SLIDE_MILLIS - into;
            if (elapsed >= SLIDE_MILLIS) distance = Math.min(distance, into);
            dark = Math.max(dark, 1 - distance / (float)DIP_MILLIS);
        }
        return Mth.clamp(dark, 0, 1);
    }
}
