package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.WorldLink;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Outer island gateways and the ground they create. */
@Mixin(TheEndGatewayBlockEntity.class)
public abstract class LinkGatewayMixin {
    @Inject(method = "spawnGatewayPortal", at = @At("HEAD"))
    private static void doomercore$beginPortal(CallbackInfo ci) { WorldLink.beginAction(); }
    @Inject(method = "spawnGatewayPortal", at = @At("RETURN"))
    private static void doomercore$endPortal(CallbackInfo ci) { WorldLink.endAction(); }

    @Inject(method = "findOrCreateValidTeleportPos", at = @At("HEAD"))
    private static void doomercore$beginExit(CallbackInfoReturnable<?> cir) { WorldLink.beginAction(); }
    @Inject(method = "findOrCreateValidTeleportPos", at = @At("RETURN"))
    private static void doomercore$endExit(CallbackInfoReturnable<?> cir) { WorldLink.endAction(); }
}
