package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.MenuPanorama;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(CubeMap.class)
public abstract class CubeMapMixin {
    @ModifyArg(method = "render", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureManager;getTexture(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/AbstractTexture;"))
    private Identifier doomercore$panorama(Identifier vanilla) { return MenuPanorama.texture(vanilla); }
}
