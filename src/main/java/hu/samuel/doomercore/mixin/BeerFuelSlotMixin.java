package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The left slot of the brewing stand also takes the wood that beer is brewed over. */
@Mixin(targets = "net.minecraft.world.inventory.BrewingStandMenu$FuelSlot")
public abstract class BeerFuelSlotMixin {
    @Inject(method = "mayPlaceItem", at = @At("HEAD"), cancellable = true)
    private static void doomercore$wood(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack.is(DoomerCore.BEER_FUEL)) cir.setReturnValue(true);
    }
}
