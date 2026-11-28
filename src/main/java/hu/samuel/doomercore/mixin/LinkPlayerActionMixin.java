package hu.samuel.doomercore.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import hu.samuel.doomercore.WorldLink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Breaking, placing, using items and buckets. The whole method is wrapped: other mods cancel these early, and
 * an action that was begun must always end.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class LinkPlayerActionMixin {
    @WrapMethod(method = "destroyBlock")
    private boolean doomercore$destroy(BlockPos pos, Operation<Boolean> original) {
        WorldLink.beginAction();
        try { return original.call(pos); }
        finally { WorldLink.endAction(); }
    }

    @WrapMethod(method = "useItemOn")
    private InteractionResult doomercore$useOn(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
            BlockHitResult hit, Operation<InteractionResult> original) {
        WorldLink.beginAction();
        try { return original.call(player, level, stack, hand, hit); }
        finally { WorldLink.endAction(); }
    }

    @WrapMethod(method = "useItem")
    private InteractionResult doomercore$use(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
            Operation<InteractionResult> original) {
        WorldLink.beginAction();
        try { return original.call(player, level, stack, hand); }
        finally { WorldLink.endAction(); }
    }
}
