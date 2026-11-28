package checks;

import hu.samuel.doomercore.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.EffectCommands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Barley bread, the smoker's appetite, drunkenness, blackout and hangover. */
final class BoozeChecks {
    private static void ticks(ServerPlayer p, int count) { for (int i = 0; i < count; i++) DoomerCore.tickPlayer(p); }
    private static void drink(ServerPlayer p, ItemStack drink) {
        p.setItemInHand(InteractionHand.MAIN_HAND, drink.copy().finishUsingItem(p.level(), p));
    }
    private static void beers(ServerPlayer p, int count) {
        for (int i = 0; i < count; i++) { drink(p, new ItemStack(DoomerCore.BEER)); ticks(p, 32); }
    }
    /** The stage shown, 0 for none and -1 if several show at once. */
    private static int shown(ServerPlayer p) {
        int found = 0;
        for (int i = 0; i < DoomerCore.DRUNK_STAGES.size(); i++)
            if (p.hasEffect(DoomerCore.DRUNK_STAGES.get(i))) found = found == 0 ? i + 1 : -1;
        return found;
    }
    private static float exhaustion(ServerPlayer p, float amount) {
        try {
            var field = net.minecraft.world.food.FoodData.class.getDeclaredField("exhaustionLevel");
            field.setAccessible(true);
            field.setFloat(p.getFoodData(), 0);
            p.causeFoodExhaustion(amount);
            return field.getFloat(p.getFoodData());
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    static void run(MinecraftServer server, Supplier<ServerPlayer> players, BiConsumer<Boolean, String> check) {
        ServerLevel level = server.overworld();
        ServerPlayer p = players.get();
        Session s = DoomerCore.session(p);

        var grid = CraftingInput.of(3, 1, List.of(new ItemStack(DoomerCore.BARLEY), new ItemStack(DoomerCore.BARLEY), new ItemStack(DoomerCore.BARLEY)));
        var recipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level);
        check.accept(recipe.isPresent() && recipe.get().value().assemble(grid).is(Items.BREAD), "three barley make bread");
        check.accept(server.getAdvancements().get(DoomerCore.id("recipes/bread_from_barley")) != null, "picking up barley unlocks the bread recipe");

        check.accept(exhaustion(p, 3) == 3, "hunger builds at the vanilla pace without a cigarette");
        int food = p.getFoodData().getFoodLevel();
        s.remaining = 100;
        check.accept(exhaustion(p, 3) == 1.5F && p.getFoodData().getFoodLevel() == food, "smoking halves how fast hunger builds and adds no food");
        s.remaining = 0;
        check.accept(exhaustion(p, 3) == 3, "the appetite returns when the effect ends");

        check.accept(Intoxication.stage(0) == 0 && Intoxication.stage(1) == 1 && Intoxication.stage(2 * Intoxication.BEER_TICKS) == 1
                && Intoxication.stage(3 * Intoxication.BEER_TICKS) == 2 && Intoxication.stage(9 * Intoxication.BEER_TICKS) == 5, "stage thresholds");
        drink(p, new ItemStack(DoomerCore.BEER));
        check.accept(shown(p) == 1 && Math.abs(p.getEffect(DoomerCore.DRUNK_STAGES.get(0)).getDuration() - 2400) <= 1,
                "one beer leaves the drinker buzzed for two minutes");
        ticks(p, 2400);
        check.accept(shown(p) == 0 && s.alcohol == 0, "the buzz is gone after two minutes");
        boolean steps = true;
        int[] expected = {1, 1, 2, 2, 3, 3, 4, 4, 5};
        for (int i = 0; i < 9; i++) { beers(p, 1); steps &= shown(p) == expected[i]; }
        check.accept(steps && s.blackout == 0, "quick beers climb through buzzed, tipsy, drunk, wasted and legless");
        drink(p, new ItemStack(Items.MILK_BUCKET));
        ticks(p, 1);
        check.accept(shown(p) == 5, "milk does not sober anyone up");
        ticks(p, 2400 * 2);
        check.accept(shown(p) == 4 || shown(p) == 3, "drunkenness wears off one stage at a time");
        s.alcohol = 0;
        ticks(p, 1);
        boolean mild = true;
        for (int i = 0; i < 12; i++) { drink(p, new ItemStack(DoomerCore.BEER)); mild &= shown(p) == 1; ticks(p, 2400); }
        check.accept(mild && s.blackout == 0, "slow drinking never gets past buzzed");

        // Ten quick beers while in the reflection.
        ServerPlayer d = players.get();
        Session ds = DoomerCore.session(d);
        d.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        d.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(DoomerCore.CIGARETTE));
        DoomerCore.light(d);
        ticks(d, 200);
        check.accept(MirrorWorld.isShadow(d.level()), "the drinker starts out in the reflection");
        beers(d, 9);
        check.accept(ds.blackout == 0 && MirrorWorld.isShadow(d.level()), "nine beers do not black anyone out");
        Vec3 spot = d.position();
        drink(d, new ItemStack(DoomerCore.BEER));
        check.accept(ds.blackout == 1 && shown(d) == 0, "the tenth quick beer starts a blackout");
        d.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DoomerCore.BEER));
        InteractionResult use = d.gameMode.useItem(d, d.level(), d.getMainHandItem(), InteractionHand.MAIN_HAND);
        check.accept(use == InteractionResult.FAIL, "nothing can be used while passed out");
        d.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        ds.lastLight = Long.MIN_VALUE;
        check.accept(!DoomerCore.light(d), "no cigarette can be lit while passed out");
        ticks(d, Intoxication.FADE - 2);
        check.accept(MirrorWorld.isShadow(d.level()), "the drinker stays put while the screen darkens");
        ticks(d, 2);
        check.accept(d.level() == level && d.position().equals(spot) && ds.remaining == 0 && ds.alcohol == 0,
                "in the dark the drinker returns to reality at the same spot");
        boolean stub = false;
        for (int i = 0; i < d.getInventory().getContainerSize(); i++) stub |= d.getInventory().getItem(i).is(DoomerCore.CIGARETTE);
        stub |= d.getOffhandItem().is(DoomerCore.CIGARETTE);
        check.accept(stub && !d.getOffhandItem().is(DoomerCore.LIT_CIGARETTE), "the cigarette goes out and keeps its unsmoked part");
        int length = 0;
        boolean early = false;
        while (ds.blackout > 0 && length < 600) {
            ticks(d, 1);
            length++;
            early |= ds.blackout > 0 && ds.blackout <= Intoxication.WAKE && ds.hangover > 0;
        }
        check.accept(ds.blackout == 0 && !early && length >= Intoxication.END - Intoxication.FADE,
                "the drinker wakes and gets up, held in the dark until loaded: " + length);
        check.accept(d.hasEffect(DoomerCore.HANGOVER) && ds.hangover > Intoxication.HANGOVER_TICKS - Intoxication.END && shown(d) == 0,
                "waking up brings a ten minute hangover");

        int sore = ds.hangover;
        drink(d, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        check.accept(ds.hangover == sore - Intoxication.SIP_TICKS, "a bottle of water eases a quarter of the hangover");
        ticks(d, 1);
        drink(d, new ItemStack(Items.MILK_BUCKET));
        ticks(d, 1);
        check.accept(ds.hangover == sore - 2 * Intoxication.SIP_TICKS - 2 && d.hasEffect(DoomerCore.HANGOVER)
                && Math.abs(d.getEffect(DoomerCore.HANGOVER).getDuration() - ds.hangover) <= 40, "milk helps as much without wiping it at once");
        drink(d, PotionContents.createItemStack(Items.POTION, Potions.HEALING));
        check.accept(ds.hangover == sore - 2 * Intoxication.SIP_TICKS - 2, "other potions do not count as water");
        drink(d, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        drink(d, new ItemStack(Items.MILK_BUCKET));
        ticks(d, 1);
        check.accept(ds.hangover == 0 && !d.hasEffect(DoomerCore.HANGOVER), "four drinks of water or milk clear the hangover");
        ds.hangover = Intoxication.HANGOVER_TICKS;
        ticks(d, Intoxication.HANGOVER_TICKS);
        check.accept(ds.hangover == 0 && !d.hasEffect(DoomerCore.HANGOVER), "an untreated hangover passes after ten minutes");

        ds.alcohol = 5000; ds.hangover = 700; ds.blackout = 90;
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
        ds.save(out);
        Session loaded = new Session();
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), out.buildResult()));
        check.accept(loaded.alcohol == 5000 && loaded.hangover == 700 && loaded.blackout == 90, "drunkenness survives saving");
        ServerPlayer kept = players.get(), reborn = players.get();
        kept.restoreFrom(d, true);
        reborn.restoreFrom(d, false);
        check.accept(DoomerCore.session(kept).hangover == 700 && DoomerCore.session(reborn).hangover == 0 && DoomerCore.session(reborn).alcohol == 0,
                "the state follows a kept player and ends with death");
        ds.blackout = 0;
        ticks(d, 1);
        try {
            var clear = EffectCommands.class.getDeclaredMethod("clearEffects", net.minecraft.commands.CommandSourceStack.class, java.util.Collection.class);
            clear.setAccessible(true);
            clear.invoke(null, server.createCommandSourceStack().withSuppressedOutput(), List.of(d));
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        ticks(d, 1);
        check.accept(ds.alcohol == 0 && ds.hangover == 0 && shown(d) == 0 && !d.hasEffect(DoomerCore.HANGOVER), "the effect command sobers up");
    }
}
