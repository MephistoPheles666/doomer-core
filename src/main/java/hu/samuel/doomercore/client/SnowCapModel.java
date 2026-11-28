package hu.samuel.doomercore.client;

import hu.samuel.doomercore.SnowCaps;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Draws a snow cap to fit whatever is below it. On plants the snow lies on the picture itself: the upright
 * faces of the plant's model are read column by column, and each gets a speck on its highest visible pixel.
 */
public final class SnowCapModel extends WrapperBlockStateModel {
    /** Leaves lower than this over the foot of a plant stay bare, so no specks float near the ground. */
    private static final double LOWEST = 2.5 / 16;
    private static final double SPECK = .75 / 16;
    /** A new model is baked with every resource reload, which also forgets what was read from old textures. */
    private final Map<BlockState, List<AABB>> specks = new ConcurrentHashMap<>();

    SnowCapModel(BlockStateModel wrapped) { super(wrapped); }

    @Override public void emitQuads(QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state,
            RandomSource random, Predicate<Direction> cull) {
        BlockPos below = pos.below();
        BlockState support = view.getBlockState(below);
        var snow = SnowQuads.material();
        if (SnowCaps.kind(support) == SnowCaps.Kind.PLANT) {
            // Flowers are drawn nudged aside, and their snow has to follow.
            Vec3 nudge = support.getOffset(below);
            for (AABB speck : specks(support)) SnowQuads.box(emitter, snow, speck.move(nudge.x, nudge.y - 1, nudge.z));
            return;
        }
        for (AABB box : SnowCaps.boxes(support, view, below)) SnowQuads.box(emitter, snow, box.move(0, -1, 0));
    }

    @Override public Object createGeometryKey(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
        return null;
    }

    /** Where the snow lies on a plant, in the plant's own cell. */
    public List<AABB> specks(BlockState plant) {
        return specks.computeIfAbsent(plant, SnowCapModel::read);
    }

    private static List<AABB> read(BlockState plant) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(plant).collectParts(RandomSource.create(42), parts);
        // One speck for each column of sixteenths, on the highest pixel any face shows there.
        Map<Long, Vec3> tips = new HashMap<>();
        for (BlockStateModelPart part : parts) {
            for (BakedQuad quad : part.getQuads(null)) read(quad, tips);
            for (Direction side : Direction.values()) for (BakedQuad quad : part.getQuads(side)) read(quad, tips);
        }
        return tips.values().stream().map(tip -> new AABB(tip.x - SPECK, tip.y - .3 / 16, tip.z - SPECK,
                tip.x + SPECK, tip.y + 1.2 / 16, tip.z + SPECK)).toList();
    }

    private static void read(BakedQuad quad, Map<Long, Vec3> tips) {
        Vector3f[] corner = new Vector3f[4];
        for (int i = 0; i < 4; i++) corner[i] = new Vector3f(quad.position(i));
        Vector3f normal = new Vector3f(corner[1]).sub(corner[0]).cross(new Vector3f(corner[2]).sub(corner[0]));
        if (normal.lengthSquared() < 1.0E-9F || Math.abs(normal.normalize().y) > .35F) return;
        // The two highest corners span the upper edge; each has its partner underneath.
        Integer[] byHeight = {0, 1, 2, 3};
        Arrays.sort(byHeight, (a, b) -> Float.compare(corner[b].y, corner[a].y));
        int a = byHeight[0], b = byHeight[1];
        int underA = horizontal(corner[a], corner[byHeight[2]]) <= horizontal(corner[a], corner[byHeight[3]]) ? byHeight[2] : byHeight[3];
        int underB = underA == byHeight[2] ? byHeight[3] : byHeight[2];
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        int width = sprite.contents().width(), height = sprite.contents().height();
        int across = Math.max(1, Math.round((float)Math.sqrt(horizontal(corner[a], corner[b])) * 16));
        int down = Math.max(1, Math.round(Math.abs(corner[a].y - corner[underA].y) * 16));
        for (int i = 0; i < across; i++) {
            float s = (i + .5F) / across;
            for (int j = 0; j < down; j++) {
                float t = (j + .5F) / down;
                float u = Mth.lerp(t, Mth.lerp(s, u(quad, a), u(quad, b)), Mth.lerp(s, u(quad, underA), u(quad, underB)));
                float v = Mth.lerp(t, Mth.lerp(s, v(quad, a), v(quad, b)), Mth.lerp(s, v(quad, underA), v(quad, underB)));
                int x = Mth.clamp((int)((u - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * width), 0, width - 1);
                int y = Mth.clamp((int)((v - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * height), 0, height - 1);
                if (sprite.contents().isTransparent(0, x, y)) continue;
                Vector3f top = new Vector3f(corner[a]).lerp(corner[b], s)
                        .lerp(new Vector3f(corner[underA]).lerp(corner[underB], s), (float)j / down);
                if (top.y >= LOWEST) {
                    long column = Math.round(top.x * 16) * 1000L + Math.round(top.z * 16);
                    Vec3 old = tips.get(column);
                    if (old == null || old.y < top.y) tips.put(column, new Vec3(top.x, top.y, top.z));
                }
                break;
            }
        }
    }

    private static float horizontal(Vector3f a, Vector3f b) { return (a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z); }
    private static float u(BakedQuad quad, int i) { return UVPair.unpackU(quad.packedUV(i)); }
    private static float v(BakedQuad quad, int i) { return UVPair.unpackV(quad.packedUV(i)); }
}
