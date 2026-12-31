package dev.voidaperture;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;

/** Same-dimension, one-way portable links. Never query an unloaded remote block. */
final class MachineLink {
    private MachineLink(){}
    private static Workshop workshop(ServerLevel level,Anchor a){
        var pos=a.wall.pos();
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if(chunk==null||!Industry.active(level))return null;
        var be=chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK);
        return be instanceof Workshop m&&!m.retired&&!m.isRemoved()&&m.owner!=null?m:null;
    }
    private static boolean bound(ApertureManager data,Anchor a){
        var station=data.warehouse.station(a.wall.pos());
        return station!=null&&a.id.equals(station.anchor);
    }
    enum Status {
        OK("待传输"), SAME("需挂在不同方块上"), BOUND("货栈已绑定，仅支持物品"),
        DISABLED("当前世界未启用折跃能"), INPUT("接收端需挂在加工机上"),
        SOURCE("发送端缺少储能或发电机"), BANK("发送端缺少储能设备"),
        TARGET("接收端缺少储能或加工机"), LOOP("两端共用同一储能设备"),
        FACE("开启发电机挂洞面的送能"), EMPTY("发送端折跃能不足"),
        FULL("接收端储能已满"), DEMAND("等待加工机用能"), FUEL("等待发电机送能");
        boolean blocksSelection(){return this==BOUND||this==SAME||this==INPUT||this==DISABLED;}
        final String text;
        Status(String text){this.text=text;}
    }
    static Status status(ServerLevel level,ApertureManager data,Anchor from,Anchor to,SupplyMode mode){
        if(mode==SupplyMode.BUFFER)return Status.OK;
        if(bound(data,from)||bound(data,to))return Status.BOUND;
        if(from.wall.pos().equals(to.wall.pos()))return Status.SAME;
        var input=workshop(level,to);
        if(mode==SupplyMode.FEED)return input==null?Status.INPUT:Status.OK;
        if(!FoldEnergy.enabled(level))return Status.DISABLED;
        var output=workshop(level,from);
        boolean generator=mode==SupplyMode.POWER&&output!=null&&output.generator();
        var source=generator?null:FoldEnergy.routeBank(level,from);
        if(mode==SupplyMode.EXPRESS)return source==null?Status.BANK:
            source.balance.amount()<SupplyMode.EXPRESS_COST?Status.EMPTY:Status.OK;
        if(!generator&&source==null)return Status.SOURCE;
        if(generator&&(output.output.enabled()&(1<<from.wall.face().get3DDataValue()))==0)return Status.FACE;
        if(input!=null&&!input.generator()){
            if(input.powerDemand()==0)return Status.DEMAND;
        }else{
            var target=FoldEnergy.routeBank(level,to);
            if(target==null)return Status.TARGET;
            if(target==source)return Status.LOOP;
            if(target.balance.amount()>=target.balance.capacity())return Status.FULL;
        }
        return generator?Status.FUEL:source.balance.amount()==0?Status.EMPTY:Status.OK;
    }
    static void configure(ApertureManager data,Anchor from,Anchor to,SupplyMode mode){
        from.mode=to.mode=mode;
        from.delivered=to.delivered=from.lastTransfer=to.lastTransfer=0;
        data.changed(from,to);
    }
    private static Anchor destination(ServerLevel level,ApertureManager data,Anchor a){
        if(a==null||a.natural()||a.worm()||!a.source||a.paused||a.mode.freight()||
                !data.ready(level,a))return null;
        Anchor b=data.peer(a);
        if(b==null||b.paused||!data.ready(level,b)||a.wall.pos().equals(b.wall.pos())||
                a.wall.pos().distSqr(b.wall.pos())>Rules.RANGE*Rules.RANGE)return null;
        return b;
    }
    static int record(ServerLevel level,Anchor a,Anchor b,int amount){
        if(amount>0){
            a.powerFlow=b.powerFlow=a.mode==SupplyMode.POWER;
            a.lastDelivery=b.lastDelivery=level.getGameTime();
            a.delivered=b.delivered=amount;
        }
        return amount;
    }
    static int recent(Anchor a,long tick){
        return a.delivered>0&&tick>=a.lastDelivery&&tick-a.lastDelivery<20?a.delivered:0;
    }
    // Called inside the generator's one shared emission budget, only for enabled output faces.
    static int emit(ServerLevel level,ApertureManager data,BlockPos pos,Direction face,UUID owner,int offered){
        var a=data.at(new Surface(pos,face));
        if(a==null||a.owner==null)return 0;
        if(a.mode==SupplyMode.BUFFER){
            if(a.worm()||!a.source||a.paused||!a.owner.equals(owner)||!data.ready(level,a))return 0;
            var target=FactoryLink.other(level,a);
            return target==null?0:FactoryLink.charge(level,a,target,offered);
        }
        if(a.mode!=SupplyMode.POWER)return 0;
        var b=destination(level,data,a);
        return b==null?0:deliver(level,a,b,null,offered);
    }
    private static int deliver(ServerLevel level,Anchor a,Anchor b,FoldEnergy.Bank source,int offered){
        var machine=workshop(level,b);
        if(machine!=null&&machine.generator())machine=null;
        var bank=machine==null?FoldEnergy.routeBank(level,b):null;
        if(bank==null&&machine==null)return 0;
        var balance=bank!=null?bank.balance:machine.received;
        int limit=bank!=null?offered:Math.min(offered,machine.powerDemand());
        int n=source==null?balance.accept(limit):source.balance.transferTo(balance,limit);
        if(n>0){
            if(source!=null)source.setChanged();
            if(bank!=null)bank.setChanged();else machine.setChanged();
        }
        return record(level,a,b,n);
    }
    static void tick(ServerLevel level,ApertureManager data,Anchor a){
        var b=destination(level,data,a);
        if(b==null)return;
        if(a.mode==SupplyMode.POWER){
            var output=workshop(level,a);
            if(output!=null&&output.generator())return; // Generator emissions own their face budget.
            var source=FoldEnergy.routeBank(level,a);
            if(source!=null)deliver(level,a,b,source,SupplyMode.BANK_BATCH);
            return;
        }
        var target=workshop(level,b);
        if(target==null||target.paused||!target.working()||AutoOutput.busy())return;
        int sent=feed(a.buffer,target,Rules.BATCH);
        if(sent<Rules.BATCH){
            var source=workshop(level,a);
            if(source!=null){
                if((source.output.enabled()&(1<<a.wall.face().get3DDataValue()))!=0){
                    int n=target.feed(source.slots.getStackInSlot(Workshop.OUT),Rules.BATCH-sent);
                    if(n>0){source.slots.extractItem(Workshop.OUT,n,false);sent+=n;}
                }
            }else{
                var storage=storage(level,a);
                if(storage!=null)sent+=feed(storage,target,Rules.BATCH-sent);
            }
        }
        record(level,a,b,sent);
    }
    private static int feed(Container source,Workshop target,int limit){
        int sent=0;
        for(int i=0;i<source.getContainerSize()&&sent<limit;i++){
            ItemStack stack=source.getItem(i);
            if(stack.isEmpty())continue;
            int n=target.feed(stack,limit-sent);
            if(n>0){source.removeItem(i,n);sent+=n;}
        }
        if(sent>0)source.setChanged();
        return sent;
    }
    // No external inventory callbacks. Never generate loot, open locks or follow a double chest into another chunk.
    private static Container storage(ServerLevel level,Anchor a){
        var pos=a.wall.pos();
        if(!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos)||!MachineBoundary.permits(level,pos))return null;
        var state=level.getBlockState(pos);
        if(!state.is(Blocks.BARREL)&&!(state.is(Blocks.CHEST)&&state.getValue(ChestBlock.TYPE)==ChestType.SINGLE))return null;
        if(!(level.getBlockEntity(pos) instanceof BaseContainerBlockEntity box)||box.isRemoved())return null;
        var tag=box.saveWithoutMetadata();
        return tag.contains("LootTable")||!tag.getString("Lock").isEmpty()?null:box;
    }
}
