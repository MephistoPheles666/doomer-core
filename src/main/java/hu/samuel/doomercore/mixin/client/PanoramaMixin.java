package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.MenuPanorama;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Panorama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies to every menu that shows the panorama. Optional, like the other title cosmetics. */
@Mixin(Panorama.class)
public abstract class PanoramaMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), require = 0)
    private void doomercore$prepare(GuiGraphicsExtractor g, int width, int height, CallbackInfo ci) {
        MenuPanorama.prepare();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void doomercore$cover(GuiGraphicsExtractor g, int width, int height, CallbackInfo ci) {
        int alpha = Math.round(255 * MenuPanorama.darkness());
        if (alpha > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), alpha << 24);
    }
}
