package dev.voidaperture;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

final class Freight {
    static int quantity(SimpleContainer c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
        return n;
    }
    /** Internal buffers only: no third-party callbacks or simulated capability writes. */
    static int move(SimpleContainer from, SimpleContainer to) {
        return move(from, to, item -> true);
    }
    static int move(SimpleContainer from, SimpleContainer to, java.util.function.Predicate<ItemStack> allow) {
        return move(from, to, allow, Rules.BATCH);
    }

    static int move(SimpleContainer from, SimpleContainer to, java.util.function.Predicate<ItemStack> allow, int limit) {
        if (from == to || limit <= 0) return 0;
        int sent = 0;
        for (int i = 0; i < from.getContainerSize() && sent < limit; i++) {
            if (!MachineBoundary.mayHaul(from.getItem(i)) || !allow.test(from.getItem(i))) continue;
            // Try every matching stack before occupying another slot.
            for (int pass = 0; pass < 2 && sent < limit; pass++)
            for (int j = 0; j < to.getContainerSize() && sent < limit; j++) {
                ItemStack src = from.getItem(i), dst = to.getItem(j);
                if (src.isEmpty()) break;
                if (dst.isEmpty() != (pass == 1) || !dst.isEmpty() && !ItemStack.isSameItemSameTags(src, dst)) continue;
                int cap = Math.min(src.getMaxStackSize(), to.getMaxStackSize());
                int n = Math.min(Math.min(src.getCount(), cap - dst.getCount()), limit - sent);
                if (n <= 0) continue;
                ItemStack accepted = src.copyWithCount(dst.getCount() + n);
                ItemStack left = src.copyWithCount(src.getCount() - n);
                to.setItem(j, accepted);
                from.setItem(i, left.isEmpty() ? ItemStack.EMPTY : left);
                sent += n;
            }
        }
        return sent;
    }

    static void tick(ServerLevel level, ApertureManager data, Anchor a) {
        if (a.natural() || a.worm() || !a.source || a.paused) return;
        if(a.channel!=0){FactoryLink.transfer(level,a);return;}
        if (!a.mode.freight()) {
            MachineLink.tick(level,data,a);
            return;
        }
        if (a.buffer.isEmpty()) return;
        Anchor b = data.peer(a);
        if (!data.ready(level, b) || b.paused || a.wall.pos().distSqr(b.wall.pos()) > Rules.RANGE * Rules.RANGE) return;
        int beforeA = quantity(a.buffer), beforeB = quantity(b.buffer);
        int sent;
        if(a.mode==SupplyMode.EXPRESS){
            var bank=FoldEnergy.routeBank(level,a);
            if(bank==null)return;
            // Charge once only when the receiving inventory actually accepted cargo.
            if(!bank.balance.payFor(SupplyMode.EXPRESS_COST,
                    ()->move(a.buffer,b.buffer,item->true,SupplyMode.EXPRESS_BATCH)>0))return;
            bank.setChanged();
            sent=beforeA-quantity(a.buffer);
        }else {
            int limit=Rules.BATCH;
            for(var side:net.minecraft.core.Direction.values()){
                var q=a.wall.pos().relative(side);
                if(level.isLoaded(q)&&level.getBlockEntity(q) instanceof R2Device d&&d.boost()){limit*=4;break;}
            }
            sent=move(a.buffer,b.buffer,v->true,limit);
        }
        MachineLink.record(level,a,b,sent);
        if (sent > 0) a.lastTransfer = b.lastTransfer = sent;
        if (sent > 0)
            VoidAperture.LOG.info("transfer job={}:{} sent={} source={}->{} dest={}->{}", a.link, level.getGameTime(),
                    sent, beforeA, quantity(a.buffer), beforeB, quantity(b.buffer));
    }
}
