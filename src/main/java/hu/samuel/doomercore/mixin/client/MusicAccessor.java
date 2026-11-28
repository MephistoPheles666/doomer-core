package hu.samuel.doomercore.mixin.client;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MusicManager.class)
public interface MusicAccessor {
    @Accessor("currentMusic") SoundInstance doomercore$currentMusic();
    @Accessor("currentMusic") void doomercore$setCurrentMusic(SoundInstance sound);
    @Accessor("nextSongDelay") void doomercore$nextSongDelay(int delay);
}
