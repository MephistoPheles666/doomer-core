package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.Tipsiness;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class DrunkStepsMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void doomercore$stagger(CallbackInfo ci) {
        if (Tipsiness.downed()) {
            keyPresses = Input.EMPTY;
            moveVector = Vec2.ZERO;
        } else moveVector = Tipsiness.stagger(moveVector);
    }
}
