package hu.samuel.doomercore.mixin;

import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(TheEndGatewayBlockEntity.class)
public abstract class GatewayTravelMixin {
    @Redirect(method = "getPortalPosition", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;dimension()Lnet/minecraft/resources/ResourceKey;"))
    private ResourceKey<Level> doomercore$end(ServerLevel level) {
        return level.dimension().equals(MirrorWorld.END) ? Level.END : level.dimension();
    }
}
