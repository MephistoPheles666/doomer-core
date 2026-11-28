package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Water bottles stack. The item is shared with every other potion, so this cannot be a property of the item:
 * the stack answers for itself according to what is inside.
 */
@Mixin(ItemStack.class)
public abstract class WaterBottleStackMixin {
    public int getMaxStackSize() {
        return DoomerCore.maxStackSize((ItemStack)(Object)this);
    }
}
