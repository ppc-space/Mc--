package dev.voidaperture.orbitprint;

import dev.voidaperture.FoldWorldProfile;
import dev.voidaperture.MachineBoundary;
import java.util.IdentityHashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import static dev.voidaperture.orbitprint.WarpPreview.*;

/** Only the selected material order can receive a delivery. No staging inventory. */
public final class WarpSupply {
    private WarpSupply(){}

    public static int receive(ServerLevel w,BlockPos at,UUID actor,BaseContainerBlockEntity box,int limit){
        if(limit<=0||actor==null||box.isRemoved()||!w.getServer().isSameThread()||!w.hasChunkAt(at)
                ||!(w.getBlockEntity(at) instanceof Node n)||!n.station()||n.isRemoved()||n.busy()
                ||n.feed!=OrderFeed.AUTO||!MachineBoundary.permits(w,at)||!FoldWorldProfile.industry(w)
                ||n.kind.hollowOnly()||HollowAssembly.local(w,n.kind))return 0;
        var entry=WarpBook.get(w).account(at,actor,n.kind,n.slot);
        return submit(w,entry,box,box.getContainerSize(),limit);
    }

    // The caller supplies either the player's main inventory or a checked, loaded storage block.
    static int submit(ServerLevel w,WarpBook.Entry entry,Container source,int slots,int limit){
        if(entry==null||entry.locked()||entry.order.stage!=WarpOrder.Stage.MATERIALS||entry.order.ready())return 0;
        var prior=entry.order;
        var ingredients=new IdentityHashMap<Item,Integer>();
        int[] offered=new int[WarpOrder.BILL.size()];
        for(int i=0;i<offered.length;i++)
            if(prior.count(i)<prior.kind.required(i))ingredients.put(WarpMenu.item(prior.kind,i),i);
        int[] take=new int[slots];
        int total=0;
        for(int slot=0;slot<slots&&total<limit;slot++){
            var stack=source.getItem(slot);
            var index=ingredients.get(stack.getItem());
            if(index==null||!WarpMenu.plain(stack))continue;
            int missing=prior.kind.required(index)-prior.count(index)-offered[index];
            int amount=Math.min(missing,Math.min(stack.getCount(),limit-total));
            offered[index]+=amount;take[slot]=amount;total+=amount;
        }
        if(total==0)return 0;
        var next=prior.submit(offered);
        var book=WarpBook.get(w);
        book.begin(w,entry.stationPos,entry);
        for(int slot=0;slot<slots;slot++)if(take[slot]>0)source.removeItem(slot,take[slot]);
        source.setChanged();
        entry.order=next;
        book.finish(entry.stationPos,entry);
        return total;
    }
}
