package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.DoomerClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(Minecraft.class)
public abstract class TravelSoundMixin {
    @Redirect(method = "updateLevelInEngines(Lnet/minecraft/client/multiplayer/ClientLevel;Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/SoundManager;stop()V"))
    private void doomercore$keepSoundtrack(SoundManager sounds, ClientLevel level, boolean stopSound) {
        if (level == null || !DoomerClient.keepMusicDuringTravel()) { sounds.stop();return; }
        for (SoundSource source : SoundSource.values()) if (source != SoundSource.MUSIC) sounds.stop((Identifier)null,source);
    }
}
