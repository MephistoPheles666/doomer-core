package hu.samuel.doomercore.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import hu.samuel.doomercore.DoomerCore;
import hu.samuel.doomercore.MirrorWorld;
import hu.samuel.doomercore.mixin.client.MusicAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class DoomerMusic {
    public static volatile float mix;
    private static Track track;
    private static Map<String, String> map;
    private static boolean wasActive;
    private static int retry;
    private static ResourceKey<Level> normalRealm;

    public static float normalGain() { return (float)Math.cos(mix * Math.PI / 2); }
    public static float doomerGain() { return (float)Math.sin(mix * Math.PI / 2); }

    private static void load(Minecraft mc) {
        if (map != null) return;
        try (var reader = new InputStreamReader(mc.getResourceManager().open(DoomerCore.id("music_map.json")), StandardCharsets.UTF_8)) {
            map = new Gson().fromJson(reader, new TypeToken<Map<String, String>>(){}.getType());
        } catch (Exception e) { DoomerCore.LOGGER.error("Could not load soundtrack map", e); map = Map.of(); }
    }

    public static void tick(Minecraft mc, float amount) {
        mix = Math.max(0, Math.min(1, amount));
        if (mix > 0) {
            load(mc);
            var music = mc.getMusicManager();
            var access = (MusicAccessor)music;
            SoundInstance normal = access.doomercore$currentMusic();
            var currentRealm = mc.level == null ? null : mc.level.dimension();
            var originalRealm = currentRealm == null ? null : MirrorWorld.originFor(currentRealm);
            var realm = originalRealm == null ? currentRealm : originalRealm;
            Music desired = mc.getSituationalMusic();
            boolean changedRealm = !Objects.equals(realm,normalRealm);
            if (desired != null && (normal == null || !mc.getSoundManager().isActive(normal)
                    || (changedRealm && !normal.getIdentifier().equals(desired.sound().value().location())))) {
                if (normal != null) mc.getSoundManager().stop(normal);
                normal = new BaseTrack(desired.sound().value());
                access.doomercore$setCurrentMusic(normal);
                access.doomercore$nextSongDelay(Integer.MAX_VALUE);
                mc.getSoundManager().play(normal);
            }
            normalRealm=realm;
            if (mix > .001F && (track == null || !mc.getSoundManager().isActive(track)) && retry-- <= 0) {
                String event = normal != null && normal.getSound() != null ? map.get(normal.getSound().getLocation().toString()) : null;
                if (event == null) {
                    List<String> choices = map.entrySet().stream().filter(e -> mc.level == null == e.getKey().contains("/menu/"))
                            .map(Map.Entry::getValue).distinct().toList();
                    if (!choices.isEmpty()) event = choices.get((int)(System.nanoTime() & 0x7fffffff) % choices.size());
                }
                if (event != null) {
                    track = new Track(DoomerCore.id(event));
                    mc.getSoundManager().play(track);
                    retry = 40;
                }
            }
            mc.getSoundManager().refreshCategoryVolume(SoundSource.MUSIC);
            wasActive = true;
        } else if (wasActive) {
            reset(mc);
        }
    }

    public static void reset(Minecraft mc) {
        if (track != null) mc.getSoundManager().stop(track);
        track = null; mix = 0; wasActive = false; retry = 0;normalRealm=null;
        mc.getSoundManager().refreshCategoryVolume(SoundSource.MUSIC);
    }

    public static final class Track extends AbstractTickableSoundInstance {
        Track(Identifier id) {
            super(SoundEvent.createVariableRangeEvent(id), SoundSource.MUSIC, RandomSource.create());
            relative = true; attenuation = SoundInstance.Attenuation.NONE; volume = 1;
        }
        @Override public float getVolume() { return doomerGain(); }
        @Override public boolean canStartSilent() { return true; }
        @Override public void tick() {}
    }

    private static final class BaseTrack extends AbstractTickableSoundInstance {
        BaseTrack(SoundEvent event) {
            super(event,SoundSource.MUSIC,RandomSource.create());
            relative=true;attenuation=SoundInstance.Attenuation.NONE;volume=1;
        }
        @Override public boolean canStartSilent() { return true; }
        @Override public void tick() {}
    }
}
