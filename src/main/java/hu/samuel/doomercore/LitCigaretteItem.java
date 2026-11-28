package hu.samuel.doomercore;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** On both cigarette items, damage is the number of ticks already smoked. */
public final class LitCigaretteItem extends Item {
    /** A stub with less than this left is used up instead of being kept. */
    public static final int MIN_RELIGHT = 20;

    public LitCigaretteItem(Properties properties) { super(properties.durability(Session.FIVE_MINUTES)); }

    public static int timeLeft(ItemStack cigarette) { return Session.FIVE_MINUTES - cigarette.getDamageValue(); }

    public static ItemStack ignite(ItemStack cigarette) {
        int smoked = cigarette.getDamageValue();
        ItemStack lit = new ItemStack(DoomerCore.LIT_CIGARETTE);
        lit.setDamageValue(smoked);
        lit.set(DoomerCore.IGNITED_AT, smoked);
        return lit;
    }

    /** Fresh cigarettes keep stacking; partly smoked ones become single items with a burn bar. */
    public static ItemStack extinguish(ItemStack lit) {
        if (timeLeft(lit) < MIN_RELIGHT) return ItemStack.EMPTY;
        ItemStack cigarette = new ItemStack(DoomerCore.CIGARETTE);
        int smoked = lit.getDamageValue();
        if (smoked > 0) {
            cigarette.set(DataComponents.MAX_STACK_SIZE, 1);
            cigarette.set(DataComponents.MAX_DAMAGE, Session.FIVE_MINUTES);
            cigarette.set(DataComponents.DAMAGE, smoked);
        }
        return cigarette;
    }

    /** Ticks since the latest ignition; drives the smoking animation and exhale timing. */
    public static int smokeTime(ItemStack lit) {
        return Math.max(0, lit.getDamageValue() - lit.getOrDefault(DoomerCore.IGNITED_AT, 0));
    }
}
