package hu.samuel.doomercore.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import hu.samuel.doomercore.UnderSnow;
import hu.samuel.doomercore.client.SnowAim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class UnderSnowDigMixin {
    @Shadow @Final private Minecraft minecraft;
    /** Whether the digging in progress was begun on snow. */
    @Unique private boolean doomercore$begunOnSnow;

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void doomercore$begin(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (SnowAim.spared(minecraft, pos)) cir.setReturnValue(false);
        else doomercore$begunOnSnow = SnowAim.update(minecraft, pos);
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void doomercore$go(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (SnowAim.spared(minecraft, pos)) cir.setReturnValue(false);
        else SnowAim.update(minecraft, pos);
    }

    /** Moving from the snow to what stands in it, or back, starts over. */
    @ModifyReturnValue(method = "sameDestroyTarget", at = @At("RETURN"))
    private boolean doomercore$samePart(boolean same, BlockPos pos) {
        return same && doomercore$begunOnSnow == UnderSnow.aimedAt(minecraft.player, pos);
    }

    @WrapMethod(method = "destroyBlock")
    private boolean doomercore$snowOnly(BlockPos pos, Operation<Boolean> original) {
        return UnderSnow.aimedAt(minecraft.player, pos) ? SnowAim.dig(minecraft, pos) : original.call(pos);
    }
}
