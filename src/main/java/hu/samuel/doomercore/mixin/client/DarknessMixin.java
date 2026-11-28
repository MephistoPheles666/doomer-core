package hu.samuel.doomercore.mixin.client;

import com.mojang.blaze3d.platform.Window;
import hu.samuel.doomercore.client.Tipsiness;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** Blacking out covers everything drawn on screen. */
@Mixin(Gui.class)
public abstract class DarknessMixin {
    @Redirect(method = "extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;applyCursor(Lcom/mojang/blaze3d/platform/Window;)V"))
    private void doomercore$darkness(GuiGraphicsExtractor graphics, Window window) {
        Tipsiness.drawDarkness(graphics);
        graphics.applyCursor(window);
    }
}
