package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.DoomerMusic;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractSoundInstance.class)
public abstract class MusicVolumeMixin {
    @Inject(method = "getVolume", at = @At("RETURN"), cancellable = true)
    private void doomercore$normalGain(CallbackInfoReturnable<Float> cir) {
        AbstractSoundInstance self = (AbstractSoundInstance)(Object)this;
        if (self.getSource() == SoundSource.MUSIC && !(self instanceof DoomerMusic.Track))
            cir.setReturnValue(cir.getReturnValue() * DoomerMusic.normalGain());
    }
}
