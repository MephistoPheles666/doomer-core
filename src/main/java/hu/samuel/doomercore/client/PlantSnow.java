package hu.samuel.doomercore.client;

import hu.samuel.doomercore.DoomerCore;
import hu.samuel.doomercore.MirrorWorld;
import hu.samuel.doomercore.UnderSnow;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import java.util.function.Predicate;

/**
 * Draws the layer of {@link UnderSnow} as part of the model of the ground beneath it, so that shader packs treat
 * it as ground: it neither sways with the plant nor is lit as foliage. It has the shape of a real snow layer.
 * The rendering API also serves Sodium.
 */
public final class PlantSnow {
    private static final double LAYER = 2 / 16.0;

    static void register() {
        ModelLoadingPlugin.register(plugin -> plugin.modifyBlockModelAfterBake().register((model, context) -> {
            if (context.state().is(DoomerCore.SNOW_CAP)) return new SnowCapModel(model);
            return isGround(context.state()) ? new Ground(model) : model;
        }));
    }

    private static boolean isGround(BlockState state) {
        return UnderSnow.isLowGround(state) || state.getFluidState().isEmpty()
                && Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    private static boolean layerOn(ClientLevel level, BlockAndTintGetter view, BlockPos cell, BlockState ground) {
        return UnderSnow.standsInSnow(view.getBlockState(cell), ground) && !UnderSnow.dug(level, cell) && UnderSnow.covered(view, cell);
    }

    /** Whether the neighbouring cell hides the side of a layer: with a layer at least as high, or with a solid block. */
    private static boolean hides(ClientLevel level, BlockAndTintGetter view, BlockPos cell, boolean low) {
        BlockState there = view.getBlockState(cell), ground = view.getBlockState(cell.below());
        return there.is(Blocks.SNOW) || there.isSolidRender()
                || (low || !UnderSnow.isLowGround(ground)) && layerOn(level, view, cell, ground);
    }

    private static final class Ground extends WrapperBlockStateModel {
        private Ground(BlockStateModel wrapped) { super(wrapped); }

        private static boolean snowy(BlockAndTintGetter view, BlockPos pos, BlockState state) {
            ClientLevel level = Minecraft.getInstance().level;
            return level != null && MirrorWorld.isShadow(level) && layerOn(level, view, pos.above(), state);
        }

        @Override public void emitQuads(QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state,
                RandomSource random, Predicate<Direction> cull) {
            super.emitQuads(emitter, view, pos, state, random, cull);
            if (!snowy(view, pos, state)) return;
            ClientLevel level = Minecraft.getInstance().level;
            boolean low = UnderSnow.isLowGround(state);
            double floor = low ? 15 / 16.0 : 1;
            var open = java.util.EnumSet.of(Direction.UP);
            for (Direction side : Direction.Plane.HORIZONTAL)
                if (!hides(level, view, pos.above().relative(side), low)) open.add(side);
            SnowQuads.box(emitter, SnowQuads.material(), new AABB(0, floor, 0, 1, floor + LAYER, 1), open);
        }

        // With snow the result depends on the neighbours and must not be reused for another place.
        @Override public Object createGeometryKey(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
            return snowy(view, pos, state) ? null : super.createGeometryKey(view, pos, state, random);
        }
    }
}
