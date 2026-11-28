package checks;

import hu.samuel.doomercore.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Digging snow and ice blocks out whole, and taking packed and blue ice apart again. */
final class HarvestChecks {
    private static final ChunkPos HERE = new ChunkPos(-24, 24);

    private static BlockPos at(int x, int z) { return new BlockPos(HERE.getMinBlockX() + x, 100, HERE.getMinBlockZ() + z); }

    static void run(MinecraftServer server, Supplier<ServerPlayer> players, BiConsumer<Boolean, String> check) {
        ServerLevel real = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        real.setChunkForced(HERE.x(), HERE.z(), true);
        real.getChunk(HERE.x(), HERE.z());
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = 100; y <= 106; y++) real.setBlock(at(x, z).atY(y), Blocks.AIR.defaultBlockState(), 2);
            real.setBlock(at(x, z).atY(99), Blocks.STONE.defaultBlockState(), 2);
            real.setBlock(at(x, z).atY(98), Blocks.STONE.defaultBlockState(), 2);
        }
        BlockPos pond = at(12, 12).below(), glacier = at(12, 4);
        real.setBlock(pond, Blocks.WATER.defaultBlockState(), 2 | 16);
        real.setBlock(glacier, Blocks.ICE.defaultBlockState(), 2 | 16);
        mirror.getChunk(HERE.x(), HERE.z());
        mirror.setChunkForced(HERE.x(), HERE.z(), true);

        ServerPlayer p = players.get();
        p.setPos(Vec3.atCenterOf(at(8, 8)));
        p.teleportTo(mirror, p.getX(), p.getY(), p.getZ(), java.util.Set.of(), 0, 0, true);
        p.setGameMode(GameType.SURVIVAL);
        track(mirror);

        Block[] blocks = {Blocks.SNOW_BLOCK, Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE};
        Item[] tools = {Items.AIR, Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.WOODEN_SWORD};
        BlockPos spot = at(4, 4);
        for (Block block : blocks) {
            boolean whole = true;
            String seen = "";
            for (Item tool : tools) {
                mirror.setBlock(spot, block.defaultBlockState(), 2 | 16);
                List<ItemStack> drops = dig(mirror, p, spot, new ItemStack(tool));
                boolean right = drops.size() == 1 && drops.get(0).is(block.asItem()) && drops.get(0).getCount() == 1
                        && mirror.getBlockState(spot).isAir();
                whole &= right;
                if (!right) seen += " " + tool + " gave " + drops + " left " + mirror.getBlockState(spot);
            }
            check.accept(whole, "in the reflection " + block.getName().getString() + " comes out whole by hand or with any tool" + seen);
        }

        WorldLink.arrive(real, HERE, 0);
        BlockPos surface = pond;
        check.accept(mirror.getBlockState(surface).is(Blocks.ICE) && real.getBlockState(surface).is(Blocks.WATER),
                "a pond is frozen over in the reflection");
        List<ItemStack> fished = dig(mirror, p, surface, ItemStack.EMPTY);
        WorldLink.arrive(real, HERE, 0);
        check.accept(fished.size() == 1 && fished.get(0).is(Items.ICE) && mirror.getBlockState(surface).is(Blocks.WATER)
                && real.getBlockState(surface).is(Blocks.WATER), "taking that ice shows the water, and reality keeps it");
        List<ItemStack> quarried = dig(mirror, p, glacier, ItemStack.EMPTY);
        WorldLink.arrive(real, HERE, 0);
        check.accept(quarried.size() == 1 && quarried.get(0).is(Items.ICE) && real.getBlockState(glacier).isAir(),
                "ice that reality really has is taken from both worlds");

        p.teleportTo(real, p.getX(), p.getY(), p.getZ(), java.util.Set.of(), 0, 0, true);
        track(real);
        real.setBlock(spot, Blocks.SNOW_BLOCK.defaultBlockState(), 2 | 16);
        boolean vanilla = dig(real, p, spot, ItemStack.EMPTY).isEmpty();
        real.setBlock(spot, Blocks.ICE.defaultBlockState(), 2 | 16);
        vanilla &= dig(real, p, spot, ItemStack.EMPTY).isEmpty() && real.getBlockState(spot).is(Blocks.WATER);
        real.setBlock(spot, Blocks.BLUE_ICE.defaultBlockState(), 2 | 16);
        vanilla &= dig(real, p, spot, new ItemStack(Items.IRON_PICKAXE)).isEmpty();
        check.accept(vanilla, "in reality digging snow and ice works as it always did");
        real.setBlock(spot, Blocks.AIR.defaultBlockState(), 2 | 16);

        for (Object[] pair : new Object[][] {{Items.BLUE_ICE, Items.PACKED_ICE, "packed_ice_from_blue_ice"},
                {Items.PACKED_ICE, Items.ICE, "ice_from_packed_ice"}}) {
            ItemStack made = craft(server, real, 1, 1, List.of(new ItemStack((Item)pair[0])));
            check.accept(made.is((Item)pair[1]) && made.getCount() == 9, pair[2] + " gives nine: " + made);
            check.accept(server.getAdvancements().get(DoomerCore.id("recipes/" + pair[2])) != null, "the recipe book learns " + pair[2]);
        }
        var nine = java.util.Collections.nCopies(9, new ItemStack(Items.ICE));
        check.accept(craft(server, real, 3, 3, nine).is(Items.PACKED_ICE), "nine ice still pack into packed ice");

        real.setChunkForced(HERE.x(), HERE.z(), false);
        mirror.setChunkForced(HERE.x(), HERE.z(), false);
    }

    private static List<ItemStack> dig(ServerLevel level, ServerPlayer p, BlockPos pos, ItemStack tool) {
        AABB around = new AABB(pos).inflate(1.5);
        level.getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        p.gameMode.destroyBlock(pos);
        List<ItemStack> drops = level.getEntitiesOfClass(ItemEntity.class, around).stream()
                .filter(item -> !item.isRemoved()).map(ItemEntity::getItem).toList();
        return drops;
    }

    private static ItemStack craft(MinecraftServer server, ServerLevel level, int width, int height, List<ItemStack> items) {
        var grid = CraftingInput.of(width, height, items);
        return server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .map(recipe -> recipe.value().assemble(grid)).orElse(ItemStack.EMPTY);
    }

    @SuppressWarnings("unchecked")
    private static void track(ServerLevel level) {
        try {
            var field = ServerLevel.class.getDeclaredField("entityManager");
            field.setAccessible(true);
            ((net.minecraft.world.level.entity.PersistentEntitySectionManager<net.minecraft.world.entity.Entity>)field.get(level))
                    .updateChunkStatus(HERE, net.minecraft.server.level.FullChunkStatus.ENTITY_TICKING);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
}
