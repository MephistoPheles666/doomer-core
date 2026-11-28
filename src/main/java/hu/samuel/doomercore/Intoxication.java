package hu.samuel.doomercore;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import java.util.List;

/** Drunkenness that builds with quick drinking, the blackout it ends in and the hangover after it. */
public final class Intoxication {
    /** One beer wears off in two minutes, so only quick drinking stacks. */
    public static final int BEER_TICKS = 2400;
    public static final int BLACKOUT_BEERS = 10;
    /** Blackout timeline: down and dark by FADE, waking from WAKE, clear at CLEAR, up from RISE, free at END. */
    public static final int FADE = 60, WAKE = 80, CLEAR = WAKE + FADE, RISE = 120, END = 180;
    public static final int HANGOVER_TICKS = 12000;
    /** Four drinks of water or milk clear a whole hangover. */
    public static final int SIP_TICKS = HANGOVER_TICKS / 4;
    private static final int LOADING_PATIENCE = 200;

    /** 0 sober, then buzzed, tipsy, drunk, wasted and legless. */
    public static int stage(int alcohol) {
        int beers = (alcohol + BEER_TICKS - 1) / BEER_TICKS;
        return beers <= 0 ? 0 : Math.min(5, (beers + 1) / 2);
    }

    public static boolean downed(ServerPlayer player) { return DoomerCore.session(player).blackout > 0; }

    public static void drink(ServerPlayer player) {
        Session s = DoomerCore.session(player);
        if (s.blackout > 0) return;
        s.alcohol += BEER_TICKS;
        if (s.alcohol > (BLACKOUT_BEERS - 1) * BEER_TICKS) collapse(player, s);
        refresh(player, s);
        sync(player);
    }

    private static void collapse(ServerPlayer player, Session s) {
        s.blackout = 1;
        s.darkWait = 0;
        player.stopRiding();
        player.stopFallFlying();
        player.setSprinting(false);
        if (player.getAbilities().flying) { player.getAbilities().flying = false; player.onUpdateAbilities(); }
        player.closeContainer();
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, .5F, .7F);
    }

    public static boolean hydrates(ItemStack stack) {
        if (stack.is(Items.MILK_BUCKET)) return true;
        var potion = stack.get(DataComponents.POTION_CONTENTS);
        return stack.is(Items.POTION) && potion != null && potion.is(Potions.WATER);
    }

    public static void hydrate(ServerPlayer player) {
        Session s = DoomerCore.session(player);
        if (s.hangover <= 0) return;
        s.hangover = Math.max(0, s.hangover - SIP_TICKS);
        refresh(player, s);
        sync(player);
    }

    public static void tick(ServerPlayer player, Session s) {
        if (!player.isAlive()) {
            s.alcohol = s.blackout = s.hangover = 0;
            if (s.boozeSent) sync(player);
            return;
        }
        if (s.blackout > 0) advance(player, s);
        else {
            if (s.alcohol > 0) s.alcohol--;
            if (s.hangover > 0) s.hangover--;
        }
        refresh(player, s);
        boolean active = s.alcohol > 0 || s.blackout > 0 || s.hangover > 0;
        if (s.blackout > 0 || (active ? player.tickCount % 20 == 0 : s.boozeSent)) sync(player);
    }

    private static void advance(ServerPlayer player, Session s) {
        // The dark lasts until the client has loaded the world it wakes up in.
        if (s.blackout == WAKE && !player.connection.hasClientLoaded() && ++s.darkWait < LOADING_PATIENCE) return;
        s.blackout++;
        if (s.blackout == FADE) {
            s.alcohol = 0;
            DoomerCore.cancel(player);
        } else if (s.blackout == WAKE + 1) s.hangover = HANGOVER_TICKS;
        else if (s.blackout > END) {
            s.blackout = 0;
            sync(player);
        }
    }

    /** The status effects only display the state above, so they come back after milk. */
    private static void refresh(ServerPlayer player, Session s) {
        int stage = s.blackout > 0 ? 0 : stage(s.alcohol);
        List<Holder<MobEffect>> stages = DoomerCore.DRUNK_STAGES;
        for (int i = 0; i < stages.size(); i++) show(player, stages.get(i), i + 1 == stage ? s.alcohol : 0);
        show(player, DoomerCore.HANGOVER, s.hangover);
    }

    private static void show(ServerPlayer player, Holder<MobEffect> effect, int ticks) {
        MobEffectInstance current = player.getEffect(effect);
        if (ticks <= 0) {
            if (current != null) player.removeEffect(effect);
            return;
        }
        if (current != null && Math.abs(current.getDuration() - ticks) <= 40) return;
        if (current != null) player.removeEffect(effect);
        player.addEffect(new MobEffectInstance(effect, ticks, 0, false, false, true));
    }

    /** Administrative clearing through the effect command. */
    public static void forget(ServerPlayer player, boolean drink, boolean hangover) {
        Session s = DoomerCore.session(player);
        if (drink) s.alcohol = 0;
        if (hangover) s.hangover = 0;
    }

    public static void copy(Session from, Session to) {
        to.alcohol = from.alcohol;
        to.blackout = from.blackout;
        to.hangover = from.hangover;
    }

    public static void sync(ServerPlayer player) {
        Session s = DoomerCore.session(player);
        s.boozeSent = s.alcohol > 0 || s.blackout > 0 || s.hangover > 0;
        Packets.Booze packet = new Packets.Booze(player.getId(), s.alcohol, s.blackout, s.hangover);
        if (ServerPlayNetworking.canSend(player, Packets.Booze.TYPE)) ServerPlayNetworking.send(player, packet);
        for (ServerPlayer observer : PlayerLookup.tracking(player))
            if (observer != player && ServerPlayNetworking.canSend(observer, Packets.Booze.TYPE)) ServerPlayNetworking.send(observer, packet);
    }
}
