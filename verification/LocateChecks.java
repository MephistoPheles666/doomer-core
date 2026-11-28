package checks;

import hu.samuel.doomercore.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** /locate in the reflections, and bottles that stack. */
final class LocateChecks {
    /** The command's own result, which is the distance found, or -1 when nothing was. */
    private static int run(MinecraftServer server, ServerLevel level, BlockPos from, String command) {
        int[] found = {-1};
        CommandSourceStack source = server.createCommandSourceStack().withLevel(level).withPosition(Vec3.atCenterOf(from))
                .withSuppressedOutput().withCallback((success, result) -> { if (success) found[0] = result; });
        server.getCommands().performPrefixedCommand(source, command);
        return found[0];
    }

    private static ItemStack potion(net.minecraft.core.Holder<Potion> kind, int count) {
        ItemStack stack = PotionContents.createItemStack(Items.POTION, kind);
        stack.setCount(count);
        return stack;
    }

    private static int count(ServerPlayer p, java.util.function.Predicate<ItemStack> wanted) {
        int total = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (wanted.test(p.getInventory().getItem(i))) total += p.getInventory().getItem(i).getCount();
        return total;
    }

    static void run(MinecraftServer server, Supplier<ServerPlayer> players, BiConsumer<Boolean, String> check) {
        ServerLevel real = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        ServerLevel nether = server.getLevel(Level.NETHER), coldNether = server.getLevel(MirrorWorld.NETHER);
        ServerLevel end = server.getLevel(Level.END), coldEnd = server.getLevel(MirrorWorld.END);

        BlockPos here = new BlockPos(0, 70, 0);
        for (String structure : new String[]{"minecraft:fortress", "minecraft:bastion_remnant", "#minecraft:ruined_portal"}) {
            int there = run(server, nether, here, "locate structure " + structure);
            int cold = run(server, coldNether, here, "locate structure " + structure);
            check.accept(cold == there, "/locate structure " + structure + " finds in the cold Nether what is in the real one: " + cold);
        }
        check.accept(run(server, coldNether, here, "locate structure minecraft:fortress") >= 0, "a fortress is found from the cold Nether");
        int village = run(server, real, here, "locate structure #minecraft:village");
        check.accept(village >= 0 && run(server, mirror, here, "locate structure #minecraft:village") == village,
                "villages are found from the cold Overworld: " + village);
        int city = run(server, end, new BlockPos(1500, 70, 0), "locate structure minecraft:end_city");
        check.accept(run(server, coldEnd, new BlockPos(1500, 70, 0), "locate structure minecraft:end_city") == city,
                "end cities are looked up the same way from the cold End: " + city);

        // Biomes: the same answer from both sides, by the usual name, by a tag and by the frozen name.
        String found = null;
        int checked = 0;
        for (String biome : new String[]{"nether_wastes", "crimson_forest", "warped_forest", "soul_sand_valley", "basalt_deltas"}) {
            int there = run(server, nether, here, "locate biome minecraft:" + biome);
            check.accept(run(server, coldNether, here, "locate biome minecraft:" + biome) == there
                    && run(server, coldNether, here, "locate biome doomercore:frozen/" + biome) == there,
                    "/locate biome " + biome + " works from the cold Nether by both of its names: " + there);
            if (there >= 0) checked++;
            // The farthest one, so that finding it takes a real search.
            if (there > 0) found = biome;
        }
        check.accept(checked >= 3 && found != null, "several Nether biomes are found: " + checked);
        check.accept(run(server, coldNether, here, "locate biome #minecraft:is_nether") == run(server, nether, here, "locate biome #minecraft:is_nether")
                && run(server, coldNether, here, "locate biome #minecraft:is_nether") >= 0, "biome tags work in the reflection");
        String sought = found;
        var spot = coldNether.findClosestBiome3d(biome -> biome.unwrapKey()
                .map(key -> key.identifier().getPath().equals(sought)).orElse(false), here, 6400, 32, 64);
        BlockPos at = spot.getFirst();
        coldNether.getChunk(at.getX() >> 4, at.getZ() >> 4);
        // The stored biome of that very cell; getBiome blurs the borders between neighbouring cells.
        check.accept(coldNether.getNoiseBiome(at.getX() >> 2, at.getY() >> 2, at.getZ() >> 2).unwrapKey()
                .map(key -> key.identifier().equals(DoomerCore.id("frozen/" + sought))).orElse(false),
                "the frozen form of the biome really is at the place found: " + sought + " " + spot.getFirst().toShortString());
        check.accept(run(server, coldEnd, here, "locate biome minecraft:end_highlands") == run(server, end, here, "locate biome minecraft:end_highlands")
                && run(server, coldEnd, here, "locate biome minecraft:end_highlands") >= 0, "End biomes are found from the cold End");
        check.accept(run(server, mirror, here, "locate biome minecraft:plains") == run(server, real, here, "locate biome minecraft:plains")
                && run(server, mirror, here, "locate biome minecraft:plains") >= 0
                && run(server, mirror, here, "locate biome minecraft:desert") == run(server, real, here, "locate biome minecraft:desert"),
                "the cold Overworld answers for biomes exactly as reality does");

        // A point of interest in a chunk nobody has ever visited in the reflection.
        BlockPos desk = new BlockPos(3210, 100, 3210);
        real.getChunk(desk.getX() >> 4, desk.getZ() >> 4);
        real.setBlock(desk.below(), Blocks.STONE.defaultBlockState(), 3);
        real.setBlock(desk, Blocks.LECTERN.defaultBlockState(), 3);
        int distance = run(server, mirror, desk.offset(30, 0, 0), "locate poi minecraft:librarian");
        check.accept(distance == 30 && run(server, real, desk.offset(30, 0, 0), "locate poi minecraft:librarian") == 30,
                "/locate poi finds a workstation from the reflection without having been there: " + distance);
        check.accept(run(server, mirror, desk, "locate poi minecraft:nether_portal") == run(server, real, desk, "locate poi minecraft:nether_portal"),
                "points of interest are the same on both sides");
        real.setBlock(desk, Blocks.AIR.defaultBlockState(), 3);
        check.accept(run(server, mirror, desk, "locate poi minecraft:librarian") != 0, "a removed workstation is no longer found");

        ServerPlayer p = players.get();
        check.accept(new ItemStack(DoomerCore.BEER).getMaxStackSize() == 64 && potion(Potions.WATER, 1).getMaxStackSize() == 64
                && potion(Potions.WATER, 1).isStackable(), "beer and water bottles stack to 64");
        check.accept(potion(Potions.AWKWARD, 1).getMaxStackSize() == 1 && potion(Potions.HEALING, 1).getMaxStackSize() == 1
                && PotionContents.createItemStack(Items.SPLASH_POTION, Potions.WATER).getMaxStackSize() == 1
                && new ItemStack(Items.POTION).getMaxStackSize() == 1, "other potions still do not stack");
        var ops = server.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        ItemStack saved = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, potion(Potions.WATER, 64)).getOrThrow()).getOrThrow();
        check.accept(saved.getCount() == 64 && ItemStack.validateStrict(saved).isSuccess(), "a full stack of water bottles survives saving");
        p.getInventory().clearContent();
        p.getInventory().add(potion(Potions.WATER, 40));
        p.getInventory().add(potion(Potions.WATER, 30));
        check.accept(p.getInventory().getItem(0).getCount() == 64 && p.getInventory().getItem(1).getCount() == 6,
                "picked up water bottles merge");

        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, potion(Potions.WATER, 5));
        ItemStack after = p.getMainHandItem().finishUsingItem(p.level(), p);
        p.setItemInHand(InteractionHand.MAIN_HAND, after);
        check.accept(count(p, s -> s.is(Items.POTION)) == 4 && count(p, s -> s.is(Items.GLASS_BOTTLE)) == 1,
                "drinking one water bottle out of a stack keeps the others and returns one glass bottle");
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DoomerCore.BEER, 40));
        p.setItemInHand(InteractionHand.MAIN_HAND, p.getMainHandItem().finishUsingItem(p.level(), p));
        check.accept(count(p, s -> s.is(DoomerCore.BEER)) == 39 && count(p, s -> s.is(Items.GLASS_BOTTLE)) == 1,
                "drinking one beer out of a stack keeps the others");
        Intoxication.forget(p, true, true);
        p.getInventory().clearContent();
        p.getInventory().add(potion(Potions.WATER, 3));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.GLASS_BOTTLE, 2));
        p.setItemInHand(InteractionHand.OFF_HAND, ItemUtils.createFilledResult(p.getOffhandItem(), p, potion(Potions.WATER, 1)));
        check.accept(count(p, s -> s.is(Items.POTION)) == 4 && p.getOffhandItem().is(Items.GLASS_BOTTLE) && p.getOffhandItem().getCount() == 1,
                "a freshly filled bottle joins the stack");

        p.getInventory().clearContent();
        BrewingStandMenu menu = new BrewingStandMenu(9, p.getInventory());
        p.getInventory().setItem(9, potion(Potions.WATER, 64));
        for (int slot = 0; slot < menu.slots.size(); slot++)
            if (menu.slots.get(slot).container == p.getInventory() && menu.slots.get(slot).getItem().is(Items.POTION)) {
                menu.clicked(slot, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, p);
                break;
            }
        check.accept(menu.slots.get(0).getItem().getCount() == 1 && menu.slots.get(1).getItem().getCount() == 1
                && menu.slots.get(2).getItem().getCount() == 1 && count(p, s -> s.is(Items.POTION)) == 61,
                "a brewing stand still takes one water bottle per slot");
    }
}
