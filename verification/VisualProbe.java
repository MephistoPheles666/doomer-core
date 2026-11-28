package checks;

import hu.samuel.doomercore.*;
import hu.samuel.doomercore.client.PlantSnow;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import java.util.function.Consumer;

/** Screenshots of the third person grip and of snow around plants. ./gradlew -Pchecks runVisualProbe */
public final class VisualProbe implements ClientModInitializer {
    // name, smoke time (-1 = not lit), head pitch, head yaw offset, camera angle around the player
    private static final Object[][] POSES = {
            {"carried-front", 300, 0, 0, 0}, {"carried-side", 300, 0, 0, 90}, {"raising-side", 76, 0, 0, 55},
            {"lips-front", 48, 0, 0, 0}, {"lips-side", 48, 0, 0, 90}, {"lips-quarter", 48, 0, 0, 42},
            {"lips-looking-down", 48, 28, 0, 60}, {"lips-head-turned", 48, -12, 32, 20},
            {"unlit-front", -1, 0, 0, 20}, {"unlit-side", -1, 0, 0, 90}};
    private int stage, ticks, pose;
    private final DrinkProbe drinks = new DrinkProbe();
    private final SnowProbe snow = new SnowProbe();
    private boolean snowing;
    private volatile boolean hold = true;

    @Override public void onInitializeClient() {
        if (!Boolean.getBoolean("doomer.visualProbe")) return;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try { tick(mc); }
            catch (Throwable e) { e.printStackTrace(); System.out.println("PROBE FAILED"); mc.stop(); }
        });
    }

    private static void server(Minecraft mc, Consumer<ServerPlayer> work) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> work.accept(server.getPlayerList().getPlayer(id)));
    }

    /** Runs the real weather extraction and sorts the crown columns by where their flakes stop. */
    private static void flakes(Minecraft mc) {
        var state = new net.minecraft.client.renderer.state.level.WeatherRenderState();
        try (var renderer = new net.minecraft.client.renderer.WeatherEffectRenderer()) {
            renderer.extractRenderState(mc.level, 0, mc.player.getEyePosition(), state);
            int through = 0, stopped = 0;
            for (Object column : state.snowColumns) {
                int x = 0, z = 0, bottom = 0;
                for (var part : column.getClass().getRecordComponents()) {
                    var accessor = part.getAccessor();
                    accessor.setAccessible(true);
                    Object value = accessor.invoke(column);
                    if (part.getName().equals("x")) x = (Integer)value;
                    if (part.getName().equals("z")) z = (Integer)value;
                    if (part.getName().equals("bottomY")) bottom = (Integer)value;
                }
                if (Math.abs(x - 8) + Math.abs(z - 20) < 5) { if (bottom <= -58) through++; else stopped++; }
            }
            System.out.println("PROBE flakes under crown: through=" + through + " stopped=" + stopped + " columns=" + state.snowColumns.size());
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    /** A fence frame with bundles at every curing stage, over a strip of growing tobacco. */
    private static void rack(ServerPlayer p) {
        var level = p.level();
        DoomerCore.cancel(p);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        for (int y = -60; y <= -57; y++) for (int x : new int[]{3, 13}) level.setBlock(new BlockPos(x, y, 13), Blocks.OAK_FENCE.defaultBlockState(), 3);
        for (int x = 4; x <= 12; x++) {
            BlockPos beam = new BlockPos(x, -57, 13);
            level.setBlock(beam, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(Blocks.OAK_FENCE.defaultBlockState(), level, beam), 3);
        }
        for (int x = 4; x <= 12; x++) level.setBlock(new BlockPos(x, -58, 13), DoomerCore.DRYING_TOBACCO.defaultBlockState()
                .setValue(DryingTobaccoBlock.AGE, Math.min(3, (x - 4) / 2)), 2 | 16);
        for (int x = 4; x <= 11; x++) {
            level.setBlock(new BlockPos(x, -61, 11), Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.MOISTURE, 7), 2);
            level.setBlock(new BlockPos(x, -60, 11), ((net.minecraft.world.level.block.CropBlock)DoomerCore.TOBACCO_CROP).getStateForAge(x - 4), 2 | 16);
        }
        p.teleportTo(level, 8.5, -59.2, 6.8, java.util.Set.of(), 0, 6, true);
        p.getAbilities().flying = true; p.onUpdateAbilities();
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
        System.out.println("PROBE SHOT " + name);
    }

    private static final int[] FALLING = {1, 12, 22, 31, 44, 130, 142, 158, 170};
    private static final int BYSTANDER = 987654;

    private void bystander(Minecraft mc) {
        if (stage == 1) {
            mc.gui.setScreen(null);
            server(mc, p -> {
                p.teleportTo(p.level(), 8.5, -59.6, 8.5, java.util.Set.of(), 0, 20, true);
                p.getAbilities().flying = true; p.onUpdateAbilities();
                p.level().clockManager().setTotalTicks(p.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                        .getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD), 6000);
            });
            var other = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Passed"));
            other.setId(BYSTANDER);
            other.snapTo(8.5, -60, 12.5, -90, 0);
            other.yBodyRot = other.yBodyRotO = other.yHeadRot = other.yHeadRotO = -90;
            mc.level.addEntity(other);
            mc.options.fov().set(50);
            stage = 2; ticks = 0;
        } else if (stage == 2) {
            // A frozen blackout tick shows one frame of the fall.
            int frame = Math.max(0, ticks - 60) / 12;
            if (frame >= FALLING.length) { stage = 3; ticks = 0; mc.options.fov().set(70); return; }
            hu.samuel.doomercore.client.Tipsiness.receive(mc, new Packets.Booze(BYSTANDER, 0, FALLING[frame], 0));
            if (ticks > 60 && (ticks - 60) % 12 == 10) shot(mc, "fall-" + FALLING[frame]);
        } else {
            int own = mc.player.getId();
            if (ticks == 1) server(mc, p -> { p.teleportTo(p.level(), 4.5, -60, 4.5, java.util.Set.of(), -30, 5, true);
                    p.getAbilities().flying = false; p.onUpdateAbilities(); });
            int[] eyes = {20, 30, 150, 170};
            int frame = Math.max(0, ticks - 40) / 12;
            if (frame >= eyes.length) { System.out.println("PROBE DONE"); mc.stop(); return; }
            if (ticks >= 40) {
                hu.samuel.doomercore.client.Tipsiness.receive(mc, new Packets.Booze(own, 0, eyes[frame], 0));
                if ((ticks - 40) % 12 == 10) shot(mc, "eyes-" + eyes[frame]);
            }
        }
    }

    private void tick(Minecraft mc) {
        ticks++;
        if (stage == 0) {
            if (mc.gui.screen() instanceof TitleScreen && ticks > 20) {
                String id = "probe-" + System.currentTimeMillis();
                mc.createWorldOpenFlows().createFreshLevel(id, new net.minecraft.world.level.LevelSettings(id, net.minecraft.world.level.GameType.CREATIVE,
                                net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                        new net.minecraft.world.level.levelgen.WorldOptions(413, false, false),
                        registries -> registries.lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                                .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions(),
                        mc.gui.screen());
                stage = 1; ticks = 0;
            }
            return;
        }
        if (mc.player == null || mc.level == null) return;
        if (Boolean.getBoolean("doomer.snow") && stage > 0) { if (ticks > 80 || snowing) { snowing = true; snow.tick(mc); } return; }
        if (Boolean.getBoolean("doomer.drink") && stage > 0) { if (ticks > 80) drinks.tick(mc); return; }
        if (Boolean.getBoolean("doomer.booze") && stage > 0) { if (stage > 1 || ticks > 80) bystander(mc); return; }
        if (stage == 1 && ticks > 80) {
            mc.gui.setScreen(null);
            server(mc, p -> {
                p.teleportTo(p.level(), 8.5, -60, 8.5, java.util.Set.of(), 0, 0, true);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
                DoomerCore.light(p);
                var level = p.level();
                level.clockManager().setTotalTicks(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                        .getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD), 6000);
            });
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(s -> {
                // Stay in reality while posing.
                if (hold) for (ServerPlayer p : s.getPlayerList().getPlayers()) if (DoomerCore.session(p).remaining > 0) DoomerCore.session(p).age = 1;
            });
            mc.options.fov().set(42);
            stage = 2; ticks = 0;
        } else if (stage == 2 && !Boolean.getBoolean("doomer.poses")) {
            if (ticks == 2) { mc.options.fov().set(70); server(mc, VisualProbe::rack); }
            if (ticks == 90) shot(mc, "tobacco-rack");
            if (ticks > 100) { stage = 3; ticks = 0; }
        } else if (stage == 2 && ticks > 40) {
            Object[] wanted = POSES[pose];
            int smoke = (Integer)wanted[1];
            if (ticks == 41) server(mc, p -> {
                if (smoke < 0) {
                    DoomerCore.cancel(p);
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
                } else {
                    ItemStack held = p.getOffhandItem();
                    held.setDamageValue(held.getOrDefault(DoomerCore.IGNITED_AT, 0) + smoke);
                    DoomerCore.sync(p);
                }
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            });
            // The third person camera follows the view; body and head are pinned so it can circle the player.
            float headYaw = (Integer)wanted[3], pitch = (Integer)wanted[2], view = -(Integer)wanted[4];
            mc.player.setYRot(view); mc.player.yRotO = view;
            mc.player.setYBodyRot(0); mc.player.yBodyRotO = 0;
            mc.player.setYHeadRot(headYaw); mc.player.yHeadRotO = headYaw;
            mc.player.setXRot(pitch); mc.player.xRotO = pitch;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (ticks == 47) shot(mc, (String)wanted[0]);
            if (ticks > 49) { ticks = 40; if (++pose == POSES.length) { stage = 3; ticks = 0; } }
        } else if (stage == 3 && ticks == 10) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(70);
            server(mc, p -> {
                var level = p.level();
                for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++) level.setBlock(new BlockPos(x, -61, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                // An oak crown to the south and a few plants in front of it.
                for (int y = -60; y <= -56; y++) level.setBlock(new BlockPos(8, y, 20), Blocks.OAK_LOG.defaultBlockState(), 3);
                for (int x = 3; x <= 13; x++) for (int z = 15; z <= 25; z++) for (int y = -56; y <= -54; y++)
                    if (Math.abs(x - 8) + Math.abs(z - 20) + (y + 56) * 2 < 9 && !(x == 8 && z == 20 && y < -55))
                        level.setBlock(new BlockPos(x, y, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2);
                if (!Boolean.getBoolean("doomer.poses")) {
                    var vine = Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.NORTH, true);
                    for (int x = 3; x <= 8; x++) for (int z = 13; z <= 15; z++) for (int y = -60; y <= -58; y++) level.setBlock(new BlockPos(x, y, z), vine, 2 | 16);
                    for (int y = -60; y <= -58; y++) {
                        level.setBlock(new BlockPos(10, y, 13), (y == -58 ? Blocks.TWISTING_VINES : Blocks.TWISTING_VINES_PLANT).defaultBlockState(), 2 | 16);
                        level.setBlock(new BlockPos(11, y, 13), (y == -60 ? Blocks.WEEPING_VINES : Blocks.WEEPING_VINES_PLANT).defaultBlockState(), 2 | 16);
                        level.setBlock(new BlockPos(13, y, 13), (y == -58 ? Blocks.CHORUS_FLOWER : Blocks.CHORUS_PLANT).defaultBlockState(), 2 | 16);
                    }
                    level.setBlock(new BlockPos(14, -60, 15), Blocks.CAVE_VINES.defaultBlockState(), 2 | 16);
                }
                DoomerCore.session(p).lastLight = Long.MIN_VALUE;
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
                DoomerCore.light(p);
            });
            hold = false;
        } else if (stage == 3 && ticks > 10 && MirrorWorld.isShadow(mc.level)) { stage = 4; ticks = 0; }
        else if (stage == 4 && ticks == 60 && !Boolean.getBoolean("doomer.poses")) server(mc, p -> {
            p.teleportTo(p.level(), 8.5, -57.6, 6.5, java.util.Set.of(), 0, 22, true);
            p.getAbilities().flying = true; p.onUpdateAbilities();
        });
        else if (stage == 4 && ticks == 140 && !Boolean.getBoolean("doomer.poses")) {
            int covered = 0, growth = 0;
            for (int x = 3; x <= 14; x++) for (int z = 12; z <= 15; z++) {
                BlockPos at = new BlockPos(x, -60, z);
                if (hu.samuel.doomercore.UnderSnow.isPlant(mc.level.getBlockState(at))) { growth++; if (hu.samuel.doomercore.UnderSnow.covered(mc.level, at)) covered++; }
            }
            System.out.println("PROBE veiled cells on snow: " + covered + " of " + growth);
            shot(mc, "snow-vines"); System.out.println("PROBE DONE"); mc.stop();
        }
        else if (stage == 4 && ticks == 60) server(mc, p -> {
            var level = p.level();
            var plants = new net.minecraft.world.level.block.Block[]{Blocks.BUSH, Blocks.SWEET_BERRY_BUSH, Blocks.POPPY, Blocks.FERN,
                    Blocks.SHORT_GRASS, Blocks.OAK_SAPLING, Blocks.DEAD_BUSH, Blocks.TALL_GRASS};
            for (int i = 0; i < plants.length; i++) {
                BlockPos at = new BlockPos(5 + (i % 4) * 2, -60, 12 + (i / 4) * 2);
                level.setBlock(at, plants[i].defaultBlockState(), 2 | 16);
                if (plants[i] == Blocks.TALL_GRASS) level.setBlock(at.above(), plants[i].defaultBlockState()
                        .setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2 | 16);
            }
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.teleportTo(level, 8.5, -57.2, 7.5, java.util.Set.of(), 0, 27, true);
            p.getAbilities().flying = true; p.onUpdateAbilities();
        });
        else if (stage == 4 && ticks == 150) {
            int covered = 0;
            for (int i = 0; i < 8; i++) {
                BlockPos at = new BlockPos(5 + (i % 4) * 2, -60, 12 + (i / 4) * 2);
                if (hu.samuel.doomercore.UnderSnow.isPlant(mc.level.getBlockState(at)) && hu.samuel.doomercore.UnderSnow.covered(mc.level, at)) covered++;
            }
            System.out.println("PROBE plants drawn on snow: " + covered + " of 8");
            shot(mc, "snow-plants");
        } else if (stage == 4 && ticks == 151) server(mc, p -> p.teleportTo(p.level(), 8.5, -59.4, 15.5, java.util.Set.of(), 0, 8, true));
        else if (stage == 4 && ticks == 230) { shot(mc, "snow-under-crown"); flakes(mc); }
        else if (stage == 4 && ticks == 250) { System.out.println("PROBE DONE"); mc.stop(); }
    }
}
