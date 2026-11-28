package hu.samuel.doomercore.mixin;

import com.mojang.datafixers.util.Pair;
import hu.samuel.doomercore.WorldLink;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * A reflection only has records of the points of interest in chunks somebody has visited there. /locate poi
 * therefore asks reality, which knows them all, once anything built in the reflection has reached it.
 */
@Mixin(LocateCommand.class)
public abstract class LocatePoiMixin {
    @Redirect(method = "locatePoi", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;findClosestWithType(Ljava/util/function/Predicate;Lnet/minecraft/core/BlockPos;ILnet/minecraft/world/entity/ai/village/poi/PoiManager$Occupancy;)Ljava/util/Optional;"))
    private static Optional<Pair<Holder<PoiType>, BlockPos>> doomercore$reality(PoiManager own, Predicate<Holder<PoiType>> wanted,
            BlockPos from, int range, PoiManager.Occupancy occupancy, CommandSourceStack source,
            ResourceOrTagArgument.Result<PoiType> argument) {
        return WorldLink.pointsOfInterest(source.getLevel(), from, range).findClosestWithType(wanted, from, range, occupancy);
    }
}
