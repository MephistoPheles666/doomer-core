package panorama;

import hu.samuel.doomercore.*;
import hu.samuel.doomercore.client.DoomerClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.*;
import java.io.File;
import java.util.*;

/**
 * Developer tool: builds each scene in the snowy reflection and saves it with the game's own
 * panorama capture. ./gradlew -Ppanorama runPanorama [-PpanoramaScenes=1,5]
 */
public final class PanoramaStudio implements ClientModInitializer {
    private static final int MIN_SETTLE = 140, MAX_SETTLE = 1200;
    private final List<Scenes.Scene> scenes = Scenes.all();
    private final Deque<Integer> queue = new ArrayDeque<>();
    private int stage, ticks, quiet, current;
    private volatile Scenes.Shot shot;
    private volatile Throwable failure;

    @Override public void onInitializeClient() {
        String only = System.getProperty("panorama.scenes", "");
        if (only.isBlank()) for (int i = 1; i <= scenes.size(); i++) queue.add(i);
        else for (String part : only.split(",")) queue.add(Integer.parseInt(part.trim()));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try { tick(mc); }
            catch (Throwable error) { error.printStackTrace(); System.out.println("PANORAMA FAILED"); mc.stop(); }
        });
    }

    private void tick(Minecraft mc) throws Throwable {
        if (failure != null) {
            // One bad location must not lose the remaining scenes.
            failure.printStackTrace();
            System.out.println("PANORAMA SKIPPED " + current + ": " + failure);
            failure = null; stage = 2; ticks = 0;
        }
        ticks++;
        if (stage == 0) {
            if (mc.gui.screen() instanceof TitleScreen && ticks > 20) {
                String id = "panorama-" + System.currentTimeMillis();
                mc.createWorldOpenFlows().createFreshLevel(id, new LevelSettings(id, GameType.SPECTATOR,
                                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT),
                        new net.minecraft.world.level.levelgen.WorldOptions(Long.getLong("panorama.seed", 20261128L), true, false),
                        registries -> registries.lookupOrThrow(Registries.WORLD_PRESET)
                                .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL).value().createWorldDimensions(),
                        mc.gui.screen());
                stage = 1; ticks = 0;
            }
            return;
        }
        if (mc.player == null || mc.level == null) return;
        // The filter and falling flakes must not be baked in: the faces are graded offline
        // and the menu animates its own snow over the turning panorama.
        DoomerClient.strength = 0;
        mc.level.setRainLevel(0);
        mc.level.setThunderLevel(0);
        if (stage == 1 && ticks > 100) { stage = 2; ticks = 0; mc.gui.setScreen(null); }
        else if (stage == 2 && ticks > 5) {
            if (queue.isEmpty()) { System.out.println("PANORAMA DONE"); stage = 9; mc.stop(); return; }
            current = queue.poll();
            shot = null;
            Scenes.Scene scene = scenes.get(current - 1);
            System.out.println("PANORAMA PREPARE " + current + " " + scene.name());
            var server = mc.getSingleplayerServer();
            var id = mc.player.getUUID();
            server.execute(() -> {
                try { prepare(server.getPlayerList().getPlayer(id), scene); }
                catch (Throwable error) { failure = error; }
            });
            stage = 3; ticks = 0; quiet = 0;
        } else if (stage == 3 && shot != null) {
            // Look all around while waiting so every direction gets its sections compiled.
            mc.player.setYRot(shot.yaw() + (ticks / 12 % 4) * 90);
            mc.player.setXRot(ticks / 48 % 3 == 2 ? 60 : 0);
            quiet = mc.levelRenderer.hasRenderedAllSections() ? quiet + 1 : 0;
            if ((ticks > MIN_SETTLE && quiet > 40) || ticks > MAX_SETTLE) {
                System.out.println("PANORAMA SHOOT " + current + " after " + ticks + " ticks, settled=" + (quiet > 40));
                mc.player.setPos(shot.x(), shot.y(), shot.z());
                mc.player.setYRot(shot.yaw()); mc.player.setXRot(0);
                File folder = new File(mc.gameDirectory, "raw/" + String.format(Locale.ROOT, "%02d", current));
                deleteScreenshots(folder);
                new File(folder, "screenshots").mkdirs();
                mc.grabPanoramixScreenshot(folder);
                stage = 4; ticks = 0;
            }
        } else if (stage == 4 && ticks > 40) { stage = 2; ticks = 0; }
    }

    private static void deleteScreenshots(File folder) {
        File[] old = new File(folder, "screenshots").listFiles();
        if (old != null) for (File file : old) file.delete();
    }

    private void prepare(ServerPlayer player, Scenes.Scene scene) {
        var server = player.level().getServer();
        ServerLevel source = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        BlockPos target = scene.locate().find(source);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) mirror.getChunk((target.getX() >> 4) + x, (target.getZ() >> 4) + z);
        Scenes.Shot result = scene.compose().compose(mirror, target, 413 + current);
        mirror.clockManager().setTotalTicks(mirror.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK)
                .getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD), 24000L * 3 + scene.time());
        // Keep an endless session so the reflection does not send the camera home.
        Session session = DoomerCore.session(player);
        session.remaining = 10_000_000; session.age = Session.TRANSITION; session.fadeOut = 0;
        session.inside = true; session.cigaretteExhausted = true; session.origin = source.dimension();
        player.setGameMode(GameType.SPECTATOR);
        player.addEffect(new MobEffectInstance(DoomerCore.DOOMER, MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(mirror, result.x(), result.y(), result.z(), Set.of(), result.yaw(), 0, true);
        System.out.println("PANORAMA PLACED " + current + " at " + BlockPos.containing(result.x(), result.y(), result.z()));
        shot = result;
    }
}
