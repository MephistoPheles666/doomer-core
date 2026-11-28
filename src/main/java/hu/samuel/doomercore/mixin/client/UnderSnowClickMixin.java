package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.SnowAim;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class UnderSnowClickMixin {
    @Inject(method = "startAttack", at = @At("HEAD"))
    private void doomercore$newPress(CallbackInfoReturnable<Boolean> cir) { SnowAim.newPress(); }
}
