package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.saveddata.WeatherData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ReflectionWeatherMixin {
    @Inject(method = "getWeatherData", at = @At("HEAD"), cancellable = true)
    private void doomercore$weather(CallbackInfoReturnable<WeatherData> ci) {
        ServerLevel level = (ServerLevel)(Object)this;
        if (MirrorWorld.isShadow(level)) ci.setReturnValue(level.getDataStorage().computeIfAbsent(WeatherData.TYPE));
    }

    @Redirect(method = "advanceWeatherCycle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastAll(Lnet/minecraft/network/protocol/Packet;)V"))
    private void doomercore$localWeather(PlayerList players, Packet<?> packet) {
        players.broadcastAll(packet, ((ServerLevel)(Object)this).dimension());
    }
}
