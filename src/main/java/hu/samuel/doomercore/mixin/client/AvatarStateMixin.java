package hu.samuel.doomercore.mixin.client;

import hu.samuel.doomercore.client.CigaretteState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
public abstract class AvatarStateMixin implements CigaretteState {
    @Unique private final ItemStackRenderState doomercore$mouthItem = new ItemStackRenderState();
    @Unique private final ItemStackRenderState doomercore$bottle = new ItemStackRenderState();
    @Unique private net.minecraft.world.entity.HumanoidArm doomercore$drinkArm;
    @Unique private float doomercore$drinkTicks, doomercore$cigaretteLength = 1;
    public ItemStackRenderState doomercore$mouthItem() { return doomercore$mouthItem; }
    public ItemStackRenderState doomercore$bottle() { return doomercore$bottle; }
    public net.minecraft.world.entity.HumanoidArm doomercore$drinkArm() { return doomercore$drinkArm; }
    public float doomercore$drinkTicks() { return doomercore$drinkTicks; }
    public void doomercore$drink(net.minecraft.world.entity.HumanoidArm arm, float ticks) {
        doomercore$drinkArm = arm;
        doomercore$drinkTicks = ticks;
    }
    @Unique private final ItemStackRenderState doomercore$handCigarette = new ItemStackRenderState();
    @Unique private float doomercore$handCigaretteLength = 1;
    public ItemStackRenderState doomercore$handCigarette() { return doomercore$handCigarette; }
    public float doomercore$handCigaretteLength() { return doomercore$handCigaretteLength; }
    public void doomercore$handCigaretteLength(float share) { doomercore$handCigaretteLength = share; }
    @Unique private boolean doomercore$beerLeft, doomercore$beerRight;
    public boolean doomercore$holdsBeer(net.minecraft.world.entity.HumanoidArm arm) {
        return arm == net.minecraft.world.entity.HumanoidArm.LEFT ? doomercore$beerLeft : doomercore$beerRight;
    }
    public void doomercore$holdsBeer(boolean left, boolean right) {
        doomercore$beerLeft = left;
        doomercore$beerRight = right;
    }
    public float doomercore$cigaretteLength() { return doomercore$cigaretteLength; }
    public void doomercore$cigaretteLength(float share) { doomercore$cigaretteLength = share; }
}
