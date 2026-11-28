package hu.samuel.doomercore.client;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

public final class MenuAtmosphere {
    private static final int PUFFS = 34;

    public static void background(GuiGraphicsExtractor g) {
        float s = DoomerClient.menuStrength();
        if (s <= 0) return;
        int w = g.guiWidth(), h = g.guiHeight();
        // The turning panorama underneath is already graded; only keep text readable over it.
        g.fill(0, 0, w, h, ((int)(s * 28) << 24) | 0x0b1014);
        g.fillGradient(0, 0, w, h/3, ((int)(s * 70) << 24), 0);
        g.fillGradient(0, h*2/3, w, h, 0, ((int)(s * 110) << 24));
        long time = System.currentTimeMillis();
        for (int i = 0; i < 100; i++) {
            int x = (int)((i * 97L + Math.sin(time / 2200.0 + i) * 11 + w) % w);
            int y = (int)((i * 67L + time / (15 + i % 8)) % h);
            g.fill(x, y, x+1+(i%4==0?1:0), y+2, ((int)(s * (85+i%90)) << 24) | 0xc9d2d5);
        }
        if (time < DoomerClient.menuEnd) drawHand(g);
    }
    public static void foreground(GuiGraphicsExtractor g) {
        if (DoomerClient.menuStrength() <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        int seconds = (int)Math.max(0, (DoomerClient.menuEnd - System.currentTimeMillis() + 999) / 1000);
        g.text(mc.font, "Doomer-core  " + seconds/60 + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds%60), 12, 12, 0xffbdc5c7);
        // Drawn over the widgets, otherwise the buttons hide the whole cloud.
        if (System.currentTimeMillis() < DoomerClient.menuEnd) drawSmoke(g);
    }

    /** Ticks since the latest cigarette was lit in the menu. */
    private static float smokeTime() { return (System.currentTimeMillis() - DoomerClient.menuIgnite) / 50F; }

    private static void drawHand(GuiGraphicsExtractor g) {
        float burn = smokeTime();
        float reach = SmokingAnimation.reach(burn);
        int w = g.guiWidth(), h = g.guiHeight();
        int handX = (int)(w * .2 + reach * w * .2), handY = (int)(h + 14 - reach * 65);
        if (reach > .01) {
            g.fill(handX-15,handY+8,handX+22,h,0xff343a39);
            g.fill(handX-12,handY,handX+15,handY+17,0xff998e7f);
            g.fill(handX-9,handY+1,handX+12,handY+5,0xffb2a491);
            g.pose().pushMatrix();
            g.pose().translate(handX+8,handY+3);
            g.pose().rotate(.48F);
            g.fill(-2,-32,2,-5,0xffe2ded0);
            g.fill(-2,-5,2,3,0xffb18449);
            g.fill(-2,-34,2,-32,0xff938d82);
            g.fill(1,-32,2,-31,0xffb86439);
            g.pose().popMatrix();
            if (burn<34) {
                int x=handX+46;g.fill(x,handY+8,x+10,handY+27,0xff6a6e6b);g.fill(x+2,handY,x+7,handY+9,0xffeab66d);
            }
        }
    }

    /** The smoker's own breath: it rises from below the screen, spreads, curls and erodes away. */
    private static void drawSmoke(GuiGraphicsExtractor g) {
        int smoke = (int)smokeTime();
        if (smoke < 0) return;
        // The same 30 second rhythm as in game; the cloud outlives the breath itself.
        float sinceExhale = smokeTime() % SmokingAnimation.PUFF_INTERVAL - SmokingAnimation.EXHALE_START;
        if (sinceExhale < 0) return;
        int cycle = smoke / SmokingAnimation.PUFF_INTERVAL;
        float unit = g.guiHeight() / 270F;
        for (int i = 0; i < PUFFS; i++) {
            float born = i * (float)SmokingAnimation.EXHALE_TICKS / PUFFS;
            float age = sinceExhale - born;
            float a = random(i, cycle, 1), b = random(i, cycle, 2), c = random(i, cycle, 3);
            float life = 60 + 40 * a;
            if (age < 0 || age >= life) continue;
            float progress = age / life, rest = 1 - progress;
            float force = 1 - .45F * born / SmokingAnimation.EXHALE_TICKS;
            float x = g.guiWidth() * .47F + (b - .5F) * unit * (20 + 200 * (1 - (float)Math.exp(-age / 34)))
                    + (float)Math.sin(age * .085 + c * 6.283) * unit * 9 * progress;
            float y = g.guiHeight() + unit * 6 - unit * (135 * force * (.7F + .5F * c) * (1 - (float)Math.exp(-age / 17)) + .55F * age);
            int size = Math.max(2, Math.round(unit * (26 + (.75F + .5F * b) * 96 * (1 - rest * rest))));
            int opacity = Math.round(255 * .55F * Math.min(1, age / 6) * (float)Math.pow(rest, 1.15));
            if (opacity < 3) continue;
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            g.pose().rotate(a * 6.283F + age * (c > .5F ? .008F : -.008F));
            g.blit(RenderPipelines.GUI_TEXTURED, DoomerCore.id("textures/particle/cigarette_smoke_" + Math.min(7, (int)(progress * 8)) + ".png"),
                    -size / 2, -size / 2, 0F, 0F, size, size, size, size, opacity << 24 | 0xe6ebee);
            g.pose().popMatrix();
        }
    }

    /** Stable per puff, so the cloud does not jitter between frames. */
    private static float random(int puff, int cycle, int salt) {
        int h = puff * 374761393 + cycle * 668265263 + salt * 1442695041;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xffff) / 65535F;
    }
}
