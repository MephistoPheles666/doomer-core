package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.DoomerCore;
import hu.samuel.doomercore.Intoxication;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.server.commands.EffectCommands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Collection;

/** The effect command also sobers up, otherwise the effects would return at once. */
@Mixin(EffectCommands.class)
public abstract class EffectCommandMixin {
    @Inject(method = "clearEffects", at = @At("HEAD"))
    private static void doomercore$clearAll(CommandSourceStack source, Collection<? extends Entity> targets,
            CallbackInfoReturnable<Integer> cir) {
        for (Entity target : targets) if (target instanceof ServerPlayer player) Intoxication.forget(player, true, true);
    }
    @Inject(method = "clearEffect", at = @At("HEAD"))
    private static void doomercore$clearOne(CommandSourceStack source, Collection<? extends Entity> targets,
            Holder<MobEffect> effect, CallbackInfoReturnable<Integer> cir) {
        boolean drink = DoomerCore.DRUNK_STAGES.contains(effect), hangover = effect.equals(DoomerCore.HANGOVER);
        for (Entity target : targets) if (target instanceof ServerPlayer player) Intoxication.forget(player, drink, hangover);
    }
}
