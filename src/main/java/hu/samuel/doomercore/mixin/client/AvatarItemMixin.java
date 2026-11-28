package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.DoomerCore;
import hu.samuel.doomercore.client.CigaretteGrip;
import hu.samuel.doomercore.client.CigaretteState;
import hu.samuel.doomercore.client.DrinkAnimation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class AvatarItemMixin {
    /** Prepares the model of a held cigarette, and tells what is left of it. */
    @Unique private static float doomercore$cigarette(ItemStackRenderState model, ItemStack held, Avatar entity) {
        model.clear();
        if (!held.is(DoomerCore.LIT_CIGARETTE) && !held.is(DoomerCore.CIGARETTE)) return 1;
        Minecraft.getInstance().getItemModelResolver().updateForLiving(model, held, ItemDisplayContext.HEAD, entity);
        return held.getMaxDamage() > 0
                ? CigaretteGrip.lengthShare(held.getDamageValue() / (float)held.getMaxDamage()) : 1;
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void doomercore$mouthItem(Avatar entity, AvatarRenderState state, float partial, CallbackInfo ci) {
        CigaretteState extra = (CigaretteState)state;
        extra.doomercore$cigaretteLength(doomercore$cigarette(extra.doomercore$mouthItem(), entity.getOffhandItem(), entity));
        extra.doomercore$handCigaretteLength(
                doomercore$cigarette(extra.doomercore$handCigarette(), entity.getMainHandItem(), entity));
        extra.doomercore$bottle().clear();
        extra.doomercore$drink(null, 0);
        var left = entity.getItemHeldByArm(HumanoidArm.LEFT);
        var right = entity.getItemHeldByArm(HumanoidArm.RIGHT);
        extra.doomercore$holdsBeer(left.is(DoomerCore.BEER), right.is(DoomerCore.BEER));
        if (left.is(DoomerCore.BEER) || right.is(DoomerCore.BEER))
            Minecraft.getInstance().getItemModelResolver().updateForLiving(extra.doomercore$bottle(),
                    left.is(DoomerCore.BEER) ? left : right, ItemDisplayContext.HEAD, entity);
        if (DrinkAnimation.drinking(entity)) {
            extra.doomercore$drink(entity.getUsedItemHand() == InteractionHand.MAIN_HAND ? entity.getMainArm()
                    : entity.getMainArm().getOpposite(), entity.getTicksUsingItem(partial));
        }
    }
}
