package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** A burning cigarette feeds nobody, it only slows how fast hunger sets in. */
@Mixin(Player.class)
public abstract class AppetiteMixin {
    @ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
    private float doomercore$appetite(float amount) {
        return (Object)this instanceof ServerPlayer player ? amount * DoomerCore.appetite(player) : amount;
    }
}
