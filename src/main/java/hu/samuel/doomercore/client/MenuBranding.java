package hu.samuel.doomercore.client;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import java.io.IOException;
import java.util.*;

/** Title branding while the menu cigarette burns: Doomer Edition lettering and red melancholic splashes. */
public final class MenuBranding {
    private static final int SPLASH_RED = 0xe0342e;
    private static final int WRAP_WIDTH = 220;
    private static final Random RANDOM = new Random();
    private static List<Quote> quotes;
    private static Quote current;
    /** Set only when a replacement is really drawn, so checks notice a mixin that stopped applying. */
    public static boolean drewEdition, drewQuote;

    public record Quote(String text, String author) {}

    /** Vanilla branding leaves in the first half of the fade and ours arrives in the second. */
    public static float vanillaOpacity() { return Mth.clamp(1 - 2 * DoomerClient.menuStrength(), 0, 1); }
    public static float doomerOpacity() { return Mth.clamp(2 * DoomerClient.menuStrength() - 1, 0, 1); }

    public static int fadeVanilla(int color) {
        return Math.round((color >>> 24) * vanillaOpacity()) << 24 | color & 0xffffff;
    }

    public static void edition(GuiGraphicsExtractor g, int screenWidth, int logoY, float alpha) {
        int opacity = Math.round(255 * alpha * doomerOpacity());
        if (opacity <= 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, DoomerCore.id("textures/gui/doomer_edition.png"),
                screenWidth / 2 - 80, logoY + 37, 0F, 0F, 160, 14, 160, 16, opacity << 24 | 0xffffff);
        drewEdition = true;
    }

    public static void newQuote() { current = null; }

    public static List<Quote> quotes() {
        if (quotes != null) return quotes;
        List<Quote> loaded = new ArrayList<>();
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(DoomerCore.id("texts/doomer_splashes.txt"))) {
            reader.lines().map(line -> line.split("\\|")).filter(parts -> parts.length == 2)
                    .forEach(parts -> loaded.add(new Quote(parts[0], parts[1])));
        } catch (IOException error) {
            DoomerCore.LOGGER.warn("Could not load the Doomer-core splash quotes", error);
        }
        return quotes = List.copyOf(loaded);
    }

    public static void splash(GuiGraphicsExtractor g, int screenWidth, Font font, float alpha) {
        int opacity = Math.round(255 * alpha * doomerOpacity());
        if (opacity < 4 || quotes().isEmpty()) return;
        if (current == null) current = quotes().get(RANDOM.nextInt(quotes().size()));
        List<FormattedCharSequence> lines = new ArrayList<>(font.split(Component.literal(current.text()), WRAP_WIDTH));
        lines.add(Component.literal("- " + current.author()).getVisualOrderText());
        int widest = lines.stream().mapToInt(font::width).max().orElse(1);
        // Same anchor, tilt and heartbeat as the vanilla splash.
        float pulse = 1.8F - Math.abs(Mth.sin(Util.getMillis() % 1000L / 1000F * Mth.TWO_PI) * .1F);
        float scale = Math.min(1.1F, 180F / (widest + 32)) * pulse / 1.8F;
        g.pose().pushMatrix();
        g.pose().translate(screenWidth / 2F + 123, 69);
        g.pose().rotate(-.34906584F);
        g.pose().scale(scale, scale);
        int y = -lines.size() * 5;
        for (FormattedCharSequence line : lines) {
            g.text(font, line, -font.width(line) / 2, y, opacity << 24 | SPLASH_RED);
            y += 10;
        }
        g.pose().popMatrix();
        drewQuote = true;
    }
}
