package hu.samuel.doomercore;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.Registry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ints.UniformGenerator;
import net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DoomerCore implements ModInitializer {
    public static final String MOD_ID = "doomercore";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(MOD_ID, path); }
    private static Item register(String name, java.util.function.Function<Item.Properties, Item> factory) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key)));
    }
    public static final Item TOBACCO = register("tobacco", Item::new);
    public static final Item CIGARETTE = register("cigarette", Item::new);
    public static final Item LIT_CIGARETTE = register("lit_cigarette", LitCigaretteItem::new);
    /** Damage value of a lit cigarette at the moment it was last ignited. */
    public static final net.minecraft.core.component.DataComponentType<Integer> IGNITED_AT = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE, id("ignited_at"), net.minecraft.core.component.DataComponentType.<Integer>builder()
                    .persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    public static final Item BARLEY = register("barley", Item::new);
    public static final Block BARLEY_CROP = Registry.register(BuiltInRegistries.BLOCK, id("barley_crop"),
            new BarleyCrop(BlockBehaviour.Properties.ofFullCopy(Blocks.WHEAT)
                    .setId(ResourceKey.create(Registries.BLOCK, id("barley_crop")))));
    public static final Item BARLEY_SEEDS = register("barley_seeds", p -> new BlockItem(BARLEY_CROP, p.useItemDescriptionPrefix()));
    public static final Item BEER = register("beer", BeerItem::new);
    public static final Block TOBACCO_CROP = Registry.register(BuiltInRegistries.BLOCK, id("tobacco_crop"),
            new TobaccoCrop(BlockBehaviour.Properties.ofFullCopy(Blocks.WHEAT)
                    .setId(ResourceKey.create(Registries.BLOCK, id("tobacco_crop")))));
    public static final Item TOBACCO_SEEDS = register("tobacco_seeds", p -> new BlockItem(TOBACCO_CROP, p.useItemDescriptionPrefix()));
    public static final Block DRYING_TOBACCO = Registry.register(BuiltInRegistries.BLOCK, id("drying_tobacco"),
            new DryingTobaccoBlock(BlockBehaviour.Properties.of().noCollision().noOcclusion().instabreak().randomTicks()
                    .sound(SoundType.CROP).setId(ResourceKey.create(Registries.BLOCK, id("drying_tobacco")))));
    public static final Item GREEN_TOBACCO = register("green_tobacco_leaf", GreenTobaccoItem::new);
    public static final Block SNOW_CAP = Registry.register(BuiltInRegistries.BLOCK, id("snow_cap"),
            new SnowCapBlock(BlockBehaviour.Properties.of().replaceable().noCollision().noOcclusion().dynamicShape()
                    .strength(.1F).requiresCorrectToolForDrops().sound(SoundType.SNOW)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.POPPED)
                    .mapColor(net.minecraft.world.level.material.MapColor.SNOW)
                    .setId(ResourceKey.create(Registries.BLOCK, id("snow_cap")))));
    /** Beer bottles and water bottles stack this high. */
    public static final int BOTTLE_STACK = 64;
    public static int maxStackSize(ItemStack stack) {
        int usual = stack.getOrDefault(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1);
        if (!stack.is(Items.POTION)) return usual;
        var inside = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        return inside != null && inside.is(net.minecraft.world.item.alchemy.Potions.WATER) && inside.customEffects().isEmpty()
                ? Math.max(usual, BOTTLE_STACK) : usual;
    }
    /** Wood burnt in the brewing stand while beer brews. */
    public static final net.minecraft.tags.TagKey<Item> BEER_FUEL = net.minecraft.tags.TagKey.create(Registries.ITEM, id("beer_fuel"));
    public static final net.minecraft.core.particles.SimpleParticleType CIGARETTE_SMOKE = Registry.register(
            BuiltInRegistries.PARTICLE_TYPE, id("cigarette_smoke"),
            net.fabricmc.fabric.api.particle.v1.FabricParticleTypes.simple());
    public static final Holder<MobEffect> DOOMER = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
            id("doomer_core"), new MobEffect(MobEffectCategory.NEUTRAL, 0x60696a) {});
    public static final java.util.List<Holder<MobEffect>> DRUNK_STAGES = java.util.stream.Stream.of("buzzed", "tipsy", "drunk", "wasted", "legless")
            .map(name -> effect(name, MobEffectCategory.NEUTRAL, 0xc98a2b)).toList();
    public static final Holder<MobEffect> HANGOVER = effect("hangover", MobEffectCategory.HARMFUL, 0x8a8f5a);
    private static Holder<MobEffect> effect(String name, MobEffectCategory category, int colour) {
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id(name), new MobEffect(category, colour) {});
    }
    /** Smoking takes the edge off hunger: exhaustion builds at half the pace while the effect lasts. */
    public static final float SMOKER_APPETITE = .5F;
    public static float appetite(ServerPlayer player) { return session(player).remaining > 0 ? SMOKER_APPETITE : 1; }

    @Override public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(Packets.Light.TYPE, Packets.Light.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Packets.State.TYPE, Packets.State.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Packets.Booze.TYPE, Packets.Booze.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Packets.AimSnow.TYPE, Packets.AimSnow.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Packets.Redraw.TYPE, Packets.Redraw.CODEC);
        UnderSnow.register();
        // In line with the digging packets that follow it.
        ServerPlayNetworking.registerGlobalReceiver(Packets.AimSnow.TYPE, (packet, ctx) -> ctx.server().execute(
                () -> session(ctx.player()).aimedSnow = packet.snow() ? packet.pos() : null));
        lockWhileDowned();
        ServerPlayNetworking.registerGlobalReceiver(Packets.Light.TYPE, (packet, ctx) -> ctx.server().execute(() -> light(ctx.player())));
        ServerTickEvents.END_SERVER_TICK.register(DoomerCore::tick);
        ServerTickEvents.END_SERVER_TICK.register(WorldLink::tick);
        ServerTickEvents.END_SERVER_TICK.register(Residents::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof net.minecraft.world.entity.item.ItemEntity dropped && dropped.getItem().is(LIT_CIGARETTE))
                dropped.setItem(LitCigaretteItem.extinguish(dropped.getItem()));
        });
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> MirrorWorld.onLoad(level, chunk));
        ServerChunkEvents.CHUNK_UNLOAD.register(MirrorWorld::onUnload);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("ingredients")))
                .register(out -> { out.accept(TOBACCO); out.accept(GREEN_TOBACCO); out.accept(TOBACCO_SEEDS); out.accept(CIGARETTE); out.accept(BARLEY); out.accept(BARLEY_SEEDS); });
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("food_and_drinks")))
                .register(out -> out.accept(BEER));
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            String path = key.identifier().getPath();
            // Chests of other mods' structures count too; mob and plant drops stay vanilla only.
            if (!path.startsWith("chests/") && !key.identifier().getNamespace().equals("minecraft")) return;
            if (path.startsWith("chests/")) {
                // Dried tobacco turns up together with paper: one roll for the nested table that holds both.
                table.withPool(LootPool.lootPool().when(LootItemRandomChanceCondition.randomChance(.2F))
                        .add(net.minecraft.world.level.storage.loot.entries.NestedLootTable.inlineLootTable(
                                net.minecraft.world.level.storage.loot.LootTable.lootTable()
                                        .withPool(LootPool.lootPool().add(counted(TOBACCO, 1, 3)))
                                        .withPool(LootPool.lootPool().add(counted(Items.PAPER, 1, 3))).build())));
                table.withPool(pool(TOBACCO_SEEDS, .12F, 1, 3));
                table.withPool(pool(BARLEY_SEEDS, .18F, 1, 4));
                table.withPool(pool(BARLEY, .16F, 1, 4));
            } else if (path.equals("entities/zombie") || path.equals("entities/husk") || path.equals("entities/drowned") || path.equals("entities/zombie_villager")) {
                table.withPool(pool(TOBACCO, .07F, 1, 2));
            } else if (path.equals("blocks/short_grass") || path.equals("blocks/tall_grass") || path.equals("blocks/fern")) {
                table.withPool(pool(BARLEY_SEEDS, .045F, 1, 1));
                table.withPool(pool(TOBACCO_SEEDS, .03F, 1, 1));
            }
        });
        LOGGER.info("Doomer-core initialized for Minecraft 26.3");
    }

    /** Nobody uses or hits anything while passed out. */
    private static void lockWhileDowned() {
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) -> refuse(player));
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> refuse(player));
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> refuse(player));
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> refuse(player));
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> refuse(player));
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
                !(player instanceof ServerPlayer server && Intoxication.downed(server)));
    }
    private static net.minecraft.world.InteractionResult refuse(net.minecraft.world.entity.player.Player player) {
        return player instanceof ServerPlayer server && Intoxication.downed(server)
                ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS;
    }
    private static LootPool.Builder pool(Item item, float chance, int min, int max) {
        return LootPool.lootPool().when(LootItemRandomChanceCondition.randomChance(chance)).add(counted(item, min, max));
    }
    private static net.minecraft.world.level.storage.loot.entries.UniformContainerBase.Builder<?> counted(Item item, int min, int max) {
        return LootItem.lootTableItem(item).apply(SetItemCountFunction.setCount(Holder.direct(
                new UniformGenerator(Holder.direct(new ConstantValue(min)), Holder.direct(new ConstantValue(max))))));
    }
    public static Session session(ServerPlayer player) { return ((SessionAccess)player).doomercore$session(); }

    public static boolean light(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isUsingItem() || Intoxication.downed(player)) return false;
        ItemStack cigarette = player.getOffhandItem(), lighter = player.getMainHandItem();
        boolean fromInventory = cigarette.is(LIT_CIGARETTE);
        if (fromInventory) cigarette = longestSpare(player);
        if (!cigarette.is(CIGARETTE) || !lighter.is(Items.FLINT_AND_STEEL)) return false;
        Session s = session(player);
        long now = player.level().getGameTime();
        if (s.lastLight != Long.MIN_VALUE && now - s.lastLight < 60) return false;
        if (MirrorWorld.shadowFor(player.level().dimension()) == null && !MirrorWorld.isShadow(player.level())) return false;
        s.lastLight = now;
        if (s.remaining <= 0 && !s.inside) {
            s.age = 0;
            s.origin = MirrorWorld.isShadow(player.level()) ? MirrorWorld.originFor(player.level().dimension()) : player.level().dimension();
        }
        s.extend(LitCigaretteItem.timeLeft(cigarette));
        s.cigaretteExhausted = false;
        ItemStack ignited = LitCigaretteItem.ignite(cigarette);
        cigarette.shrink(1);
        player.setItemInHand(InteractionHand.OFF_HAND, ignited);
        if (!fromInventory && !cigarette.isEmpty()) {
            ItemStack rest = cigarette.copy();
            if (!player.getInventory().add(rest)) player.spawnAtLocation(player.level(), rest);
        }
        lighter.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        player.level().playSound(null, player.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, .65F, .75F);
        updateEffect(player, s);
        sync(player);
        return true;
    }

    private static ItemStack longestSpare(ServerPlayer player) {
        ItemStack best = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack candidate = player.getInventory().getItem(i);
            if (candidate.is(CIGARETTE) && (best.isEmpty() || candidate.getDamageValue() < best.getDamageValue())) best = candidate;
        }
        return best;
    }

    /** Puts out every lit cigarette the player can reach, except the one burning in the offhand. */
    private static void extinguishStrays(ServerPlayer player, Session s) {
        ItemStack smoking = s.remaining > 0 ? player.getOffhandItem() : null;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack != smoking && stack.is(LIT_CIGARETTE)) inventory.setItem(i, LitCigaretteItem.extinguish(stack));
        }
        for (var slot : player.containerMenu.slots) {
            ItemStack stack = slot.getItem();
            if (stack != smoking && stack.is(LIT_CIGARETTE)) slot.set(LitCigaretteItem.extinguish(stack));
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (carried.is(LIT_CIGARETTE)) player.containerMenu.setCarried(LitCigaretteItem.extinguish(carried));
    }

    /** Burns in lockstep with the session timer, and only while smoked in the offhand. */
    private static void burnCigarette(ServerPlayer player, Session s) {
        ItemStack held = player.getOffhandItem();
        if (!held.is(LIT_CIGARETTE)) return;
        if (held.getDamageValue() + 1 < held.getMaxDamage()) held.setDamageValue(held.getDamageValue() + 1);
        else { held.shrink(1); s.cigaretteExhausted = true; }
    }

    public static void updateEffect(ServerPlayer player, Session s) {
        if (s.remaining > 0) player.addEffect(new MobEffectInstance(DOOMER, s.remaining, 0, false, false, true));
    }

    public static void cancel(ServerPlayer player) {
        Session s = session(player);
        if (s.remaining == 0 && !s.inside && !MirrorWorld.isShadow(player.level())) return;
        float strength = s.strength();
        s.remaining = 0;
        s.fadeFrom = strength;
        s.fadeOut = 1;
        s.cigaretteExhausted = false;
        s.lastLight = Long.MIN_VALUE;
        player.removeEffect(DOOMER);
        extinguishStrays(player, s);
        if (s.inside || MirrorWorld.isShadow(player.level())) MirrorWorld.leave(player, s);
        sync(player);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) tickPlayer(player);
        MirrorWorld.tick(server);
    }

    public static void tickPlayer(ServerPlayer player) {
            Session s = session(player);
            Intoxication.tick(player, s);
            if (s.inside && !MirrorWorld.isShadow(player.level())) {
                s.inside = false;
                s.origin = player.level().dimension();
            }
            if (MirrorWorld.isShadow(player.level()) && !s.inside) {
                s.origin = MirrorWorld.originFor(player.level().dimension());
                s.inside = true;
                if (s.remaining <= 0) cancel(player);
            }
            if (!player.isAlive()) { s.remaining = 0; s.fadeOut = 0; s.inside = false; return; }
            if (s.remaining > 0 && ((!player.getOffhandItem().is(LIT_CIGARETTE) && !s.cigaretteExhausted)
                    || !player.hasEffect(DOOMER))) cancel(player);
            if (s.remaining > 0) {
                burnCigarette(player, s);
                s.remaining--; s.age++;
                if (!s.inside && s.age >= 140 && s.blackout == 0) MirrorWorld.enter(player, s);
                if (s.remaining == 0) {
                    s.fadeFrom = Math.min(1, s.age / (float)Session.TRANSITION);
                    s.fadeOut = 1;
                    player.removeEffect(DOOMER);
                    MirrorWorld.leave(player, s);
                }
                else if (s.age % 40 == 0) updateEffect(player, s);
            } else if (s.fadeOut > 0) {
                if (++s.fadeOut > Session.TRANSITION) {
                    s.fadeOut = 0; s.age = 0;
                    player.removeEffect(DOOMER);
                }
            }
            extinguishStrays(player, s);
            if ((s.remaining > 0 || s.fadeOut > 0 || s.age == 0) && player.tickCount % 10 == 0) sync(player);
    }

    public static void sync(ServerPlayer player) {
        Session s = session(player);
        ItemStack held = player.getOffhandItem();
        Packets.State packet = new Packets.State(player.getId(), s.remaining, s.age, s.fadeOut, s.fadeFrom,
                s.inside, player.level().dimension(), held.is(LIT_CIGARETTE), held.is(LIT_CIGARETTE) ? LitCigaretteItem.smokeTime(held) : 0);
        if (ServerPlayNetworking.canSend(player, Packets.State.TYPE)) ServerPlayNetworking.send(player, packet);
        for (ServerPlayer observer : PlayerLookup.tracking(player))
            if (ServerPlayNetworking.canSend(observer, Packets.State.TYPE)) ServerPlayNetworking.send(observer, packet);
    }
}
