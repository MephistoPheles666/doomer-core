package checks;

import com.mojang.blaze3d.platform.InputConstants;
import hu.samuel.doomercore.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** Real clicks on snow and on what stands in it, from a real client. */
final class UnderSnowClientChecks {
    private static final BlockPos FIRST = new BlockPos(2300, -60, 2300), SECOND = FIRST.offset(3, 0, 0),
            THIRD = FIRST.offset(6, 0, 0);
    private int stage, ticks, total;
    private UUID id;
    private volatile Throwable failure;
    private volatile boolean done;

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("CLIENT PASS: " + message);
    }
    private void server(Minecraft mc, Consumer<ServerPlayer> work) {
        done = false;
        mc.getSingleplayerServer().execute(() -> {
            try { work.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)); done = true; }
            catch (Throwable e) { failure = e; }
        });
    }
    /** Stands two and a half blocks south of the cell and looks at a point of it, given from its lower corner. */
    private static void look(ServerPlayer p, BlockPos cell, double x, double y, double z) {
        Vec3 stand = new Vec3(cell.getX() + .5, cell.getY(), cell.getZ() + 3);
        Vec3 to = Vec3.atLowerCornerOf(cell).add(x, y, z).subtract(stand.add(0, p.getEyeHeight(), 0));
        float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z)), pitch = (float)-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
        p.teleportTo((net.minecraft.server.level.ServerLevel)p.level(), stand.x, stand.y, stand.z, Set.of(), yaw, pitch, true);
    }
    private static boolean aimedAt(Minecraft mc, BlockPos pos, boolean snow) {
        return mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(pos) && UnderSnow.aims(mc.level, hit) == snow;
    }
    private static String seen(Minecraft mc) {
        return mc.hitResult instanceof BlockHitResult hit ? hit.getBlockPos().toShortString() + " " + hit.getLocation() : "" + mc.hitResult;
    }
    private static void click(Minecraft mc) { KeyMapping.click(InputConstants.getKey(mc.options.keyAttack.saveString())); }
    /** Holds the attack button down or lets it go. The hidden window never grabs the mouse, so that is only claimed. */
    private static void hold(Minecraft mc, boolean down) {
        var key = InputConstants.getKey(mc.options.keyAttack.saveString());
        try {
            var grabbed = net.minecraft.client.MouseHandler.class.getDeclaredField("mouseGrabbed");
            grabbed.setAccessible(true);
            grabbed.setBoolean(mc.mouseHandler, down);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        KeyMapping.set(key, down);
        if (down) KeyMapping.click(key);
    }
    private static void expectSpared(Minecraft mc, ServerPlayer p, BlockPos bush, String tool) {
        var mirror = (net.minecraft.server.level.ServerLevel)p.level();
        int snowballs = p.getInventory().countItem(Items.SNOWBALL) + mirror.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(bush).inflate(2.5), item -> item.getItem().is(Items.SNOWBALL))
                .stream().mapToInt(item -> item.getItem().getCount()).sum();
        check(mirror.getBlockState(bush).is(Blocks.DEAD_BUSH) && mc.level.getBlockState(bush).is(Blocks.DEAD_BUSH) && UnderSnow.dug(mirror, bush)
                && snowballs == 1, "holding the button with " + tool + " takes only the snow, and gives a snowball: " + mirror.getBlockState(bush)
                + " dug=" + UnderSnow.dug(mirror, bush) + " snowballs=" + snowballs);
        mirror.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(bush).inflate(2.5))
                .forEach(net.minecraft.world.entity.Entity::discard);
    }
    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
    }
    private void next(int value) { stage = value; ticks = 0; }

    boolean tick(Minecraft mc) {
        if (failure != null) throw new AssertionError("snow checks failed at stage " + stage, failure);
        if (++total > 2000) throw new AssertionError("snow checks timeout at stage " + stage);
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return false;
        ticks++;
        switch (stage) {
            case 0 -> {
                id = mc.player.getUUID();
                server(mc, p -> {
                    DoomerCore.cancel(p);
                    p.setGameMode(GameType.SURVIVAL);
                    p.getInventory().clearContent();
                    var real = p.level().getServer().overworld();
                    p.teleportTo(real, FIRST.getX() + .5, FIRST.getY(), FIRST.getZ() + 3, Set.of(), 180, 20, true);
                });
                next(1);
            }
            case 1 -> {
                if (ticks < 60) return false;
                server(mc, p -> {
                    var real = p.level().getServer().overworld();
                    real.setBlock(FIRST, Blocks.DEAD_BUSH.defaultBlockState(), 2 | 16);
                    real.setBlock(SECOND, Blocks.DEAD_BUSH.defaultBlockState(), 2 | 16);
                    real.setBlock(THIRD, Blocks.DEAD_BUSH.defaultBlockState(), 2 | 16);
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
                    DoomerCore.session(p).lastLight = Long.MIN_VALUE;
                    check(DoomerCore.light(p), "the smoker lights up beside two bushes");
                    DoomerCore.session(p).extend();
                });
                next(2);
            }
            case 2 -> {
                if (!MirrorWorld.isShadow(mc.level) || !mc.getConnection().hasClientLoaded()) { ticks = 0; return false; }
                if (ticks < 80) return false;
                server(mc, p -> {
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
                    look(p, FIRST, .5, .125, .96);
                });
                next(3);
            }
            case 3 -> {
                if (ticks < 30) return false;
                check(aimedAt(mc, FIRST, true), "the crosshair picks the snow in front of a bush: " + seen(mc));
                shot(mc, "aim-snow");
                next(4);
            }
            case 4 -> {
                // A real click is not over in an instant: the button stays down for several ticks.
                if (ticks == 5) hold(mc, true);
                if (ticks == 25) hold(mc, false);
                if (ticks < 40) return false;
                server(mc, p -> {
                    expectSpared(mc, p, FIRST, "a shovel");
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    p.getInventory().clearContent();
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.LIT_CIGARETTE));
                    look(p, SECOND, .5, .125, .96);
                });
                shot(mc, "snow-dug");
                next(41);
            }
            case 41 -> {
                if (ticks == 30) check(aimedAt(mc, SECOND, true), "the bare hand picks the snow too: " + seen(mc));
                if (ticks == 35) hold(mc, true);
                // Long enough to dig snow by hand twice over.
                if (ticks == 75) hold(mc, false);
                if (ticks < 90) return false;
                server(mc, p -> {
                    expectSpared(mc, p, SECOND, "a bare hand");
                    look(p, FIRST, .5, .55, .5);
                });
                next(5);
            }
            case 5 -> {
                if (ticks < 30) return false;
                check(aimedAt(mc, FIRST, false), "higher up the crosshair picks the bush: " + seen(mc));
                click(mc);
                next(6);
            }
            case 6 -> {
                if (ticks < 20) return false;
                check(mc.level.getBlockState(FIRST).isAir(), "without its snow the broken bush leaves bare ground");
                server(mc, p -> look(p, THIRD, .5, .55, .5));
                next(7);
            }
            case 7 -> {
                if (ticks < 30) return false;
                check(aimedAt(mc, THIRD, false), "a bush with its snow is picked above it: " + seen(mc));
                shot(mc, "aim-bush");
                click(mc);
                next(8);
            }
            case 8 -> {
                if (ticks < 30) return false;
                check(mc.level.getBlockState(THIRD).is(Blocks.SNOW), "breaking a bush leaves the snow layer where it stood");
                server(mc, p -> DoomerCore.cancel(p));
                next(9);
            }
            case 9 -> {
                if (MirrorWorld.isShadow(mc.level) || !mc.getConnection().hasClientLoaded()) { ticks = 0; return false; }
                if (ticks < 40) return false;
                server(mc, p -> {
                    var real = p.level().getServer().overworld();
                    check(real.getBlockState(FIRST).isAir() && real.getBlockState(SECOND).is(Blocks.DEAD_BUSH) && real.getBlockState(THIRD).isAir(),
                            "reality has the broken bushes gone, the spared one left, and no snow");
                    p.getInventory().clearContent();
                });
                next(10);
            }
            default -> { return done; }
        }
        return false;
    }
}
