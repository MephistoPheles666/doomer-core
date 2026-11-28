package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.Tipsiness;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No hotbar, inventory, attacking or using while passed out. */
@Mixin(Minecraft.class)
public abstract class DownedKeysMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void doomercore$passedOut(CallbackInfo ci) {
        if (!Tipsiness.downed()) return;
        KeyMapping.releaseAll();
        ci.cancel();
    }
}
