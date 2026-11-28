package hu.samuel.doomercore.client;

import net.minecraft.client.renderer.item.ItemStackRenderState;

public interface CigaretteState {
    ItemStackRenderState doomercore$mouthItem();
    /** The beer being drunk, if any, with its arm and the ticks since the drink began. */
    ItemStackRenderState doomercore$bottle();
    net.minecraft.world.entity.HumanoidArm doomercore$drinkArm();
    float doomercore$drinkTicks();
    void doomercore$drink(net.minecraft.world.entity.HumanoidArm arm, float ticks);
    /** A cigarette in the main hand, which is never the one being smoked, and what is left of it. */
    ItemStackRenderState doomercore$handCigarette();
    float doomercore$handCigaretteLength();
    void doomercore$handCigaretteLength(float share);
    /** Which hands have a bottle of beer in them. */
    boolean doomercore$holdsBeer(net.minecraft.world.entity.HumanoidArm arm);
    void doomercore$holdsBeer(boolean left, boolean right);
    /** What is left of the offhand cigarette, as a share of a fresh one. */
    float doomercore$cigaretteLength();
    void doomercore$cigaretteLength(float share);
}
