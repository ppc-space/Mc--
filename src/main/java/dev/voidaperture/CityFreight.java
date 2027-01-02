package dev.voidaperture;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;

/** One synchronous pass per active city second. Queues contain demand, never cargo. */
final class CityFreight {
    private CityFreight(){}
    private static boolean port(R2Device d,int mode){
        for(Direction side:Direction.values())if(d.line.mode(side)==mode)return true;
        return false;
    }
    private static boolean output(R2Device d,int slot){
        return port(d,2)||slot==7&&port(d,3);
    }
    private static int supply(R2Device src,int slot,Map<Item,Deque<R2Device>> requests){
        var stack=src.getItem(slot);
        if(stack.isEmpty())return 0;
        var queue=requests.get(stack.getItem());
        if(queue==null)return 0;
        int sent=0;
        while(!queue.isEmpty()&&!src.getItem(slot).isEmpty()){
            int n=FactoryIO.dispatch(src,slot,queue.peek());
            if(n==0)break;
            queue.remove();
            sent+=n;
        }
        return sent;
    }
    static String dispatch(List<R2Device> machines,List<R2Device> depots,int rotation){
        // Rotate scarce materials between matching machines. Each empty recipe slot
        // requests one item. Auxiliary controls (e.g. a nether star) are never fed.
        Collections.rotate(machines,rotation);
        Collections.rotate(depots,rotation);
        Map<Item,Deque<R2Device>> requests=new HashMap<>();
        for(var d:machines){
            if(d.line.done||!port(d,1))continue;
            var inputs=d.line.recipe().inputs();
            for(int i=0;i<inputs.size();i++){
                if(!d.getItem(i).isEmpty()||d.line.locked(i))continue;
                requests.computeIfAbsent(R2.item(inputs.get(i)),k->new ArrayDeque<>()).add(d);
            }
        }
        int delivered=0,collected=0,waiting=0;
        // Prioritize intermediates even if no depot is available or all are full.
        for(var d:machines)for(int slot=7;slot<=8;slot++)
            if(output(d,slot))delivered+=supply(d,slot,requests);
        for(var depot:depots)for(int slot=0;slot<depot.getContainerSize();slot++)
            delivered+=supply(depot,slot,requests);
        for(var d:machines)for(int slot=7;slot<=8;slot++){
            if(!output(d,slot)||d.getItem(slot).isEmpty())continue;
            for(var depot:depots){
                int n=FactoryIO.dispatch(d,slot,depot);
                if(n>0){collected+=n;break;}
            }
            if(d.getItem(slot).getCount()>d.line.keep)waiting++;
        }
        return "货栈 "+depots.size()+" · 配送 "+delivered+" · 回收 "+collected+
            (depots.isEmpty()?" · 持漏斗右击折距货栈加入":waiting>0?" · 待出库 "+waiting+" 槽":"");
    }
}
