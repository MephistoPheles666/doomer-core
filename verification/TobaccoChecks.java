package checks;

import hu.samuel.doomercore.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.function.BiConsumer;

/** Tobacco farming and curing, chest loot, wood fuel and snow beneath hanging growth. */
final class TobaccoChecks {
    private static BlockPos at(int x, int y, int z) { return new BlockPos(x, y, z); }

    private static int count(List<ItemStack> drops, net.minecraft.world.item.Item item) {
        return drops.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void use(ServerPlayer player, ServerLevel level, BlockPos pos, Direction face) {
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
    }

    static void run(MinecraftServer server, ServerPlayer player, BiConsumer<Boolean, String> check) {
        ServerLevel level = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        ChunkPos here = new ChunkPos(12, 12);
        level.setChunkForced(here.x(), here.z(), true);
        level.getChunk(here.x(), here.z());
        for (int x = 192; x < 208; x++) for (int z = 192; z < 208; z++) {
            for (int y = 100; y < 112; y++) level.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(at(x, 99, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        }
        player.setPos(190.5, 100, 190.5);

        level.setBlock(at(194, 99, 194), Blocks.FARMLAND.defaultBlockState(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DoomerCore.TOBACCO_SEEDS, 3));
        use(player, level, at(194, 99, 194), Direction.UP);
        BlockState planted = level.getBlockState(at(194, 100, 194));
        check.accept(planted.is(DoomerCore.TOBACCO_CROP), "tobacco seeds plant on farmland");
        CropBlock crop = (CropBlock)DoomerCore.TOBACCO_CROP;
        for (int i = 0; i < 12; i++) crop.growCrops(level, at(194, 100, 194), level.getBlockState(at(194, 100, 194)));
        BlockState ripe = level.getBlockState(at(194, 100, 194));
        check.accept(crop.isMaxAge(ripe), "tobacco grows through its stages like other crops");
        int leaves = 0, most = 0, seeds = 0;
        for (int i = 0; i < 200; i++) {
            var drops = Block.getDrops(ripe, level, at(194, 100, 194), null);
            int n = count(drops, DoomerCore.GREEN_TOBACCO);
            leaves += n; most = Math.max(most, n); seeds += count(drops, DoomerCore.TOBACCO_SEEDS);
        }
        check.accept(leaves >= 200 && most <= 3 && seeds > 100, "a ripe plant gives one to three green leaves and seeds");
        var young = Block.getDrops(crop.getStateForAge(2), level, at(194, 100, 194), null);
        check.accept(count(young, DoomerCore.GREEN_TOBACCO) == 0 && count(young, DoomerCore.TOBACCO_SEEDS) == 1, "unripe tobacco returns only its seed");

        BlockPos fence = at(198, 102, 198);
        boolean everyFence = true;
        int kinds = 0;
        for (var holder : server.registryAccess().lookupOrThrow(Registries.BLOCK).getTagOrEmpty(BlockTags.WOODEN_FENCES)) {
            level.setBlock(fence, holder.value().defaultBlockState(), 3);
            level.setBlock(fence.below(), Blocks.AIR.defaultBlockState(), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DoomerCore.GREEN_TOBACCO, 2));
            use(player, level, fence, Direction.DOWN);
            everyFence &= level.getBlockState(fence.below()).is(DoomerCore.DRYING_TOBACCO) && player.getMainHandItem().getCount() == 1;
            kinds++;
        }
        check.accept(everyFence && kinds >= 12, "green leaves hang under every wooden fence type: " + kinds);
        BlockState hung = level.getBlockState(fence.below());
        check.accept(count(Block.getDrops(hung, level, fence.below(), null), DoomerCore.GREEN_TOBACCO) == 1, "a fresh bundle gives its green leaf back");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        use(player, level, fence.below(), Direction.NORTH);
        check.accept(level.getBlockState(fence.below()).is(DoomerCore.DRYING_TOBACCO), "uncured leaves stay hanging");
        for (int i = 0; i < 80; i++) {
            BlockState now = level.getBlockState(fence.below());
            if (now.isRandomlyTicking()) now.randomTick(level, fence.below(), level.getRandom());
        }
        BlockState cured = level.getBlockState(fence.below());
        check.accept(cured.getValue(DryingTobaccoBlock.AGE) == 3 && count(Block.getDrops(cured, level, fence.below(), null), DoomerCore.TOBACCO) == 1,
                "hanging leaves cure to dried tobacco over time");
        int before = player.getInventory().countItem(DoomerCore.TOBACCO);
        use(player, level, fence.below(), Direction.NORTH);
        check.accept(level.getBlockState(fence.below()).isAir() && player.getInventory().countItem(DoomerCore.TOBACCO) == before + 1,
                "dried tobacco is picked by hand");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DoomerCore.GREEN_TOBACCO));
        use(player, level, fence, Direction.DOWN);
        level.removeBlock(fence, false);
        check.accept(level.getBlockState(fence.below()).isAir(), "removing the fence takes the bundle down");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DoomerCore.GREEN_TOBACCO));
        use(player, level, at(196, 99, 196), Direction.UP);
        check.accept(level.getBlockState(at(196, 100, 196)).isAir(), "leaves only hang from wooden fences");

        var table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/simple_dungeon")));
        int rolls = 3000, withTobacco = 0, paired = 0;
        for (int i = 0; i < rolls; i++) {
            var drops = table.getRandomItems(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(fence))
                    .create(LootContextParamSets.CHEST));
            if (count(drops, DoomerCore.TOBACCO) > 0) { withTobacco++; if (count(drops, Items.PAPER) > 0) paired++; }
        }
        double share = withTobacco / (double)rolls;
        check.accept(share > .17 && share < .23 && paired == withTobacco, "about 20% of chests hold dried tobacco together with paper: " + share);

        BrewingStandMenu menu = new BrewingStandMenu(9, player.getInventory());
        var fuelSlot = menu.slots.get(4);
        check.accept(fuelSlot.mayPlace(new ItemStack(Items.OAK_LOG)) && fuelSlot.mayPlace(new ItemStack(Items.SPRUCE_PLANKS))
                && fuelSlot.mayPlace(new ItemStack(Items.BIRCH_STAIRS)) && fuelSlot.mayPlace(new ItemStack(Items.OAK_SLAB))
                && fuelSlot.mayPlace(new ItemStack(Items.STRIPPED_OAK_WOOD)) && fuelSlot.mayPlace(new ItemStack(Items.BLAZE_POWDER))
                && !fuelSlot.mayPlace(new ItemStack(Items.STONE_SLAB)) && !fuelSlot.mayPlace(new ItemStack(Items.COBBLESTONE)),
                "the brewing stand fuel slot accepts wooden blocks and blaze powder");

        // Vines hanging to the ground and hanging above it, with no crown over them.
        for (int y = 100; y <= 104; y++) level.setBlock(at(203, y, 196), Blocks.OAK_LOG.defaultBlockState(), 2);
        BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.WEST, true);
        for (int y = 101; y <= 104; y++) level.setBlock(at(204, y, 196), vine, 2 | 16);
        level.setBlock(at(204, 104, 200), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        mirror.getChunk(here.x(), here.z());
        check.accept(mirror.getBlockState(at(204, 100, 196)).is(Blocks.SNOW), "snow lies beneath vines that stop above the ground");
        check.accept(CanopySnow.veils(Blocks.WEEPING_VINES_PLANT.defaultBlockState()) && CanopySnow.veils(Blocks.TWISTING_VINES.defaultBlockState())
                && CanopySnow.veils(Blocks.CAVE_VINES.defaultBlockState()) && CanopySnow.veils(Blocks.CHORUS_PLANT.defaultBlockState())
                && CanopySnow.veils(Blocks.CHORUS_FLOWER.defaultBlockState()) && CanopySnow.veils(vine)
                && !CanopySnow.veils(Blocks.LADDER.defaultBlockState()) && !CanopySnow.veils(Blocks.STONE.defaultBlockState()),
                "vines of every kind and chorus count as growth the snow falls past");
        level.setChunkForced(here.x(), here.z(), false);
    }
}
