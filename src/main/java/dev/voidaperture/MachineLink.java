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
        return be instanceof Workshop m&&!m.retired&&!m.isRemoved()&&a.owner.equals(m.owner)?m:null;
    }
    private static boolean bound(ApertureManager data,Anchor a){
        var station=data.warehouse.station(a.wall.pos());
        return station!=null&&a.id.equals(station.anchor);
    }
    static SupplyMode choose(ServerLevel level,ApertureManager data,Anchor from,Anchor to,boolean cycle){
        if(from.wall.pos().equals(to.wall.pos())||bound(data,from)||bound(data,to))return SupplyMode.BUFFER;
        var input=workshop(level,to);
        var output=workshop(level,from);
        boolean supply=FoldEnergy.linkBank(level,from)!=null||output!=null&&output.generator();
        boolean consumer=FoldEnergy.linkBank(level,to)!=null||input!=null&&!input.generator();
        boolean feed=input!=null;
        if(cycle)return from.mode.next(supply&&consumer,feed);
        return SupplyMode.preferred(supply,consumer,feed);
    }
    static void configure(ApertureManager data,Anchor from,Anchor to,SupplyMode mode){
        from.mode=to.mode=mode;
        from.delivered=to.delivered=from.lastTransfer=to.lastTransfer=0;
        data.changed(from,to);
    }
    private static Anchor destination(ServerLevel level,ApertureManager data,Anchor a){
        if(a==null||a.natural()||a.worm()||!a.source||a.paused||a.mode==SupplyMode.BUFFER||
                !data.ready(level,a))return null;
        Anchor b=data.peer(a);
        if(b==null||b.paused||!data.ready(level,b)||a.wall.pos().equals(b.wall.pos())||
                a.wall.pos().distSqr(b.wall.pos())>Rules.RANGE*Rules.RANGE)return null;
        return b;
    }
    private static int record(ServerLevel level,Anchor a,Anchor b,int amount){
        if(amount>0){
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
        if(a==null||a.mode!=SupplyMode.POWER||!owner.equals(a.owner))return 0;
        var b=destination(level,data,a);
        return b==null?0:deliver(level,a,b,null,offered);
    }
    private static int deliver(ServerLevel level,Anchor a,Anchor b,FoldEnergy.Bank source,int offered){
        var bank=FoldEnergy.linkBank(level,b);
        var machine=bank==null?workshop(level,b):null;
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
            var source=FoldEnergy.linkBank(level,a);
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
        var state=level.getBlockState(pos);
        if(!state.is(Blocks.BARREL)&&!(state.is(Blocks.CHEST)&&state.getValue(ChestBlock.TYPE)==ChestType.SINGLE))return null;
        var owner=level.getServer().getPlayerList().getPlayer(a.owner);
        if(owner==null||owner.serverLevel()!=level||owner.isSpectator()||!owner.mayBuild()||!level.mayInteract(owner,pos))return null;
        if(!(level.getBlockEntity(pos) instanceof BaseContainerBlockEntity box)||box.isRemoved())return null;
        var tag=box.saveWithoutMetadata();
        return tag.contains("LootTable")||!tag.getString("Lock").isEmpty()?null:box;
    }
}
