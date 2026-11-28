package hu.samuel.doomercore.client;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pieces of snow with the texture of the snow block, which may reach outside the cell that draws them. */
final class SnowQuads {
    static Material.Baked material() {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet()
                .get(Blocks.SNOW.defaultBlockState()).particleMaterial();
    }

    /** One face; the corners run anticlockwise as seen from the side it faces. */
    static void face(QuadEmitter emitter, Material.Baked snow, Direction facing, Vec3... corners) {
        double lowX = Double.MAX_VALUE, lowY = Double.MAX_VALUE, lowZ = Double.MAX_VALUE;
        for (Vec3 c : corners) {
            lowX = Math.min(lowX, c.x);
            lowY = Math.min(lowY, c.y);
            lowZ = Math.min(lowZ, c.z);
        }
        // The texture is laid by position, so neighbouring pieces join without a seam.
        double baseX = Math.floor(lowX + 1.0E-4), baseY = Math.floor(lowY + 1.0E-4), baseZ = Math.floor(lowZ + 1.0E-4);
        for (int i = 0; i < 4; i++) {
            Vec3 c = corners[i];
            emitter.pos(i, (float)c.x, (float)c.y, (float)c.z);
            double u, v;
            if (facing.getAxis() == Direction.Axis.Y) { u = c.x - baseX; v = c.z - baseZ; }
            else {
                u = facing.getAxis() == Direction.Axis.Z ? c.x - baseX : c.z - baseZ;
                v = 1 - (c.y - baseY);
            }
            emitter.uv(i, Mth.clamp((float)u, 0, 1), Mth.clamp((float)v, 0, 1));
            emitter.color(i, -1);
        }
        emitter.materialBake(snow, MutableQuadView.BAKE_NORMALIZED);
        emitter.nominalFace(facing);
        emitter.chunkLayer(ChunkSectionLayer.SOLID);
        emitter.emit();
    }

    /** The top and the sides of a box; its underside always rests on something. */
    static void box(QuadEmitter emitter, Material.Baked snow, AABB b) {
        box(emitter, snow, b, java.util.EnumSet.allOf(Direction.class));
    }

    /** Those faces of the top and sides of a box that are in {@code open}. */
    static void box(QuadEmitter emitter, Material.Baked snow, AABB b, java.util.Set<Direction> open) {
        if (open.contains(Direction.UP)) face(emitter, snow, Direction.UP, new Vec3(b.minX, b.maxY, b.minZ), new Vec3(b.minX, b.maxY, b.maxZ),
                new Vec3(b.maxX, b.maxY, b.maxZ), new Vec3(b.maxX, b.maxY, b.minZ));
        if (open.contains(Direction.NORTH)) face(emitter, snow, Direction.NORTH, new Vec3(b.maxX, b.maxY, b.minZ), new Vec3(b.maxX, b.minY, b.minZ),
                new Vec3(b.minX, b.minY, b.minZ), new Vec3(b.minX, b.maxY, b.minZ));
        if (open.contains(Direction.SOUTH)) face(emitter, snow, Direction.SOUTH, new Vec3(b.minX, b.maxY, b.maxZ), new Vec3(b.minX, b.minY, b.maxZ),
                new Vec3(b.maxX, b.minY, b.maxZ), new Vec3(b.maxX, b.maxY, b.maxZ));
        if (open.contains(Direction.WEST)) face(emitter, snow, Direction.WEST, new Vec3(b.minX, b.maxY, b.minZ), new Vec3(b.minX, b.minY, b.minZ),
                new Vec3(b.minX, b.minY, b.maxZ), new Vec3(b.minX, b.maxY, b.maxZ));
        if (open.contains(Direction.EAST)) face(emitter, snow, Direction.EAST, new Vec3(b.maxX, b.maxY, b.maxZ), new Vec3(b.maxX, b.minY, b.maxZ),
                new Vec3(b.maxX, b.minY, b.minZ), new Vec3(b.maxX, b.maxY, b.minZ));
    }
}
