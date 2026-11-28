package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.MenuBranding;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.SplashRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SplashRenderer.class)
public abstract class SplashBrandingMixin {
    @ModifyArg(method = "extractRenderState", require = 0, index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/ActiveTextCollector$Parameters;withOpacity(F)Lnet/minecraft/client/gui/ActiveTextCollector$Parameters;"))
    private float doomercore$fadeVanillaSplash(float opacity) { return opacity * MenuBranding.vanillaOpacity(); }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void doomercore$quote(GuiGraphicsExtractor g, int width, Font font, float alpha, CallbackInfo ci) {
        if (MenuBranding.vanillaOpacity() > 0) return;
        MenuBranding.splash(g, width, font, alpha);
        ci.cancel();
    }
}
