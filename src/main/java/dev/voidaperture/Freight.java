package dev.voidaperture;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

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
        return move(from,to,allow,limit,null);
    }
    private static int move(SimpleContainer from,SimpleContainer to,java.util.function.Predicate<ItemStack> allow,int limit,ServerLevel local){
        if (from == to || limit <= 0) return 0;
        int sent = 0;
        for (int i = 0; i < from.getContainerSize() && sent < limit; i++) {
            if (!MachineBoundary.mayHaul(from.getItem(i),local,local) || !allow.test(from.getItem(i))) continue;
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

    // Never treat an inaccessible chest or an incomplete frame as a free buffer outlet.
    private static Container endpoint(ServerLevel level,Anchor a,R2Device machine){
        if(machine!=null)return machine.line.owner==null||machine.line.owner.equals(a.owner)?machine:null;
        var state=level.getBlockState(a.wall.pos());
        if(state.is(R2.IRON.get()))return null;
        if(state.is(Blocks.CHEST)||state.is(Blocks.BARREL))return FactoryIO.node(level,a.wall.pos());
        return a.buffer;
    }
    private static boolean input(R2Device d,Anchor a){
        return d!=null&&!FactoryIO.storage(d)&&d.line.mode(a.wall.face())==1;
    }
    static int automatic(ServerLevel level,Anchor a,Anchor b,boolean test){
        if(a.wall.pos().equals(b.wall.pos()))return 0;
        var src=FactoryIO.core(level,a.wall.pos());
        var dst=FactoryIO.core(level,b.wall.pos());
        boolean output=src!=null&&!FactoryIO.storage(src);
        boolean inlet=dst!=null&&!FactoryIO.storage(dst);
        if(!output&&!inlet)return 0;
        int mode=output?src.line.mode(a.wall.face()):2;
        if(mode!=2&&mode!=3||inlet&&!input(dst,b))return 0;
        var from=endpoint(level,a,src);
        var to=endpoint(level,b,dst);
        if(from==null||to==null)return 0;
        boolean express=a.mode==SupplyMode.EXPRESS;
        return FactoryIO.moveItems(from,to,mode,express?SupplyMode.EXPRESS_BATCH:Rules.BATCH,
            express?null:FactoryIO.boost(level,a.wall.pos()),test,level,-1);
    }
    private static boolean send(ServerLevel level,Anchor a,Anchor b){
        int sent;
        if(a.buffer.isEmpty()){
            var destination=new FactoryLink.End(level,b);
            sent=destination.station()!=null?FactoryLink.supply(new FactoryLink.End(level,a),destination,
                a.mode==SupplyMode.EXPRESS?SupplyMode.EXPRESS_BATCH:Rules.BATCH):automatic(level,a,b,false);
        }else{
            int limit=Rules.BATCH;
            if(a.mode==SupplyMode.EXPRESS)limit=SupplyMode.EXPRESS_BATCH;
            else{
                var merge=FactoryIO.boost(level,a.wall.pos());
                if(merge!=null&&merge.boost())limit*=4;
            }
            sent=move(a.buffer,b.buffer,v->true,limit,level);
        }
        if(sent==0)return false;
        MachineLink.record(level,a,b,sent);
        a.lastTransfer=b.lastTransfer=sent;
        VoidAperture.LOG.info("transfer job={}:{} sent={}",a.link,level.getGameTime(),sent);
        return true;
    }
    static void tick(ServerLevel level, ApertureManager data, Anchor a) {
        if (a.natural() || a.worm() || !a.source || a.paused) return;
        if(a.channel!=0){FactoryLink.transfer(level,a);return;}
        if (!a.mode.freight()) {
            MachineLink.tick(level,data,a);
            return;
        }
        Anchor b = data.peer(a);
        if (!data.ready(level, b) || b.paused || a.wall.pos().distSqr(b.wall.pos()) > Rules.RANGE * Rules.RANGE) return;
        if(a.mode==SupplyMode.EXPRESS){
            var bank=FoldEnergy.routeBank(level,a);
            if(bank!=null&&bank.balance.payFor(SupplyMode.EXPRESS_COST,()->send(level,a,b)))bank.setChanged();
        }else send(level,a,b);
        // Cargo already at the destination has paid its fare.
        if(!b.buffer.isEmpty()){
            var dst=FactoryIO.core(level,b.wall.pos());
            if(input(dst,b)&&endpoint(level,b,dst)!=null)
                FactoryIO.moveItems(b.buffer,dst,2,b.mode==SupplyMode.EXPRESS?SupplyMode.EXPRESS_BATCH:Rules.BATCH,null,false,level,-1);
        }
    }
}
