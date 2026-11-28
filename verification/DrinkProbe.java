package checks;

import hu.samuel.doomercore.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Frozen frames of drinking and of cigarettes burning down. JAVA_TOOL_OPTIONS=-Ddoomer.drink=true */
final class DrinkProbe {
    private static final int FIRST = 999;
    /** drink: tick of the frozen drink, or -1; angle: third person camera, or FIRST for first person; fov. */
    private record Frame(String name, int drink, int angle, int fov, Consumer<ServerPlayer> setup, boolean inventory) {}
    private final List<Frame> frames = new ArrayList<>();
    private int index, ticks;
    private volatile boolean smoking;

    private static ItemStack stub(float burnt) {
        ItemStack lit = new ItemStack(DoomerCore.LIT_CIGARETTE);
        lit.setDamageValue(Math.round(burnt * Session.FIVE_MINUTES));
        return LitCigaretteItem.extinguish(lit);
    }

    /** A lit cigarette burnt to a share, {@code smoke} ticks after its latest ignition. */
    private static Consumer<ServerPlayer> burning(float burnt, int smoke) {
        return p -> {
            ItemStack held = p.getOffhandItem();
            int damage = Math.max(smoke, Math.round(burnt * Session.FIVE_MINUTES));
            held.setDamageValue(damage);
            held.set(DoomerCore.IGNITED_AT, damage - smoke);
            DoomerCore.sync(p);
        };
    }

