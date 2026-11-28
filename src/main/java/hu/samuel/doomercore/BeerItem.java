package hu.samuel.doomercore;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public final class BeerItem extends Item {
    /** Length of a drink, and when the swallows are heard; the drinking animation keeps the same time. */
    public static final int DRINK_TICKS = 32, FIRST_GULP = 8, LAST_GULP = 20, GULP_EVERY = 6;

    public BeerItem(Properties properties) { super(properties.stacksTo(DoomerCore.BOTTLE_STACK)); }
    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }
    @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return DRINK_TICKS; }
    @Override public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        int drunk = DRINK_TICKS - remaining;
        if (drunk >= FIRST_GULP && drunk <= LAST_GULP + GULP_EVERY && (drunk - FIRST_GULP) % GULP_EVERY == 0 && !level.isClientSide())
            level.playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(), SoundEvents.GENERIC_DRINK.value(),
                    SoundSource.PLAYERS, .55F, .85F + level.getRandom().nextFloat() * .1F);
    }
    @Override public ItemUseAnimation getUseAnimation(ItemStack stack) { return ItemUseAnimation.DRINK; }
    @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            Session s = DoomerCore.session(player);
            if (s.remaining > 0 || s.fadeOut > 0) { s.extend(); DoomerCore.updateEffect(player, s); DoomerCore.sync(player); }
            player.getFoodData().eat(2, .2F);
            Intoxication.drink(player);
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, .35F, .8F);
        }
        if (entity instanceof Player player && !player.getAbilities().instabuild) {
            stack.shrink(1);
            if (stack.isEmpty()) return new ItemStack(Items.GLASS_BOTTLE);
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (!player.getInventory().add(bottle) && level instanceof net.minecraft.server.level.ServerLevel serverLevel) player.spawnAtLocation(serverLevel, bottle);
        }
        return stack;
    }
}
