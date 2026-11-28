package hu.samuel.doomercore.client;

import hu.samuel.doomercore.Packets;
import hu.samuel.doomercore.UnderSnow;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/** Which part of a cell the crosshair is digging: the snow, or what stands in it. */
public final class SnowAim {
    /** Cells whose snow the current press of the attack button has taken. */
    private static final java.util.Set<BlockPos> taken = new java.util.HashSet<>();

    /** One press takes the snow alone: until the button is let go, what stood in that snow is left in peace. */
    public static boolean spared(Minecraft mc, BlockPos pos) {
        return mc.options.keyAttack.isDown() && taken.contains(pos);
    }

    /** A new press starts afresh. */
    public static void newPress() { taken.clear(); }

    static void forget() {
        taken.clear();
        UnderSnow.localAim = null;
    }

    /** Called before every step of digging, so the server knows the part before it hears of the digging. */
    public static boolean update(Minecraft mc, BlockPos pos) {
        boolean snow = mc.level != null && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(pos)
                && UnderSnow.aims(mc.level, hit);
        BlockPos aim = snow ? pos.immutable() : null;
        if (!java.util.Objects.equals(aim, UnderSnow.localAim)) {
            UnderSnow.localAim = aim;
            if (ClientPlayNetworking.canSend(Packets.AimSnow.TYPE)) ClientPlayNetworking.send(new Packets.AimSnow(snow, pos.immutable()));
        }
        return snow;
    }

    /** Shows the digging at once and leaves what stands in the snow in place. */
    public static boolean dig(Minecraft mc, BlockPos pos) {
        mc.level.levelEvent(mc.player, 2001, pos, Block.getId(Blocks.SNOW.defaultBlockState()));
        UnderSnow.mark(mc.level, pos, true);
        taken.add(pos.immutable());
        redraw(mc, pos);
        return true;
    }

    static void redraw(Minecraft mc, BlockPos pos) {
        if (mc.level != null) mc.level.setSectionDirtyWithNeighbors(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
    }
}
