package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.MenuBranding;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmetic and optional (require = 0): another title screen mod must never stop the game from starting. */
@Mixin(LogoRenderer.class)
public abstract class LogoBrandingMixin {
    @Shadow @Final private boolean keepLogoThroughFade;

    @ModifyArg(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IFI)V", require = 0, index = 10,
            at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIII)V"))
    private int doomercore$fadeJavaEdition(int color) { return MenuBranding.fadeVanilla(color); }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IFI)V", at = @At("TAIL"), require = 0)
    private void doomercore$doomerEdition(GuiGraphicsExtractor g, int width, float alpha, int y, CallbackInfo ci) {
        MenuBranding.edition(g, width, y, keepLogoThroughFade ? 1 : alpha);
    }
}
