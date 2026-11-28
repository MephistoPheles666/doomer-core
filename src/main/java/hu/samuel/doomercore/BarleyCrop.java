package hu.samuel.doomercore;

import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.ItemLike;

public final class BarleyCrop extends CropBlock {
    public BarleyCrop(Properties properties) { super(properties); }
    @Override protected ItemLike getBaseSeedId() { return DoomerCore.BARLEY_SEEDS; }
}
