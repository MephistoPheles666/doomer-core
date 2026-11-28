package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.WorldLink;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moving items in an open container is the player's doing as well. */
@Mixin(AbstractContainerMenu.class)
public abstract class LinkMenuMixin {
    @Inject(method = "clicked", at = @At("HEAD"))
    private void doomercore$begin(int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer) WorldLink.beginAction();
    }
    @Inject(method = "clicked", at = @At("RETURN"))
    private void doomercore$end(int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer) WorldLink.endAction();
    }
}
