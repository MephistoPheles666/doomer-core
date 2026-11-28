package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.Intoxication;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Water and milk ease a hangover. */
@Mixin(ItemStack.class)
public abstract class HydrationMixin {
    @Inject(method = "finishUsingItem", at = @At("HEAD"))
    private void doomercore$hydrate(Level level, LivingEntity entity, CallbackInfoReturnable<ItemStack> cir) {
        if (entity instanceof ServerPlayer player && Intoxication.hydrates((ItemStack)(Object)this)) Intoxication.hydrate(player);
    }
}