    DrinkProbe() {
        Consumer<ServerPlayer> none = p -> {};
        // A cigarette in the main hand, as reported: a spare stub there, beer in the other hand.
        for (int percent : new int[]{0, 50, 96}) {
            Consumer<ServerPlayer> spare = p -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, percent == 0 ? new ItemStack(DoomerCore.CIGARETTE) : stub(percent / 100F));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.BEER, 5));
            };
            frames.add(new Frame("cig-first-main-" + percent, -1, FIRST, 70, spare, false));
            frames.add(new Frame("cig-low-" + percent, -1, 20, 62, spare, false));
            frames.add(new Frame("cig-side-" + percent, -1, 75, 50, spare, false));
        }
        Consumer<ServerPlayer> offhand = p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
        };
        frames.add(new Frame("cig-first-offhand", -1, FIRST, 70, offhand, false));
        frames.add(new Frame("cig-low-offhand", -1, -20, 62, offhand, false));
        frames.add(new Frame("left-cig-first", -1, FIRST, 70, p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DoomerCore.CIGARETTE));
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }, false));
        frames.add(new Frame("left-cig-low", -1, -20, 62, none, false));
        // Just holding the bottle.
        frames.add(new Frame("hold-first-main", -1, FIRST, 70, p -> hands(p, true, false), false));
        frames.add(new Frame("hold-first-off", -1, FIRST, 70, p -> hands(p, false, true), false));
        frames.add(new Frame("hold-first-both", -1, FIRST, 70, p -> hands(p, true, true), false));
        for (int angle : new int[]{-70, -25, 25, 70})
            frames.add(new Frame("hold-third-main-" + angle, -1, angle, 38, p -> hands(p, true, false), false));
        frames.add(new Frame("hold-third-off--60", -1, -60, 38, p -> hands(p, false, true), false));
        frames.add(new Frame("hold-third-off-30", -1, 30, 38, p -> hands(p, false, true), false));
        frames.add(new Frame("left-first-main", -1, FIRST, 70, p -> hands(p, true, false), false));
        frames.add(new Frame("left-third-main", -1, -35, 38, p -> hands(p, true, false), false));
        frames.add(new Frame("left-first-drink", 18, FIRST, 70, p -> hands(p, true, false), false));
        frames.add(new Frame("left-third-drink", 18, -35, 38, p -> hands(p, true, false), false));
        frames.add(new Frame("drink-first-rest", -1, FIRST, 70, p -> hands(p, true, false), false));
        for (int tick : new int[]{3, 10, 18, 24, 30}) frames.add(new Frame("drink-first-" + tick, tick, FIRST, 70, none, false));
        frames.add(new Frame("drink-third-rest", -1, 30, 40, none, false));
        for (int angle : new int[]{0, 45, 90})
            for (int tick : new int[]{4, 12, 22}) frames.add(new Frame("drink-third-" + angle + "-" + tick, tick, angle, 40, none, false));
        frames.add(new Frame("burn-inventory", -1, FIRST, 70, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            float[] burnt = {0, .25F, .5F, .75F, .96F};
            for (int i = 0; i < burnt.length; i++)
                p.getInventory().setItem(i, burnt[i] == 0 ? new ItemStack(DoomerCore.CIGARETTE) : stub(burnt[i]));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
            p.getInventory().setSelectedSlot(8);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
            DoomerCore.session(p).lastLight = Long.MIN_VALUE;
            DoomerCore.light(p);
            burning(.5F, 300).accept(p);
            smoking = true;
        }, true));
        for (int percent : new int[]{0, 50, 96}) {
            Consumer<ServerPlayer> empty = p -> p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            frames.add(new Frame("burn-carried-" + percent, -1, 65, 55, empty.andThen(burning(percent / 100F, 300)), false));
            frames.add(new Frame("burn-lips-" + percent, -1, -40, 30, burning(percent / 100F, 48), false));
            frames.add(new Frame("burn-first-" + percent, -1, FIRST, 70, burning(percent / 100F, 48), false));
        }
    }

    private static void hands(ServerPlayer p, boolean main, boolean off) {
        p.setItemInHand(InteractionHand.MAIN_HAND, main ? new ItemStack(DoomerCore.BEER) : ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.OFF_HAND, off ? new ItemStack(DoomerCore.BEER) : ItemStack.EMPTY);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
        System.out.println("PROBE SHOT " + name);
    }

    private static void server(Minecraft mc, Consumer<ServerPlayer> work) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> work.accept(server.getPlayerList().getPlayer(id)));
    }

    private static void freeze(Minecraft mc, int tick) {
        if (tick < 0) {
            mc.options.keyUse.setDown(false);
            if (mc.player.isUsingItem()) mc.player.stopUsingItem();
            return;
        }
        if (!mc.player.isUsingItem()) mc.player.startUsingItem(InteractionHand.MAIN_HAND);
        mc.options.keyUse.setDown(true);
        try {
            var field = LivingEntity.class.getDeclaredField("useItemRemaining");
            field.setAccessible(true);
            field.setInt(mc.player, BeerItem.DRINK_TICKS - tick);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    void tick(Minecraft mc) {
        if (index == 0 && ticks == 0) {
            mc.gui.setScreen(null);
            server(mc, p -> {
                p.teleportTo(p.level(), 8.5, -60, 8.5, java.util.Set.of(), 0, 0, true);
                var level = p.level();
                level.clockManager().setTotalTicks(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                        .getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD), 6000);
            });
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(s -> {
                // Smoke without leaving for the reflection.
                if (smoking) for (ServerPlayer p : s.getPlayerList().getPlayers())
                    if (DoomerCore.session(p).remaining > 0) DoomerCore.session(p).age = 1;
            });
        }
        if (index >= frames.size()) { System.out.println("PROBE DONE"); mc.stop(); return; }
        Frame frame = frames.get(index);
        ticks++;
        if (ticks == 2) server(mc, frame.setup());
        boolean first = frame.angle() == FIRST;
        // "low" frames look up at the player from near the ground, like the reported screenshots.
        float view = first ? 0 : -frame.angle(), pitch = first ? 0 : frame.name().contains("low") ? 38 : 8;
        mc.player.setYRot(view); mc.player.yRotO = view;
        mc.player.setXRot(pitch); mc.player.xRotO = pitch;
        // The third person camera follows the view; body and head are pinned so it can circle the player.
        mc.player.setYBodyRot(0); mc.player.yBodyRotO = 0;
        mc.player.setYHeadRot(0); mc.player.yHeadRotO = 0;
        mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
        mc.options.fov().set(frame.fov());
        var handed = frame.name().startsWith("left-") ? net.minecraft.world.entity.HumanoidArm.LEFT
                : net.minecraft.world.entity.HumanoidArm.RIGHT;
        if (mc.options.mainHand().get() != handed) {
            mc.options.mainHand().set(handed);
            mc.options.broadcastOptions();
        }
        if (ticks > 14) freeze(mc, frame.drink());
        if (frame.inventory() && ticks == 20) mc.gui.setScreen(new InventoryScreen(mc.player));
        if (ticks == (frame.inventory() ? 34 : 24)) shot(mc, frame.name());
        if (ticks >= (frame.inventory() ? 36 : 26)) {
            if (frame.inventory()) mc.gui.setScreen(null);
            index++;
            ticks = 0;
        }
    }
}
