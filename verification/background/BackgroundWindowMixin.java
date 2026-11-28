package checks.background;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Test runs only: the window is never shown and can never take the focus. */
@Mixin(targets = {"com.mojang.renderpearl.backend.opengl.GlBackend", "com.mojang.renderpearl.backend.vulkan.VulkanBackend"})
public abstract class BackgroundWindowMixin {
    @ModifyArg(method = "createWindow", index = 3, at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/sdl/SDLVideo;SDL_CreateWindow(Ljava/lang/CharSequence;IIJ)J", remap = false))
    private long doomerchecks$hidden(long flags) {
        // SDL_WINDOW_HIDDEN | SDL_WINDOW_NOT_FOCUSABLE
        return flags | 0x8L | 0x80000000L;
    }
}
