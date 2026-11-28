package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.level.portal.TeleportTransition;

@Mixin(ServerPlayer.class)
public abstract class PlayerSessionMixin implements SessionAccess {
    @Unique private final Session doomercore$session = new Session();
    public Session doomercore$session() { return doomercore$session; }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void doomercore$load(ValueInput in, CallbackInfo ci) { doomercore$session.load(in); }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void doomercore$save(ValueOutput out, CallbackInfo ci) { doomercore$session.save(out); }
    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void doomercore$restore(ServerPlayer previous, boolean keepEverything, CallbackInfo ci) {
        if (keepEverything) Intoxication.copy(DoomerCore.session(previous), doomercore$session);
    }
    @Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;", at = @At("RETURN"))
    private void doomercore$travel(TeleportTransition transition, CallbackInfoReturnable<ServerPlayer> ci) {
        ServerPlayer player = (ServerPlayer)(Object)this;
        if (ci.getReturnValue() == null) return;
        Session session = doomercore$session;
        var origin = MirrorWorld.originFor(player.level().dimension());
        session.inside = origin != null;
        session.origin = origin == null ? player.level().dimension() : origin;
        DoomerCore.sync(player);
    }
}
