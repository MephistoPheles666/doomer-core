package checks;

import hu.samuel.doomercore.*;
import hu.samuel.doomercore.client.Tipsiness;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import java.util.function.Consumer;

/** Drunk view, blackout and wake up with a real client. */
final class BoozeClientChecks {
    private int ticks, dark, waking, downTicks;
    private UUID id;
    private Vec3 fell;
    private float yaw;
    private boolean down, fading, sawShadow, wokeInDark, halfway, opened;
    private volatile Throwable failure;

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("CLIENT PASS: " + message);
    }
    private void server(Minecraft mc, Consumer<ServerPlayer> work) {
        mc.getSingleplayerServer().execute(() -> {
            try { work.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)); }
            catch (Throwable e) { failure = e; }
        });
    }
    private static void beers(ServerPlayer p, int count) {
        for (int i = 0; i < count; i++) new ItemStack(DoomerCore.BEER).finishUsingItem(p.level(), p);
    }
    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
        System.out.println("DOOMER SHOT " + name);
    }

    boolean tick(Minecraft mc) {
        if (failure != null) throw new AssertionError(failure);
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return false;
        ticks++;
        if (ticks == 1) {
            id = mc.player.getUUID();
            server(mc, p -> {
                DoomerCore.cancel(p);
                p.removeAllEffects();
                p.getAbilities().invulnerable = true;
            });
        } else if (ticks == 260) {
            check(Tipsiness.blurStep() == 0 && Tipsiness.darkness() == 0, "a sober screen is sharp");
            for (int step = 1; step <= 20; step++)
                if (mc.getShaderManager().getPostChain(DoomerCore.id("tipsy_" + step), LevelTargetBundle.MAIN_TARGETS) == null)
                    throw new AssertionError("blur step " + step + " fails to load");
            check(true, "all drunk blur effects compile");
            server(mc, p -> beers(p, 1));
        } else if (ticks == 330) {
            check(mc.player.hasEffect(DoomerCore.DRUNK_STAGES.get(0)) && Tipsiness.blurStep() == 4, "one beer blurs the view only slightly: " + Tipsiness.blurStep());
            shot(mc, "drunk-buzzed");
            server(mc, p -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
                DoomerCore.session(p).lastLight = Long.MIN_VALUE;
                DoomerCore.light(p);
            });
        } else if (ticks == 600) {
            sawShadow = MirrorWorld.isShadow(mc.level);
            check(sawShadow, "smoking leads into the reflection before the blackout");
            server(mc, p -> beers(p, 8));
        } else if (ticks == 780) {
            check(mc.player.hasEffect(DoomerCore.DRUNK_STAGES.get(4)) && Tipsiness.blurStep() >= 18, "nine beers leave the view heavily blurred: " + Tipsiness.blurStep());
            shot(mc, "drunk-legless");
            server(mc, p -> beers(p, 1));
        } else if (ticks > 780) {
            if (Tipsiness.downed()) {
                downTicks++;
                // The click below is only seen on the next tick, so the previous one must have been swallowed.
                if (downTicks > 1) opened |= mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen;
                if (!down) { down = true; fell = mc.player.position(); yaw = mc.player.getYRot(); }
                mc.options.keyUp.setDown(true);
                KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(com.mojang.blaze3d.platform.InputConstants.KEY_E));
                float alpha = Tipsiness.darkness(), tick = Tipsiness.blackout(mc.player.getId());
                if (!fading && alpha > .25F && alpha < .75F) { fading = true; shot(mc, "blackout-falling"); }
                if (alpha >= .99F) dark++;
                if (!MirrorWorld.isShadow(mc.level) && alpha >= .99F) wokeInDark = true;
                if (!halfway && tick > Intoxication.WAKE + 20 && alpha > .2F && alpha < .8F) {
                    halfway = !MirrorWorld.isShadow(mc.level);
                    shot(mc, "blackout-waking");
                }
                if (waking == 0 && tick > 152) { waking = 1; shot(mc, "blackout-getting-up"); }
                if (downTicks > 800) throw new AssertionError("the blackout never ends");
            } else if (down) {
                mc.options.keyUp.setDown(false);
                check(fading && dark >= 15, "the screen fades to black and stays dark for a moment: " + dark);
                check(wokeInDark && halfway, "reality returns out of the darkness");
                check(mc.player.position().distanceTo(fell) < .8 && Math.abs(mc.player.getYRot() - yaw) < .01F, "the passed out player cannot walk or look around");
                check(!opened, "the inventory cannot be opened while passed out");
                mc.gui.setScreen(null);
                check(downTicks >= Intoxication.END - 5, "falling, darkness and getting up take their time: " + downTicks);
                check(mc.player.hasEffect(DoomerCore.HANGOVER) && Tipsiness.darkness() == 0, "the player wakes with a hangover and a clear screen");
                down = false;
                ticks = 5000;
            } else if (ticks == 5080) {
                check(Tipsiness.blurStep() >= 5 && Tipsiness.blurStep() <= 9, "the hangover blurs the view a little: " + Tipsiness.blurStep());
                shot(mc, "hangover");
                server(mc, p -> { Intoxication.forget(p, true, true); p.getAbilities().invulnerable = false; });
            } else if (ticks == 5240) {
                check(Tipsiness.blurStep() == 0 && !mc.player.hasEffect(DoomerCore.HANGOVER), "the view clears once the hangover is gone");
                return true;
            } else if (ticks > 1100 && ticks < 5000) throw new AssertionError("no blackout reached the client");
        }
        return false;
    }
}
