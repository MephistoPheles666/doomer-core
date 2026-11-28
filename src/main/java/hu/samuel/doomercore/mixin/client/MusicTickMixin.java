package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.DoomerClient;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicManager.class)
public abstract class MusicTickMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void doomercore$keepMusic(CallbackInfo ci) { if (DoomerClient.musicOverride) ci.cancel(); }
    @Inject(method = "stopPlaying()V", at = @At("HEAD"), cancellable = true)
    private void doomercore$travel(CallbackInfo ci) { if (DoomerClient.keepMusicDuringTravel()) ci.cancel(); }
}
