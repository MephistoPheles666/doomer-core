package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.DoomerCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Barley and water brew into beer without blaze powder; each batch burns one piece of wood. */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BeerBrewingMixin {
    @Shadow private NonNullList<ItemStack> items;
    @Shadow private int brewTime;
    @Shadow private int totalBrewTime;
    @Unique private boolean doomercore$brewing;

    @Unique private static boolean doomercore$water(ItemStack item) {
        var potion = item.get(DataComponents.POTION_CONTENTS);
        return item.is(Items.POTION) && potion != null && potion.is(Potions.WATER);
    }
    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void doomercore$hopperWood(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot == 4 && stack.is(DoomerCore.BEER_FUEL)) cir.setReturnValue(true);
    }
    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void doomercore$save(ValueOutput out, CallbackInfo ci) { out.putBoolean("DoomerBeer", doomercore$brewing); }
    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void doomercore$load(ValueInput in, CallbackInfo ci) { doomercore$brewing = in.getBooleanOr("DoomerBeer", false); }

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private static void doomercore$brew(ServerLevel level, BlockPos pos, BlockState state, BrewingStandBlockEntity stand, CallbackInfo ci) {
        BeerBrewingMixin self = (BeerBrewingMixin)(Object)stand;
        boolean barley = self.items.get(3).is(DoomerCore.BARLEY);
        boolean water = false;
        for (int i = 0; i < 3; i++) water |= doomercore$water(self.items.get(i));
        if (!barley || !water) {
            if (self.doomercore$brewing) { self.brewTime = 0; self.doomercore$brewing = false; stand.setChanged(); }
            return;
        }
        ci.cancel();
        if (!self.doomercore$brewing) {
            self.brewTime = 0;
            if (self.items.get(4).is(DoomerCore.BEER_FUEL)) {
                // The wood goes into the fire as the batch starts.
                self.items.get(4).shrink(1);
                self.brewTime = self.totalBrewTime = 400;
                self.doomercore$brewing = true;
                level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, .35F, .8F);
                stand.setChanged();
            }
        } else if (--self.brewTime <= 0) {
            for (int i = 0; i < 3; i++) if (doomercore$water(self.items.get(i)))
                self.items.set(i, new ItemStack(DoomerCore.BEER, self.items.get(i).getCount()));
            self.items.get(3).shrink(1);
            self.doomercore$brewing = false;
            level.levelEvent(1035, pos, 0);
            stand.setChanged();
        } else {
            if (self.brewTime % 8 == 0) level.sendParticles(ParticleTypes.SMOKE, pos.getX() + .5, pos.getY() + .25, pos.getZ() + .5, 2, .22, .04, .22, .004);
            if (self.brewTime % 25 == 0) {
                level.sendParticles(ParticleTypes.SMALL_FLAME, pos.getX() + .5, pos.getY() + .14, pos.getZ() + .5, 3, .18, .02, .18, .002);
                level.playSound(null, pos, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, .5F, 1);
            }
            stand.setChanged();
        }
        BlockState display = state;
        for (int i = 0; i < 3; i++) display = display.setValue(BrewingStandBlock.HAS_BOTTLE[i], !self.items.get(i).isEmpty());
        if (display != state) level.setBlock(pos, display, 2);
    }
}
