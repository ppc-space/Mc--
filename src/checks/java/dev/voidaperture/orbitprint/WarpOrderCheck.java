package dev.voidaperture.orbitprint;

import dev.voidaperture.orbit.OrbitRelocation;
import java.util.*;
import java.io.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;

/** Production data structures only. This runs without a client, server or save directory. */
public final class WarpOrderCheck {
    static int checks;
    static void require(boolean pass){if(!pass)throw new AssertionError("warp check "+(checks+1));checks++;}
    static void reject(Runnable r){
        try{r.run();}catch(IllegalArgumentException|IllegalStateException expected){checks++;return;}
        throw new AssertionError("accepted invalid transition");
    }
    static WarpBook round(WarpBook book)throws Exception{
        var bytes=new ByteArrayOutputStream();
        NbtIo.write(book.save(new CompoundTag()),new DataOutputStream(bytes));
        return WarpBook.load(NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
    }
    public static void main(String[] args)throws Exception{
        WarpLayoutCheck.main(args);
        PrismEffectsCheck.run();
        require(StationLift.rise(64,65)==1&&StationLift.rise(64,64.75)==.75);
        require(StationLift.rise(64,66)==0&&StationLift.rise(64,64)==0);
        require(WarpUpgrade.PRISM.stream().allMatch(c->c.y()>=0));
        var view=new WarpDiagram(WarpKind.ORBIT);
        view.press(0,0);
        require(view.drag(28,10,28,10)&&view.release(28,10)&&view.layer==-1);
        view.press(0,0);
        require(view.release(0,0)&&view.layer==0);
        view.reset();
        float normal=view.scale(0);
        view.zoom(100);
        require(view.layer==-1&&Math.abs(view.scale(0)-normal*3)<.001);
        view.zoom(-100);
        require(view.scale(0)==normal*.5f);
        for(var kind:WarpKind.values())for(int y=0;y<kind.height;y++){
            double landing=WarpLayout.landing(-2,y,3,kind.height);
            require(WarpLayout.drop(-2,y,3,kind.height,0)<0);
            require(WarpLayout.drop(-2,y,3,kind.height,landing-.4)>WarpLayout.drop(-2,y,3,kind.height,landing-.1));
            require(WarpLayout.drop(-2,y,3,kind.height,2.2)==0);
            if(y>0)require(landing>WarpLayout.landing(-2,y-1,3,kind.height));
        }
        UUID owner=UUID.randomUUID(),other=UUID.randomUUID();
        int[] bill={400,370,36,16,26,90,44,22,8,8,7,18,4,4,1,1};
        require(WarpOrder.BILL.stream().map(WarpOrder.Ingredient::id).distinct().count()==16);
        var initial=WarpOrder.fresh(owner);
        require(initial.empty()&&!initial.ready()&&initial.cost()==4800);
        reject(initial::deploy);reject(initial::recover);
        int[] partial=bill.clone();partial[0]=63;partial[15]=0;
        var waiting=initial.submit(partial);
        require(!waiting.empty()&&!waiting.ready());reject(waiting::deploy);
        int[] spare=new int[bill.length];Arrays.fill(spare,Integer.MAX_VALUE);
        var ready=waiting.submit(spare);
        require(waiting.count(0)==63&&initial.count(0)==0&&ready.ready());
        require(Arrays.equals(ready.amounts(),bill)&&Arrays.equals(ready.submit(spare).amounts(),bill));
        var built=ready.deploy();
        require(!built.ready()&&built.cost()==0&&Arrays.stream(built.amounts()).sum()==0);
        reject(built::deploy);reject(()->built.submit(spare));
        var sealed=built.recover();require(sealed.ready()&&sealed.cost()==800&&sealed.identity.equals(ready.identity));
        reject(sealed::recover);reject(()->sealed.submit(spare));
        int[] invalid=bill.clone();invalid[3]=-1;reject(()->waiting.submit(invalid));
        invalid[3]=17;reject(()->new WarpOrder(owner,initial.identity,initial.stage,invalid));
        reject(()->new WarpOrder(owner,initial.identity,built.stage,bill));
        var link=new BlockPos(-12,72,100);
        var book=new WarpBook();var entry=new WarpBook.Entry(waiting);
        book.record(link,entry);
        book=round(book);
        require(book.blocked(link)&&book.account(link,other)==book.find(link)&&Arrays.equals(book.find(link).order.amounts(),partial));
        var legacy=book.save(new CompoundTag());
        legacy.putInt("Version",1);
        var old=legacy.getList("Orders",Tag.TAG_COMPOUND).getCompound(0);
        old.remove("Kind");old.remove("Slot");
        var migrated=WarpBook.load(legacy).find(link);
        require(migrated.order.kind==WarpKind.ORBIT&&migrated.slot==0&&Arrays.equals(partial,migrated.order.amounts()));
        var saved=book.find(link);
        saved.order=built;saved.core=new BlockPos(17,63,-9);saved.printer=UUID.randomUUID();
        var active=round(book).find(link);
        require(active.core.equals(saved.core)&&active.printer.equals(saved.printer)&&active.order.stage==WarpOrder.Stage.DEPLOYED);
        var oldSite=new OrbitRelocation.Site("minecraft:overworld",active.core.asLong());
        var newSite=new OrbitRelocation.Site("minecraft:overworld",44);
        var auth=OrbitRelocation.initial(UUID.randomUUID(),owner,UUID.randomUUID(),oldSite);
        var moved=auth.seal(owner,oldSite,UUID.randomUUID(),true);
        require(moved!=auth&&moved.redeem(auth.world(),other,moved.token(),newSite,true)==moved);
        var redeemed=moved.redeem(auth.world(),owner,moved.token(),newSite,true);
        require(redeemed.active().equals(newSite)&&redeemed.redeem(auth.world(),owner,moved.token(),oldSite,true)==redeemed);
        saved.order=sealed;saved.core=null;saved.printer=null;
        var proof=new CompoundTag();proof.putString("id","void_aperture:orbit_printer_core");proof.putByte("Count",(byte)1);
        var token=new CompoundTag();token.putUUID("nonce",moved.token().nonce());
        var data=new CompoundTag();data.put("OrbitMove",token);proof.put("tag",data);saved.seal=proof;
        var back=round(book).find(link);
        require(back.seal.equals(proof)&&back.order.cost()==800&&back.order.identity.equals(initial.identity));
        saved.interrupted=true;require(round(book).find(link).locked());
        var bad=book.save(new CompoundTag());bad.getList("Orders",Tag.TAG_COMPOUND).getCompound(0).putIntArray("Held",bill);
        var frozen=WarpBook.load(bad);require(frozen.account(link,owner)==null&&frozen.save(new CompoundTag()).equals(bad));
        book.record(link,new WarpBook.Entry(WarpOrder.fresh(owner)));require(!round(book).blocked(link));
        var cycle=sealed;
        for(int i=0;i<100;i++){
            cycle=cycle.deploy().recover();
            require(cycle.identity.equals(initial.identity)&&cycle.cost()==800&&Arrays.stream(cycle.amounts()).sum()==0);
        }
        var devices=new HashSet<String>();
        var layouts=new HashSet<Set<BlockPos>>();
        var expected=Map.of("polar",9,"well",16,"parallel",19,"grow",23,"forge",15,
            "kettle",22,"abyss",40,"anneal",30,"logic",24,"spectrum",27);
        for(var k:WarpKind.values()){
            require(WarpKind.selected(k.action())==k&&k.action()<128);
            if(k.device!=null){
                require(devices.add(k.device)&&k.blocks==expected.get(k.device)&&k.height>1&&k.tier()==1);
                var positions=new HashSet<BlockPos>();
                int[] needs=new int[16];
                for(var cell:k.plan.cells){
                    require(positions.add(cell.offset()));
                    needs[cell.part().ordinal()]++;
                }
                require(layouts.add(positions)&&!positions.contains(BlockPos.ZERO.above()));
                require(positions.stream().mapToInt(BlockPos::getY).max().orElseThrow()+1==k.height);
                for(int i=0;i<needs.length;i++)require(k.required(i)==needs[i]);
                require(k.ingredient(0).id().equals("void_aperture:"+k.device)&&k.required(0)==1);
                require(k.ingredient(1).id().equals("void_aperture:rift_iron_block")&&k.required(1)>=4);
                int[] crossBill=new int[16];crossBill[0]=1;crossBill[1]=4;
                var prior=new WarpOrder(owner,UUID.randomUUID(),WarpOrder.Stage.MATERIALS,crossBill,k);
                require(!prior.ready()&&Arrays.equals(prior.amounts(),crossBill)&&prior.submit(needs).ready());
            }
        }
        dev.voidaperture.WarpFactoryCheck.verify(devices);
        for(var k:WarpKind.values())if(k.device!=null)
            require(k.hollowOnly()==Set.of("logic","anneal","spectrum").contains(k.device));
        System.out.println("Warp catalog: "+WarpKind.values().length+" choices, "+devices.size()+" framed devices; bills and menu actions passed");
        for(int i=17;i<=24;i++)require(WarpKind.selected(i)==null);
        var many=new WarpBook();
        var ids=new HashSet<UUID>();
        int total=0;
        for(var kind:WarpKind.values()){
            var cost=new int[16];
            for(int i=0;i<16;i++)cost[i]=kind.required(i);
            var fresh=WarpOrder.fresh(owner,kind);
            require(!fresh.ready()&&fresh.cost()==kind.cost);
            var full=fresh.submit(spare);
            require(full.ready()&&Arrays.equals(cost,full.amounts()));
            require(full.deploy().recover().cost()==kind.move);
            for(int slot=0;slot<3;slot++){
                var e=many.account(link,owner,kind,slot);
                require(e!=null&&ids.add(e.order.identity));e.order=e.order.submit(cost);
                if(slot==1){
                    e.order=e.order.deploy();
                    e.core=link.offset(0,0,100*(kind.ordinal()+1));e.turns=kind.tier()&3;e.printer=UUID.randomUUID();
                    if(kind!=WarpKind.ORBIT){
                        e.positions=new long[kind.blocks];
                        for(int j=0;j<e.positions.length;j++)e.positions[j]=e.core.offset(j,0,0).asLong();
                    }
                }
                if(slot==2)e.order=e.order.deploy().recover();
                many.record(link,e);total++;
            }
        }
        many=round(many);
        for(var kind:WarpKind.values()){
            require(many.account(link,other,kind,0)==many.find(link,kind,0));
            require(many.account(link,other,kind,77)!=null&&many.find(link,kind,77)==null);
            var running=many.find(link,kind,1);require(running!=null&&running.order.kind==kind&&many.at(running.core)==running);
            for(long at:running.positions)require(many.member(BlockPos.of(at))==running);
            require(many.find(link,kind,0).order.ready()&&many.find(link,kind,2).order.cost()==kind.move);
            running.core=null;running.printer=null;running.positions=new long[0];running.order=running.order.recover();
            many.record(link,running);
        }
        require(round(many).save(new CompoundTag()).getList("Orders",Tag.TAG_COMPOUND).size()==total);
        reject(()->new WarpBook.Key(link,WarpKind.RING,-1));
        reject(()->new WarpBook.Key(link,WarpKind.RING,WarpBook.MAX_SLOT+1));
        int[] counts=new int[6];
        var occupied=new java.util.HashSet<String>();
        require(java.util.Set.of(WarpUpgrade.PARTS).size()==6);
        require(FieldCrystal.Mode.of(false,true)==FieldCrystal.Mode.UNLINKED);
        require(FieldCrystal.Mode.of(true,true)==FieldCrystal.Mode.ACTIVE);
        require(FieldCrystal.Mode.of(true,false)==FieldCrystal.Mode.STANDBY);
        var prism=WarpUpgrade.PRISM;
        require(prism.size()==57);
        occupied.clear();Arrays.fill(counts,0);
        long prismMask=0;
        for(int tier=1;tier<=5;tier++){
            long bits=StationLift.layerMask(prism,tier);
            require((prismMask&bits)==0);
            prismMask|=bits;
            require(WarpUpgrade.complete(prism,prismMask)==tier);
            var tag=new CompoundTag();
            var job=new StationLift.Job(tier,bits,123L,owner,true);
            job.write(tag,true);
            require(job.equals(StationLift.read(tag,prism)));
        }
        long wire=0;
        for(int i=0;i<5;i++)wire|=((prismMask>>>(12*i))&4095L)<<(12*i);
        require(wire==prismMask);
        for(int i=0;i<prism.size();i++){
            var c=prism.get(i);
            require(occupied.add(c.x()+","+c.y()+","+c.z()));
            require(Math.abs(c.x())<=2&&Math.abs(c.z())<=2&&c.y()>=0&&c.y()<=5);
            require((c.x()==0&&c.z()==0)==(c.y()==5&&c.part()==5));
            require(c.turn()>=4&&c.turn()<20);
            require(WarpUpgrade.complete(prism,prismMask^(1L<<i))==c.tier()-1);
            counts[c.part()]++;
        }
        require(Arrays.equals(counts,new int[]{20,8,8,16,4,1}));
        System.out.println("Warp material, seal, re-deploy and NBT checks: "+checks);
    }
}
