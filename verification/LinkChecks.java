package checks;

import hu.samuel.doomercore.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.function.BiFunction;
import java.util.function.BiConsumer;

/** Snow under crowns, and the two-way link between a world and its reflection. */
final class LinkChecks {
    private static final ChunkPos HERE = new ChunkPos(6, 6);

    private static BlockPos at(int x, int y, int z) { return new BlockPos(x, y, z); }

    private static void revive(ServerPlayer player) {
        try {
            var method = net.minecraft.world.entity.Entity.class.getDeclaredMethod("unsetRemoved");
            method.setAccessible(true);
            method.invoke(player);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static int snowUnderCrown(ServerLevel level) {
        int count = 0;
        for (int x = 97; x <= 101; x++) for (int z = 107; z <= 111; z++) if (level.getBlockState(at(x, 100, z)).is(Blocks.SNOW)) count++;
        return count;
    }

    static void run(MinecraftServer server, ServerPlayer digger, ServerPlayer reflected, BiConsumer<Boolean, String> check) {
        ServerLevel real = server.overworld(), mirror = server.getLevel(MirrorWorld.OVERWORLD);
        real.setChunkForced(HERE.x(), HERE.z(), true);
        real.getChunk(HERE.x(), HERE.z());
        for (int x = 96; x <= 111; x++) for (int z = 96; z <= 111; z++) {
            for (int y = 100; y <= 112; y++) real.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            real.setBlock(at(x, 99, z), Blocks.STONE.defaultBlockState(), 2);
        }
        real.setBlock(at(101, 99, 101), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        real.setBlock(at(101, 100, 101), Blocks.SHORT_GRASS.defaultBlockState(), 2);
        real.setBlock(at(103, 99, 103), Blocks.WATER.defaultBlockState(), 2);
        real.setBlock(at(105, 100, 105), Blocks.CHEST.defaultBlockState(), 2);
        ((ChestBlockEntity)real.getBlockEntity(at(105, 100, 105))).setItem(0, new ItemStack(Items.DIAMOND, 10));
        for (int x = 97; x <= 101; x++) for (int z = 107; z <= 111; z++)
            real.setBlock(at(x, 104, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2);
        mirror.getChunk(HERE.x(), HERE.z());
        mirror.setChunkForced(HERE.x(), HERE.z(), true);

        int sheltered = snowUnderCrown(mirror);
        check.accept(sheltered >= 15, "snow lies under a tree crown: " + sheltered + " of 25");
        for (int x = 97; x <= 101; x++) for (int z = 107; z <= 111; z++) mirror.setBlock(at(x, 100, z), Blocks.AIR.defaultBlockState(), 3);
        for (int i = 0; i < 600; i++) CanopySnow.precipitate(mirror, at(97 + i % 5, 0, 107 + i / 5 % 5), mirror.getRandom());
        check.accept(snowUnderCrown(mirror) > 18, "falling snow settles through the leaves over time");
        int dripping = 0;
        for (int x = 0; x < 40; x++) for (int z = 0; z < 40; z++) if (CanopySnow.letsThrough(x, z, 1000)) dripping++;
        check.accept(dripping > 400 && dripping < 800, "only some crown columns let flakes through at a time");
        check.accept(CanopySnow.below(mirror, 99, 105, 109, mirror.getMinY()) <= 101, "a dripping column reaches the ground below the crown");

        digger.setPos(90.5, 100, 90.5);
        reflected.setPos(90.5, 100, 90.5);
        Runnable toMirror = () -> WorldLink.arrive(mirror, HERE, 0), toReal = () -> WorldLink.arrive(real, HERE, 0);

        digger.gameMode.destroyBlock(at(109, 99, 109));
        toMirror.run();
        check.accept(mirror.getBlockState(at(109, 99, 109)).isAir(), "breaking a block in reality breaks it in the reflection");
        reflected.gameMode.destroyBlock(at(108, 99, 108));
        toReal.run();
        check.accept(real.getBlockState(at(108, 99, 108)).isAir(), "breaking a block in the reflection breaks it in reality");

        BlockPos floor = at(110, 99, 98);
        reflected.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_PLANKS, 5));
        reflected.gameMode.useItemOn(reflected, mirror, reflected.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, .5, 0), Direction.UP, floor, false));
        toReal.run();
        check.accept(real.getBlockState(floor.above()).is(Blocks.OAK_PLANKS), "a block placed on reflected snow is built in reality");
        digger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BRICKS, 5));
        BlockPos spot = at(108, 99, 98);
        digger.gameMode.useItemOn(digger, real, digger.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(spot).add(0, .5, 0), Direction.UP, spot, false));
        toMirror.run();
        check.accept(mirror.getBlockState(spot.above()).is(Blocks.BRICKS), "a block built in reality replaces reflected snow");

        check.accept(mirror.getBlockState(at(101, 100, 101)).is(Blocks.SHORT_GRASS), "plants stay as they are in the reflection");
        BlockPos drift = at(97, 100, 97);
        check.accept(mirror.getBlockState(drift).is(Blocks.SNOW) && real.getBlockState(drift).isAir(), "snow lies only where reality has air");
        reflected.gameMode.destroyBlock(drift);
        toReal.run();
        check.accept(real.getBlockState(drift).isAir() && real.getBlockState(drift.below()).is(Blocks.STONE),
                "shovelling snow never harms the real world");
        mirror.setBlock(drift, Blocks.SNOW.defaultBlockState(), 3);
        toReal.run();
        check.accept(real.getBlockState(drift).isAir(), "the reflection's snowfall never reaches reality");
        check.accept(mirror.getBlockState(at(103, 99, 103)).is(Blocks.ICE), "exposed water is frozen in the reflection");
        reflected.gameMode.destroyBlock(at(103, 99, 103));
        toReal.run();
        check.accept(real.getBlockState(at(103, 99, 103)).is(Blocks.WATER) && mirror.getBlockState(at(103, 99, 103)).is(Blocks.WATER),
                "breaking winter ice shows the real water and leaves it alone");
        WorldLink.beginAction();
        mirror.setBlock(at(106, 100, 97), Blocks.WATER.defaultBlockState(), 3);
        mirror.setBlock(at(106, 100, 97), Blocks.ICE.defaultBlockState(), 3);
        WorldLink.endAction();
        toReal.run();
        check.accept(real.getBlockState(at(106, 100, 97)).is(Blocks.WATER), "water the cold froze at once arrives as water");

        WorldLink.beginAction();
        mirror.setBlock(at(99, 100, 99), Blocks.SNOW_BLOCK.defaultBlockState(), 3);
        WorldLink.endAction();
        toReal.run();
        check.accept(real.getBlockState(at(99, 100, 99)).is(Blocks.SNOW_BLOCK), "a built snow block is a building, not weather");
        mirror.setBlock(at(98, 101, 98), Blocks.GLOWSTONE.defaultBlockState(), 3);
        toReal.run();
        check.accept(real.getBlockState(at(98, 101, 98)).isAir(), "the side nobody lives in does not change reality on its own");

        // Nobody smokes here, so reality is the side that runs: all it does shows in the reflection.
        BlockPos fire = at(96, 100, 102);
        real.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState(), 3);
        toMirror.run();
        check.accept(mirror.getBlockState(fire).equals(real.getBlockState(fire)), "a campfire appears in the same state");
        real.setBlock(fire, real.getBlockState(fire).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false), 3);
        var grill = (net.minecraft.world.level.block.entity.CampfireBlockEntity)real.getBlockEntity(fire);
        grill.getItems().set(0, new ItemStack(Items.BEEF));
        grill.setChanged();
        toMirror.run();
        check.accept(!mirror.getBlockState(fire).getValue(net.minecraft.world.level.block.CampfireBlock.LIT)
                && ((net.minecraft.world.level.block.entity.CampfireBlockEntity)mirror.getBlockEntity(fire)).getItems().get(0).is(Items.BEEF),
                "putting out a campfire and what lies on it show in the reflection without any player");
        BlockPos trickle = at(96, 100, 104);
        real.setBlock(trickle, Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 3), 2);
        real.setBlock(trickle.east(3), Blocks.LAVA.defaultBlockState(), 2);
        toMirror.run();
        check.accept(mirror.getBlockState(trickle).equals(real.getBlockState(trickle)) && mirror.getBlockState(trickle.east(3)).is(Blocks.PACKED_ICE)
                && real.getBlockState(trickle.east(3)).is(Blocks.LAVA), "running water matches, and real lava shows as ice");
        BlockPos still = at(96, 100, 108);
        real.setBlock(still, Blocks.WATER.defaultBlockState(), 2);
        toMirror.run();
        check.accept(mirror.getBlockState(still).is(Blocks.ICE), "water that appears later freezes over as well");
        real.setBlock(still, Blocks.AIR.defaultBlockState(), 2);
        toMirror.run();
        check.accept(mirror.getBlockState(still).isAir(), "the ice goes when the real water does");
        reflected.gameMode.destroyBlock(trickle.east(3));
        toReal.run();
        check.accept(real.getBlockState(trickle.east(3)).is(Blocks.LAVA), "breaking frozen lava keeps the real lava");
        check.accept(!WorldLink.live(mirror, HERE) && WorldLink.live(real, HERE) && !mirror.shouldTickBlocksAt(HERE.pack())
                && !mirror.isPositionTickingWithEntitiesLoaded(HERE.pack()), "the side that only watches runs no machines or fluids");
        mirror.addNewPlayer(reflected);
        reflected.setPos(104.5, 100, 104.5);
        check.accept(WorldLink.live(mirror, HERE) && !WorldLink.live(real, HERE) && !real.shouldTickBlocksAt(HERE.pack()),
                "a smoker alone makes the reflection the side that runs");
        mirror.setBlock(at(98, 102, 98), Blocks.SEA_LANTERN.defaultBlockState(), 3);
        toReal.run();
        check.accept(real.getBlockState(at(98, 102, 98)).is(Blocks.SEA_LANTERN), "then all it does happens in reality too");
        real.addNewPlayer(digger);
        check.accept(WorldLink.live(real, HERE) && !WorldLink.live(mirror, HERE), "with somebody in reality as well, reality runs");
        real.removePlayerImmediately(digger, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        mirror.removePlayerImmediately(reflected, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        revive(reflected);
        revive(digger);

        mirror.setChunkForced(HERE.x(), HERE.z(), true);

        BlockPos chestPos = at(105, 100, 105);
        ChestBlockEntity reflectedChest = (ChestBlockEntity)mirror.getBlockEntity(chestPos);
        WorldLink.beginAction();
        reflectedChest.setItem(0, ItemStack.EMPTY);
        reflectedChest.setItem(1, new ItemStack(Items.EMERALD, 3));
        WorldLink.endAction();
        toReal.run();
        ChestBlockEntity realChest = (ChestBlockEntity)real.getBlockEntity(chestPos);
        check.accept(realChest.getItem(0).isEmpty() && realChest.getItem(1).is(Items.EMERALD) && realChest.getItem(1).getCount() == 3,
                "both chests are one chest: nothing can be taken twice");
        ChestMenu menu = ChestMenu.threeRows(7, digger.getInventory(), realChest);
        menu.clicked(1, 0, ContainerInput.QUICK_MOVE, digger);
        toMirror.run();
        check.accept(realChest.getItem(1).isEmpty() && reflectedChest.getItem(1).isEmpty(), "taking items through a menu empties the reflected chest too");

        AABB around = new AABB(chestPos).inflate(4);
        int drops = real.getEntitiesOfClass(ItemEntity.class, around).size();
        WorldLink.beginAction();
        reflectedChest.setItem(5, new ItemStack(Items.GOLD_INGOT, 4));
        WorldLink.endAction();
        toReal.run();
        reflected.gameMode.destroyBlock(chestPos);
        toReal.run();
        check.accept(real.getBlockState(chestPos).isAir() && real.getEntitiesOfClass(ItemEntity.class, around).size() == drops,
                "breaking a chest drops its contents only once");

        real.setBlock(at(100, 99, 100), Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
        toMirror.run();
        check.accept(mirror.getBlockState(at(100, 99, 100)).is(Blocks.DIAMOND_BLOCK), "a block changed by the world itself matches");

        mirror.explode(null, 110.5, 100.2, 104.5, 2.5F, Level.ExplosionInteraction.BLOCK);
        boolean cratered = false, matching = true;
        for (int x = 108; x <= 111; x++) for (int z = 102; z <= 106; z++) if (mirror.getBlockState(at(x, 99, z)).isAir()) cratered = true;
        toReal.run();
        for (int x = 108; x <= 111; x++) for (int z = 102; z <= 106; z++)
            if (mirror.getBlockState(at(x, 99, z)).isAir() && !real.getBlockState(at(x, 99, z)).isAir()) matching = false;
        check.accept(cratered && matching, "explosions leave the same crater on both sides");

        ServerLevel mirrorNether = server.getLevel(MirrorWorld.NETHER), nether = server.getLevel(Level.NETHER);
        mirrorNether.getChunk(40, 40);
        var portal = mirrorNether.getPortalForcer().createPortal(at(648, 70, 648), Direction.Axis.X).orElseThrow();
        WorldLink.arrive(nether, ChunkPos.containing(portal.minCorner), 2);
        check.accept(nether.getBlockState(portal.minCorner).is(Blocks.NETHER_PORTAL) && nether.getBlockState(portal.minCorner.below()).is(Blocks.OBSIDIAN),
                "a generated exit portal also stands in the real Nether");

        var queue = new WorldLink.Queue();
        queue.add(new WorldLink.Edit(at(1, 2, 3), Blocks.AIR.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState(), java.util.Optional.empty(), false));
        queue.add(new WorldLink.Edit(at(1, 2, 3), Blocks.OAK_STAIRS.defaultBlockState(), Blocks.AIR.defaultBlockState(), java.util.Optional.empty(), false));
        var ops = real.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var loaded = WorldLink.Queue.CODEC.parse(ops, WorldLink.Queue.CODEC.encodeStart(ops, queue).getOrThrow()).getOrThrow();
        check.accept(loaded.edits().equals(queue.edits()) && loaded.edits().size() == 1 && loaded.edits().getFirst().before().isAir(),
                "waiting changes merge and survive saving");
        mirror.setChunkForced(HERE.x(), HERE.z(), false);
    }
}
