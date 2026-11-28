package hu.samuel.doomercore.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import hu.samuel.doomercore.MirrorWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Digging snow and ice blocks in the reflections: any hand or tool gets the block, and ice leaves no water. */
@Mixin(ServerPlayerGameMode.class)
public abstract class WholeWinterBlocksMixin {
    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean doomercore$anyTool(ServerPlayer player, BlockState state, Operation<Boolean> original) {
        return MirrorWorld.comesOutWhole(player.level(), state) || original.call(player, state);
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private void doomercore$whole(Block block, ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state,
            BlockEntity entity, ItemStack tool, Operation<Void> original) {
        if (!MirrorWorld.comesOutWhole(level, state)) {
            original.call(block, level, player, pos, state, entity, tool);
            return;
        }
        player.awardStat(Stats.BLOCK_MINED.get(block));
        player.causeFoodExhaustion(.005F);
        Block.popResource(level, pos, new ItemStack(block));
    }
}
