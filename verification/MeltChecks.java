package checks;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import java.util.List;
import java.util.function.BiConsumer;

/** Snow golems live everywhere in the reflections, also where reality is too warm for them. */
final class MeltChecks {
    static void run(MinecraftServer server, BiConsumer<Boolean, String> check) {
        var biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
        List<String> warm = biomes.listElements()
                .filter(biome -> biome.key().identifier().getNamespace().equals("doomercore")
                        && biome.value().getAttributes().applyModifier(EnvironmentAttributes.SNOW_GOLEM_MELTS, false))
                .map(biome -> biome.key().identifier().getPath()).sorted().toList();
        check.accept(warm.isEmpty(), "no biome of the reflections melts snow golems: " + warm);

        ServerLevel real = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        List<String> hot = List.of("desert", "badlands", "savanna");
        for (int i = 0; i < hot.size(); i++) {
            // A chunk of its own for each, so that the reflection copies it after its biome is set.
            ChunkPos here = new ChunkPos(40 + 4 * i, 40);
            prepare(real, here);
            fill(server, here, "minecraft:" + hot.get(i));
            mirror.getChunk(here.x(), here.z());
            mirror.setChunkForced(here.x(), here.z(), true);
            String seen = mirror.getBiome(spot(here)).getRegisteredName();
            check.accept(seen.equals("doomercore:frozen/" + hot.get(i)) && survives(mirror, here),
                    "a snow golem lives in the reflection of a " + hot.get(i) + ": " + seen);
            check.accept(!survives(real, here), "in a real " + hot.get(i) + " it melts as it always did");
            real.setChunkForced(here.x(), here.z(), false);
            mirror.setChunkForced(here.x(), here.z(), false);
        }
        ChunkPos here = new ChunkPos(40, 48);
        for (var key : List.of(MirrorWorld.NETHER, MirrorWorld.END)) {
            ServerLevel level = server.getLevel(key);
            prepare(level, here);
            check.accept(survives(level, here), "a snow golem lives in the " + key.identifier().getPath() + " reflection");
            level.setChunkForced(here.x(), here.z(), false);
        }
    }

    private static BlockPos spot(ChunkPos chunk) { return new BlockPos(chunk.getMinBlockX() + 8, 100, chunk.getMinBlockZ() + 8); }

    private static void prepare(ServerLevel level, ChunkPos chunk) {
        level.setChunkForced(chunk.x(), chunk.z(), true);
        level.getChunk(chunk.x(), chunk.z());
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            level.setBlock(spot(chunk).offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2 | 16);
            for (int y = 0; y <= 4; y++) level.setBlock(spot(chunk).offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
        }
    }

    private static void fill(MinecraftServer server, ChunkPos chunk, String biome) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "fillbiome " + chunk.getMinBlockX() + " 88 " + chunk.getMinBlockZ() + " " + (chunk.getMinBlockX() + 15) + " 115 "
                        + (chunk.getMinBlockZ() + 15) + " " + biome);
    }

    private static boolean survives(ServerLevel level, ChunkPos chunk) {
        SnowGolem golem = new SnowGolem(EntityTypes.SNOW_GOLEM, level);
        golem.setPos(spot(chunk).getX() + .5, spot(chunk).getY(), spot(chunk).getZ() + .5);
        level.addFreshEntity(golem);
        golem.aiStep();
        boolean unharmed = golem.getHealth() == golem.getMaxHealth();
        golem.discard();
        return unharmed;
    }
}
