package hu.samuel.doomercore;

import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.CropBlock;

public final class TobaccoCrop extends CropBlock {
    public TobaccoCrop(Properties properties) { super(properties); }
    @Override protected ItemLike getBaseSeedId() { return DoomerCore.TOBACCO_SEEDS; }
}
