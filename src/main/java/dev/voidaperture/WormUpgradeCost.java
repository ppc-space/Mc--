package dev.voidaperture;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Experimental Forge candidate costs from the gameplay team, never used for the legacy upgrade. */
record WormUpgradeCost(Item first, int firstCount, int frames, Item extra, int extraCount, String hint) {
    static WormUpgradeCost forTier(WormTier tier) {
        return switch (tier) {
            case COLLECTOR -> new WormUpgradeCost(VoidAperture.ASSIMILATED.get(),2,4,Items.COMPARATOR,1,
                    "集流需要：2 同化碎片、4 实相框架、1 红石比较器（普通无标签材料）");
            case WIDE -> new WormUpgradeCost(SingularityBlocks.PART.get(),4,8,Items.ENDER_EYE,2,
                    "广域需要：4 同化组件、8 实相框架、2 末影之眼（普通无标签材料）");
            default -> throw new IllegalArgumentException("Not an advanced upgrade");
        };
    }

    boolean pay(Inventory inv) {
        int[] count = {firstCount, frames, extraCount};
        int[] consume = new int[WormIntake.PLAYER_SLOTS];
        Item frame = WarehouseBlocks.FRAME.get().asItem();
        for (int i=0; i<consume.length; i++) {
            var stack = inv.getItem(i);
            if (!Singularity.plain(stack)) continue;
            int k = stack.is(first) ? 0 : stack.is(frame) ? 1 : stack.is(extra) ? 2 : -1;
            if (k < 0) continue;
            consume[i] = Math.min(count[k],stack.getCount());
            count[k] -= consume[i];
        }
        if (count[0] != 0 || count[1] != 0 || count[2] != 0) return false;
        for (int i=0;i<consume.length;i++) if (consume[i]>0) inv.removeItem(i,consume[i]);
        inv.setChanged();
        return true;
    }

    static boolean whiteReady(net.minecraft.server.level.ServerPlayer p) {
        var l = p.serverLevel();
        var d = Singularity.get(l);
        if (d.locked) return false;
        for (var a : d.cores.values())
            if (a.owner.equals(p.getUUID()) && a.formed && a.live && a.phase == SingularityBlocks.Phase.WHITE
                    && Singularity.loaded(l,a.pos)) return true;
        return false;
    }
}
