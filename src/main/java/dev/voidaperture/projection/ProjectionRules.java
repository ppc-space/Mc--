package dev.voidaperture.projection;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.BlockItem;

/** No issued virtual selection has an ItemStack. Also guard legacy or forged marker stacks. */
public final class ProjectionRules {
    private ProjectionRules() {}
    public static boolean isImage(BlockState state) { return state.getBlock() instanceof ImageBlock; }
    public static boolean isVirtual(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var tag=stack.getTag();
        return stack.getItem() instanceof BlockItem b && b.getBlock() instanceof ImageBlock
                || tag!=null && (tag.contains("VAProjection") || tag.contains("void_aperture:projection"));
    }
}
