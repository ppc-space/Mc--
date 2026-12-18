package dev.voidaperture.projection;

import dev.voidaperture.FoldEnergy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Read-only descriptor of the exact stage-I machine behavior, not a crafting-table recipe. */
public final class ConditioningRecipe {
    public static final int TICKS = 200, ENERGY_PER_TICK = 1, COPPER = 2, STONE = 1, RESULT = 2;
    private ConditioningRecipe() {}
    public static Item primary() { return Items.COPPER_INGOT; }
    public static Item secondary() { return Items.POLISHED_DEEPSLATE; }
    public static Item output() { return FoldEnergy.SUBSTRATE.get(); }
}
