package dev.voidaperture;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** Moves only accepted items from selected main inventory slots to this endpoint's real buffer. */
final class WormIntake {
    static final int PLAYER_SLOTS = 36;

    record Result(int stacks, int offered, int accepted) {
        int declined() { return offered - accepted; }
    }

    private WormIntake() {}

    static Result deposit(Container source, Container target, ItemStack[] selected) {
        if (source == target || selected.length != PLAYER_SLOTS || source.getContainerSize() < PLAYER_SLOTS)
            return new Result(0, 0, 0);
        int stacks = 0, offered = 0, accepted = 0;
        for (int i=0;i<PLAYER_SLOTS;i++) {
            ItemStack chosen = selected[i];
            if (chosen == null || chosen.isEmpty()) continue;
            stacks++;
            offered += chosen.getCount();
            ItemStack live = source.getItem(i);
            if (!MachineBoundary.mayHaul(live) || !ItemStack.isSameItemSameTags(live, chosen)
                    || live.getCount() != chosen.getCount()) continue;
            int remain = live.getCount();
            for (int pass=0;pass<2 && remain>0;pass++) {
                for (int j=0;j<target.getContainerSize() && remain>0;j++) {
                    ItemStack existing = target.getItem(j);
                    if (existing.isEmpty() != (pass==1) || !existing.isEmpty() && !ItemStack.isSameItemSameTags(live,existing)) continue;
                    int fit = Math.min(live.getMaxStackSize(),target.getMaxStackSize()) - existing.getCount();
                    int put = Math.min(fit,remain);
                    if (put <= 0) continue;
                    target.setItem(j, live.copyWithCount(existing.getCount()+put));
                    remain -= put;
                }
            }
            if (remain != live.getCount()) {
                source.setItem(i, remain == 0 ? ItemStack.EMPTY : live.copyWithCount(remain));
                accepted += live.getCount() - remain;
            }
        }
        if (accepted > 0) {
            source.setChanged();
            target.setChanged();
        }
        return new Result(stacks,offered,accepted);
    }
}
