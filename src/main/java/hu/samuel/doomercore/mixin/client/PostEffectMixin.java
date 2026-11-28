package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.DoomerCore;
import hu.samuel.doomercore.client.DoomerClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class PostEffectMixin {
    @Inject(method = "update", at = @At("TAIL"))
    private void doomercore$filter(DeltaTracker tracker, CallbackInfo ci) {
        int step = Math.min(50, Math.round(DoomerClient.strength * 50));
        if (step > 0) ((GameRenderer)(Object)this).getRequestedPostEffects().add(DoomerCore.id("fade_" + step));
        int blur = hu.samuel.doomercore.client.Tipsiness.blurStep();
        if (blur > 0) ((GameRenderer)(Object)this).getRequestedPostEffects().add(DoomerCore.id("tipsy_" + blur));
    }
}
