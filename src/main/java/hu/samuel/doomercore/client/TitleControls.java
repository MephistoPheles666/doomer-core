package hu.samuel.doomercore.client;

import hu.samuel.doomercore.DoomerCore;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public final class TitleControls {
    private static final Map<Screen, PreviewButton> BUTTONS = new WeakHashMap<>();

    public static void install(Screen screen) {
        PreviewButton button = new PreviewButton();
        BUTTONS.put(screen, button);
        Screens.getWidgets(screen).add(button);
        layout(screen);
        ScreenEvents.beforeExtract(screen).register((s, g, x, y, dt) -> layout(s));
        ScreenEvents.afterBackground(screen).register((s, g, x, y, dt) -> MenuAtmosphere.background(g));
        ScreenEvents.afterForeground(screen).register((s, g, x, y, dt) -> MenuAtmosphere.foreground(g));
    }

    public static PreviewButton button(Screen screen) { return BUTTONS.get(screen); }

    public static void layout(Screen screen) {
        PreviewButton button = BUTTONS.get(screen);
        if (button == null) return;
        boolean active = DoomerClient.menuEnd > System.currentTimeMillis();
        button.setMessage(Component.translatable(active ? "button.doomercore.extend" : "button.doomercore.light"));
        int minimum = Minecraft.getInstance().font.width(button.getMessage()) + 14;
        int sideSpace = (screen.width - 200) / 2 - 12;
        int width = Math.min(150, Math.max(minimum, sideSpace));
        Position placement = find(screen, button, width);
        button.compact = placement == null;
        if (placement == null) placement = find(screen, button, 24);
        button.visible = placement != null;
        if (placement != null) button.setRectangle(placement.width, 20, placement.x, placement.y);
    }

    private static Position find(Screen screen, AbstractWidget own, int width) {
        List<AbstractWidget> widgets = Screens.getWidgets(screen);
        Set<Integer> xs = new LinkedHashSet<>(List.of(screen.width - width - 8, 8, (screen.width - width) / 2));
        Set<Integer> ys = new LinkedHashSet<>(List.of(screen.height - 54, screen.height - 46, 82));
        for (AbstractWidget widget : widgets) if (widget != own && widget.visible) {
            xs.add(widget.getX() + widget.getWidth() + 6);
            xs.add(widget.getX() - width - 6);
            ys.add(widget.getY());
            ys.add(widget.getY() + widget.getHeight() + 6);
            ys.add(widget.getY() - 26);
        }
        Position best = null;
        double score = Double.MAX_VALUE;
        for (int y : ys) for (int x : xs) {
            if (x < 6 || x + width > screen.width - 6 || y < 80 || y + 20 > screen.height - 20) continue;
            boolean clear = true;
            for (AbstractWidget widget : widgets) if (widget != own && widget.visible
                    && intersects(x, y, width, 20, widget)) { clear = false; break; }
            double distance = Math.abs(y - (screen.height - 54)) + Math.abs(x - (screen.width - width - 8)) * .35;
            if (clear && distance < score) { best = new Position(x, y, width); score = distance; }
        }
        return best;
    }

    public static boolean intersects(int x, int y, int w, int h, AbstractWidget other) {
        return x < other.getX() + other.getWidth() + 4 && x + w + 4 > other.getX()
                && y < other.getY() + other.getHeight() + 4 && y + h + 4 > other.getY();
    }

    private record Position(int x, int y, int width) {}

    public static final class PreviewButton extends Button {
        public boolean compact;
        private PreviewButton() {
            super(0, 0, 150, 20, Component.translatable("button.doomercore.light"),
                    b -> DoomerClient.lightMenu(), DEFAULT_NARRATION);
            setTooltip(Tooltip.create(Component.translatable("tooltip.doomercore.preview")));
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            extractDefaultSprite(g);
            if (compact) g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                    DoomerCore.id("textures/item/cigarette.png"), getX()+(getWidth()-16)/2,getY()+2,
                    0F,0F,16,16,16,16,((int)(alpha*255)<<24)|0xffffff);
            else g.centeredText(Minecraft.getInstance().font, getMessage(), getX()+getWidth()/2,
                    getY()+(getHeight()-8)/2, ((int)(alpha*255)<<24) | (active ? 0xffffff : 0xa0a0a0));
        }
    }
}
